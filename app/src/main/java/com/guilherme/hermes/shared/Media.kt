package com.guilherme.hermes.shared

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToLong

/*
 * What a link holds, read before downloading (yt-dlp -J): title, cover, length and the
 * qualities with their size. Also the WhatsApp rules. Shared file for file by the phone and the PC.
 */

/** One picture quality: its height and the size of the whole download (picture + sound). */
data class VideoOpt(val height: Int, val bytes: Long?)

data class Info(
    val source: String,
    val title: String,
    val uploader: String,
    val site: String,
    val duration: Double?,
    val thumbnail: String?,
    val isPlaylist: Boolean = false,
    val count: Int = 1,
    val videos: List<VideoOpt> = emptyList(),   // highest first
    val audioBytes: Long? = null,                // the best sound alone, as the site has it
    val live: Boolean = false,
    /** The site says plainly there is no picture (SoundCloud, Bandcamp…). */
    val audioOnly: Boolean = false,
    /** Size of the biggest file, for links that do not describe their qualities (a direct .mp4). */
    val anyBytes: Long? = null,
) {
    val hasVideo: Boolean get() = videos.isNotEmpty()
}

object Media {
    /** yt-dlp options to read a link without downloading it. */
    fun probeArgs(source: String): List<String> =
        if (source.startsWith("ytsearch")) listOf("-J", "--no-warnings")
        else listOf("-J", "--flat-playlist", "--no-playlist", "--no-warnings")

    /** The JSON yt-dlp printed (it may print warnings before it). */
    fun jsonIn(out: String): String? {
        val i = out.indexOf('{'); val j = out.lastIndexOf('}')
        return if (i >= 0 && j > i) out.substring(i, j + 1) else null
    }

    private fun JSONObject.num(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) optString(k).takeIf { it.isNotBlank() && it != "null" } else null

    fun parse(json: String, source: String): Info {
        var o = JSONObject(json)
        // a search gives a list with one result: use that result
        if (source.startsWith("ytsearch")) o.optJSONArray("entries")?.optJSONObject(0)?.let { o = it }
        val type = o.optString("_type")
        val entries = o.optJSONArray("entries")
        val playlist = type == "playlist" && entries != null
        val title = o.str("title") ?: o.str("fulltitle") ?: ""
        val uploader = o.str("uploader") ?: o.str("channel") ?: o.str("uploader_id") ?: ""
        val site = Formats.site(o.str("webpage_url") ?: source).let { if (it == "Link") o.str("extractor_key") ?: it else it }
        val thumb = o.str("thumbnail") ?: bestThumb(o.optJSONArray("thumbnails"))
            ?: entries?.optJSONObject(0)?.let { it.str("thumbnail") ?: bestThumb(it.optJSONArray("thumbnails")) }
        if (playlist) {
            return Info(source, title, uploader, site, null, thumb, isPlaylist = true, count = entries!!.length())
        }
        val duration = o.num("duration")
        val formats = o.optJSONArray("formats") ?: JSONArray().apply { put(o) }
        var allAudio = formats.length() > 0
        var biggest: Long? = null
        for (i in 0 until formats.length()) formats.optJSONObject(i)?.let { f ->
            if (f.optString("vcodec") != "none") allAudio = false
            size(f, duration)?.let { if (biggest == null || it > biggest!!) biggest = it }
        }
        return Info(
            source, title, uploader, site, duration, thumb,
            videos = videoOptions(formats, duration), audioBytes = bestAudio(formats, duration)?.second,
            live = o.optBoolean("is_live", false), audioOnly = allAudio, anyBytes = biggest,
        )
    }

    private fun bestThumb(a: JSONArray?): String? {
        a ?: return null
        var best: String? = null; var score = -1
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { t ->
            val u = t.str("url") ?: return@let
            val s = t.optInt("preference", 0) * 100000 + t.optInt("width", 0)
            if (s >= score) { score = s; best = u }
        }
        return best
    }

    /** Size of one format: what the site says, or its bitrate × length. */
    private fun size(f: JSONObject, duration: Double?): Long? =
        f.num("filesize")?.toLong() ?: f.num("filesize_approx")?.toLong()
            ?: f.num("tbr")?.let { tbr -> duration?.let { (tbr * 1000 / 8 * it).roundToLong() } }

    private fun isAudioOnly(f: JSONObject) = f.optString("vcodec") == "none" && f.optString("acodec") != "none"
    private fun hasAudio(f: JSONObject) = f.optString("acodec").let { it.isNotBlank() && it != "none" && it != "null" }
    private fun hasVideo(f: JSONObject) = f.optString("vcodec") != "none" && (f.num("height") != null || f.num("width") != null)

    /** The sound that goes with the picture (AAC preferred, like the download itself). */
    private fun bestAudio(formats: JSONArray, duration: Double?): Pair<JSONObject, Long?>? {
        var best: JSONObject? = null; var bestScore = -1.0
        for (i in 0 until formats.length()) formats.optJSONObject(i)?.let { f ->
            if (!isAudioOnly(f)) return@let
            val aac = f.optString("acodec").startsWith("mp4a")
            val score = (if (aac) 10_000.0 else 0.0) + (f.num("abr") ?: f.num("tbr") ?: 0.0)
            if (score > bestScore) { bestScore = score; best = f }
        }
        return best?.let { it to size(it, duration) }
    }

