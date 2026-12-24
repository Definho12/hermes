package com.guilherme.hermes

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.guilherme.hermes.shared.Whats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Cuts a video to the exact second and/or makes it small enough for WhatsApp, with the phone's
 * own video encoder (Media3 Transformer: H.264 + AAC, which every phone and WhatsApp plays).
 */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
object Edit {
    /** Length of a video file in seconds (null if Android cannot read it). */
    fun seconds(f: File): Double? = try {
        MediaMetadataRetriever().run {
            setDataSource(f.absolutePath)
            val ms = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            release(); ms?.let { it / 1000.0 }
        }
    } catch (_: Exception) { null }

    suspend fun run(
        ctx: Context, input: File, output: File, startSec: Double?, endSec: Double?, shrink: Whats.Shrink?,
        onProgress: (Int) -> Unit,
    ) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val item = MediaItem.Builder().setUri(Uri.fromFile(input))
            if (startSec != null || endSec != null) {
                val clip = MediaItem.ClippingConfiguration.Builder()
                startSec?.let { clip.setStartPositionMs((it * 1000).toLong()) }
                endSec?.let { clip.setEndPositionMs((it * 1000).toLong()) }
                item.setClippingConfiguration(clip.build())
            }
            val effects = if (shrink != null) Effects(emptyList(), listOf(Presentation.createForHeight(shrink.height))) else Effects.EMPTY
            val edited = EditedMediaItem.Builder(item.build()).setEffects(effects).build()
            val b = Transformer.Builder(ctx).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
            if (shrink != null) b.setEncoderFactory(
                DefaultEncoderFactory.Builder(ctx)
                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(shrink.videoBps).build())
                    .build()
            )
            b.addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (cont.isActive) cont.resume(Unit)
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    if (cont.isActive) cont.resumeWithException(exportException)
                }
            })
            val t = b.build()
            output.delete()
            t.start(edited, output.absolutePath)
            val h = Handler(Looper.getMainLooper()); val holder = ProgressHolder()
            val tick = object : Runnable {
                override fun run() {
                    if (!cont.isActive) return
                    if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress)
                    h.postDelayed(this, 300)
                }
            }
            h.post(tick)
            cont.invokeOnCancellation { h.post { t.cancel() } }
        }
    }
}
