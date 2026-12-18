package com.eslam.sahbak

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer

/**
 * مونتاج حقيقي جوه البرنامج: صور تتحول لفيديو سلايدشو MP4، وقص فيديو.
 * ده مش توليد فيديو بالذكاء، ده تجميع وقص لملفات المستخدم نفسه.
 */
object Montage {

    /** يحفظ ملف فيديو في Movies/Rafiq ويرجع Uri للمشاركة. */
    fun saveToGallery(ctx: Context, file: File, name: String): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Rafiq")
                }
                val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        file.inputStream().use { it.copyTo(out) }
                    }
                }
                uri
            } else null
        } catch (e: Exception) { null }
    }

    /**
     * سلايدشو: كل صورة secondsPerImage ثانية، مقاس 720x1280، نص اختياري تحت.
     * يرجع ملف MP4 جاهز أو null لو فشل.
     */
    fun slideshow(
        ctx: Context, images: List<Bitmap>, caption: String,
        secondsPerImage: Int = 3, outFile: File
    ): File? {
        if (images.isEmpty()) return null
        val width = 720; val height = 1280; val fps = 30
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface()
            codec.start()
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var track = -1
            var muxerStarted = false
            val info = MediaCodec.BufferInfo()
            val framesPerImage = fps * secondsPerImage
            val totalFrames = framesPerImage * images.size
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = 44f; textAlign = Paint.Align.CENTER
                setShadowLayer(6f, 0f, 2f, Color.BLACK)
            }
            fun drain(end: Boolean) {
                while (true) {
                    val idx = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                    when {
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = muxer.addTrack(codec.outputFormat)
                            muxer.start(); muxerStarted = true
                        }
                        idx >= 0 -> {
                            val buf = codec.getOutputBuffer(idx)
                            if (buf != null && info.size > 0 && muxerStarted &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                buf.position(info.offset); buf.limit(info.offset + info.size)
                                muxer.writeSampleData(track, buf, info)
                            }
                            codec.releaseOutputBuffer(idx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                        else -> return
                    }
                }
            }
            for (frame in 0 until totalFrames) {
                val img = images[frame / framesPerImage]
                val canvas: Canvas = surface.lockCanvas(null)
                try {
                    canvas.drawColor(Color.BLACK)
                    val scale = maxOf(width.toFloat() / img.width, height.toFloat() / img.height)
                    val dw = img.width * scale; val dh = img.height * scale
                    val dst = RectF((width - dw) / 2, (height - dh) / 2, (width + dw) / 2, (height + dh) / 2)
                    canvas.drawBitmap(img, Rect(0, 0, img.width, img.height), dst, paint)
                    if (caption.isNotBlank()) {
                        canvas.drawText(caption.take(60), width / 2f, height - 70f, textPaint)
                    }
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drain(false)
                Thread.sleep(1000L / fps)
            }
            codec.signalEndOfInputStream()
            drain(true)
            if (muxerStarted) muxer.stop()
            return if (outFile.length() > 0) outFile else null
        } catch (e: Exception) {
            return null
        } finally {
            try { codec?.stop(); codec?.release() } catch (e: Exception) { }
            try { muxer?.release() } catch (e: Exception) { }
        }
    }

    /** قص فيديو من startSec إلى endSec بنسخ المسارات كما هي (بدون إعادة ترميز). */
    fun trimVideo(ctx: Context, src: Uri, startSec: Int, endSec: Int, outFile: File): File? {
        var extractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        try {
            extractor = MediaExtractor()
            extractor.setDataSource(ctx, src, null)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val trackMap = HashMap<Int, Int>()
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    trackMap[i] = muxer.addTrack(f)
                }
            }
            if (trackMap.isEmpty()) return null
            muxer.start()
            val startUs = startSec * 1_000_000L
            val endUs = if (endSec > startSec) endSec * 1_000_000L else Long.MAX_VALUE
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val time = extractor.sampleTime
                if (time > endUs) break
                val trackIdx = extractor.sampleTrackIndex
                val outTrack = trackMap[trackIdx]
                if (outTrack != null && time >= 0) {
                    info.offset = 0; info.size = size
                    info.presentationTimeUs = maxOf(0L, time - startUs)
                    info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                        MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    muxer.writeSampleData(outTrack, buffer, info)
                }
                extractor.advance()
            }
            muxer.stop()
            return if (outFile.length() > 0) outFile else null
        } catch (e: Exception) {
            return null
        } finally {
            try { extractor?.release() } catch (e: Exception) { }
            try { muxer?.release() } catch (e: Exception) { }
        }
    }
}
