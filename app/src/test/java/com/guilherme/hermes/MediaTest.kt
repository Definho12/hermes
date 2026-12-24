package com.guilherme.hermes

import com.guilherme.hermes.shared.AudioFormat
import com.guilherme.hermes.shared.Choice
import com.guilherme.hermes.shared.Clock
import com.guilherme.hermes.shared.Formats
import com.guilherme.hermes.shared.Media
import com.guilherme.hermes.shared.Mode
import com.guilherme.hermes.shared.Whats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTest {
    private val MB = 1_048_576L

    // a trimmed-down yt-dlp -J answer for a 10-minute video
    private val yt = """{"id":"x","title":"Pôr do sol","uploader":"Canal","webpage_url":"https://www.youtube.com/watch?v=x",
      "extractor_key":"Youtube","duration":600,"thumbnail":"https://i.ytimg.com/vi/x/maxresdefault.jpg","formats":[
      {"format_id":"sb0","vcodec":"none","acodec":"none","protocol":"mhtml","height":45},
      {"format_id":"140","vcodec":"none","acodec":"mp4a.40.2","abr":129,"filesize":9700000},
      {"format_id":"251","vcodec":"none","acodec":"opus","abr":140,"filesize":10000000},
      {"format_id":"137","vcodec":"avc1.640028","acodec":"none","height":1080,"tbr":4400,"filesize":330000000},
      {"format_id":"248","vcodec":"vp9","acodec":"none","height":1080,"tbr":3000,"filesize":225000000},
      {"format_id":"136","vcodec":"avc1.4d401f","acodec":"none","height":720,"tbr":2200,"filesize_approx":165000000},
      {"format_id":"135","vcodec":"avc1.4d401e","acodec":"none","height":480,"tbr":1100},
      {"format_id":"18","vcodec":"avc1.42001E","acodec":"mp4a.40.2","height":360,"tbr":600,"filesize":45000000}]}"""

    @Test fun readsALink() {
        val i = Media.parse(yt, "https://youtu.be/x")
        assertEquals("Pôr do sol", i.title); assertEquals("Canal", i.uploader); assertEquals("YouTube", i.site)
        assertEquals(600.0, i.duration!!, 0.01)
        assertEquals(listOf(1080, 720, 480, 360), i.videos.map { it.height })
        // 1080p: the H.264 one (what the download prefers) + the AAC sound
        assertEquals(330_000_000L + 9_700_000L, i.videos[0].bytes)
        assertEquals(165_000_000L + 9_700_000L, i.videos[1].bytes)
        // no size given: bitrate × length
        assertEquals(1100 * 1000 / 8 * 600L + 9_700_000L, i.videos[2].bytes)
        // already has sound: nothing added
        assertEquals(45_000_000L, i.videos[3].bytes)
        assertEquals(9_700_000L, i.audioBytes)
    }

    @Test fun estimatesWithTrim() {
        val i = Media.parse(yt, "https://youtu.be/x")
        val whole = Media.estimate(i, Choice(Mode.Video, 720))!!
        val part = Media.estimate(i, Choice(Mode.Video, 720, start = 60.0, end = 120.0))!!
        assertEquals(whole / 10.0, part.toDouble(), whole * 0.01)
        // a height that the video does not have: the next one below
        assertEquals(480, Media.pick(i, 600)!!.height)
        assertEquals(1080, Media.pick(i, null)!!.height)
        assertTrue(Media.estimate(i, Choice(Mode.Audio, audio = AudioFormat.Mp3))!! in 15 * MB..20 * MB)
    }

    @Test fun playlistsAndSearches() {
        val pl = Media.parse("""{"_type":"playlist","title":"Mix","entries":[{"id":"a","thumbnails":[{"url":"https://t/a.jpg","width":120}]},{"id":"b"}]}""", "https://youtube.com/playlist?list=1")
        assertTrue(pl.isPlaylist); assertEquals(2, pl.count); assertEquals("https://t/a.jpg", pl.thumbnail)
        val s = Media.parse("""{"_type":"playlist","entries":[{"title":"Achado","duration":61,"formats":[{"vcodec":"avc1","acodec":"mp4a","height":720,"filesize":5000000}]}]}""", "ytsearch1:achado")
        assertFalse(s.isPlaylist); assertEquals("Achado", s.title); assertEquals(5_000_000L, s.videos[0].bytes)
        assertEquals("{\"a\":1}", Media.jsonIn("WARNING: algo\n{\"a\":1}\n"))
    }

    @Test fun directFilesAndAudioSites() {
        // a direct .mp4: the generic reader gives no height and no codec
        val direct = Media.parse("""{"title":"Video de teste","formats":[{"url":"http://x/v.mp4","ext":"mp4","filesize":154902}]}""", "http://x/v.mp4")
        assertFalse(direct.audioOnly)
        assertEquals(154902L, Media.estimate(direct, Choice(Mode.Video)))
        val sc = Media.parse("""{"title":"Faixa","duration":200,"formats":[{"vcodec":"none","acodec":"opus","abr":128,"filesize":3200000}]}""", "https://soundcloud.com/a/b")
        assertTrue(sc.audioOnly)
    }

    @Test fun whatsappRules() {
        assertEquals(Whats.Fit.Yes, Whats.fit(40 * MB))
        assertEquals(Whats.Fit.GoodNet, Whats.fit(80 * MB))
        assertEquals(Whats.Fit.Document, Whats.fit(500 * MB))
        assertEquals(Whats.Fit.Unknown, Whats.fit(null))
        assertTrue(Whats.status(90.0)); assertFalse(Whats.status(91.0))
        val short = Whats.shrink(120.0)   // 2 minutes into 60 MB: plenty
        assertEquals(720, short.height); assertFalse(short.poor)
        val long = Whats.shrink(3600.0)   // 1 hour into 60 MB: tiny picture
        assertEquals(240, long.height); assertTrue(long.poor)
        // the result really fits: (video + audio) × seconds ≤ 60 MB
        assertTrue((short.videoBps + short.audioBps) / 8.0 * 120 <= Whats.TARGET)
    }

    @Test fun clock() {
        assertEquals(72.0, Clock.parse("1:12")!!, 0.0)
        assertEquals(3723.0, Clock.parse("1:02:03")!!, 0.0)
        assertEquals(72.5, Clock.parse("1:12,5")!!, 0.0001)
        assertEquals(45.0, Clock.parse("45")!!, 0.0)
        assertNull(Clock.parse("a:b")); assertNull(Clock.parse(""))
        assertEquals("1:12", Clock.format(72.0)); assertEquals("1:02:03", Clock.format(3723.0)); assertEquals("0:05,5", Clock.format(5.5))
    }

    @Test fun trimArgs() {
        val a = Formats.args(Choice(Mode.Video, 720, start = 30.0, end = 105.5))
        assertEquals("*30-105.5", a[a.indexOf("--download-sections") + 1])
        assertTrue("--force-keyframes-at-cuts" in a)
        val fromStart = Formats.args(Choice(Mode.Audio, end = 60.0), preciseCut = false)
        assertEquals("*0-60", fromStart[fromStart.indexOf("--download-sections") + 1])
        assertFalse("--force-keyframes-at-cuts" in fromStart)
        assertFalse("--download-sections" in Formats.args(Choice(Mode.Video, start = 3.0), cutHere = false))
        assertEquals("Vídeo · 720p · 0:30–1:45,5 · WhatsApp", Choice(Mode.Video, 720, start = 30.0, end = 105.5, whatsapp = true).label)
        assertEquals(Choice(Mode.Video, 1080), Choice.decode("Video|P1080|Mp3|false"))   // saved by version 1
    }
}