    fun videoOptions(formats: JSONArray, duration: Double?): List<VideoOpt> {
        val audio = bestAudio(formats, duration)
        val byHeight = HashMap<Int, Pair<Double, Long?>>()   // height → (score, size)
        for (i in 0 until formats.length()) formats.optJSONObject(i)?.let { f ->
            if (!hasVideo(f)) return@let
            val h = (f.num("height") ?: return@let).toInt()
            if (h < 100) return@let
            if (f.optString("protocol").startsWith("mhtml")) return@let   // storyboards, not video
            val h264 = f.optString("vcodec").startsWith("avc")
            val score = (if (h264) 100_000.0 else 0.0) + (f.num("tbr") ?: f.num("vbr") ?: 0.0)
            val own = size(f, duration)
            val total = when {
                hasAudio(f) -> own
                own == null -> null
                else -> own + (audio?.second ?: 0L)
            }
            val cur = byHeight[h]
            if (cur == null || score > cur.first) byHeight[h] = score to total
        }
        return byHeight.entries.sortedByDescending { it.key }.map { VideoOpt(it.key, it.value.second) }
    }

    /** Typical MP3 at the best quality yt-dlp makes (about 245 kbit/s). */
    private const val MP3_BPS = 245_000.0 / 8

    /** How much the download will weigh with this choice, or null if the site did not say. */
    fun estimate(info: Info, c: Choice): Long? {
        val d = info.duration
        val full: Long? = when (c.mode) {
            Mode.Video -> pick(info, c.height)?.bytes ?: info.anyBytes.takeIf { info.videos.isEmpty() }
            Mode.Audio -> if (c.audio == AudioFormat.Mp3) d?.let { (it * MP3_BPS).roundToLong() } else info.audioBytes
        }
        full ?: return null
        val len = c.length(d) ?: return full
        return if (d != null && d > 0) (full * (len / d)).roundToLong() else full
    }

    /** The quality that will really come for a chosen height (the best at or below it). */
    fun pick(info: Info, height: Int?): VideoOpt? =
        if (height == null) info.videos.firstOrNull()
        else info.videos.firstOrNull { it.height <= height } ?: info.videos.lastOrNull()

    fun heightLabel(h: Int): String = when {
        h >= 2100 -> "4K"; h >= 1400 -> "1440p"; else -> "${h}p"
    }

    fun mb(bytes: Long?): String {
        bytes ?: return "?"
        val m = bytes / 1_048_576.0
        return when {
            m >= 1024 -> String.format(java.util.Locale.ROOT, "%.1f GB", m / 1024).replace('.', ',')
            m >= 10 -> "${m.roundToLong()} MB"
            m >= 1 -> String.format(java.util.Locale.ROOT, "%.1f MB", m).replace('.', ',')
            else -> "${max(1, (bytes / 1024.0).roundToLong())} KB"
        }
    }
}

/**
 * WhatsApp's limits for a video sent in a chat (its help page, dez/2026): 64 MB at 480p on any
 * connection, 100 MB at 720p on a good one; anything bigger only as a document (up to 2 GB).
 * Status: at most 90 seconds.
 */
object Whats {
    const val SAFE = 64L * 1_048_576
    const val GOOD = 100L * 1_048_576
    const val DOC = 2048L * 1_048_576
    const val STATUS_SECONDS = 90.0
    /** What we shrink to when it does not fit (a little under the safe limit). */
    const val TARGET = 60L * 1_048_576

    enum class Fit { Yes, GoodNet, Document, TooBig, Unknown }

    fun fit(bytes: Long?): Fit = when {
        bytes == null -> Fit.Unknown
        bytes <= SAFE -> Fit.Yes
        bytes <= GOOD -> Fit.GoodNet
        bytes <= DOC -> Fit.Document
        else -> Fit.TooBig
    }

    fun text(f: Fit): String = when (f) {
        Fit.Yes -> "Cabe no WhatsApp"
        Fit.GoodNet -> "Cabe no WhatsApp com internet boa (até 100 MB)"
        Fit.Document -> "Grande demais para vídeo no WhatsApp (só como documento)"
        Fit.TooBig -> "Grande demais até para documento no WhatsApp"
        Fit.Unknown -> "O site não diz o tamanho: confiro depois de baixar"
    }

    fun status(seconds: Double?): Boolean = seconds != null && seconds <= STATUS_SECONDS

    /** How a video of this length gets made to fit: the height and the picture bitrate (bit/s). */
    data class Shrink(val height: Int, val videoBps: Int, val audioBps: Int, val poor: Boolean)

    fun shrink(seconds: Double, target: Long = TARGET): Shrink {
        val audio = 128_000   // AAC as Android and ffmpeg make it by default
        val total = target * 8 * 0.94 / max(1.0, seconds)          // a little room for the container
        val video = (total - audio).toInt().coerceAtLeast(120_000)
        val h = when {
            video >= 1_800_000 -> 720
            video >= 800_000 -> 480
            video >= 400_000 -> 360
            else -> 240
        }
        return Shrink(h, video.coerceAtMost(4_000_000), audio, video < 300_000)
    }
}

/** Times typed by the person: "1:12", "72", "1:02:03", "1:12,5". */
object Clock {
    fun parse(s: String): Double? {
        val t = s.trim().replace(',', '.')
        if (t.isEmpty()) return null
        val parts = t.split(':')
        if (parts.size > 3) return null
        var total = 0.0
        for (p in parts) {
            val v = p.toDoubleOrNull() ?: return null
            if (v < 0) return null
            total = total * 60 + v
        }
        return total
    }

    fun format(sec: Double?): String {
        sec ?: return "--:--"
        val s = max(0.0, sec)
        val whole = s.toLong()
        val h = whole / 3600; val m = (whole % 3600) / 60; val r = whole % 60
        val tenth = ((s - whole) * 10).toInt()
        val base = if (h > 0) "%d:%02d:%02d".format(h, m, r) else "%d:%02d".format(m, r)
        return if (tenth > 0) "$base,$tenth" else base
    }
}
