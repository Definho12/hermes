package hermes

import com.guilherme.hermes.shared.AudioFormat
import com.guilherme.hermes.shared.Choice
import com.guilherme.hermes.shared.Mode
import com.guilherme.hermes.shared.Whats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Real downloads through yt-dlp + ffmpeg, from a small 10-second video served by the build
 * machine (HERMES_TEST_URL, see the workflow): read the link, download whole and a part, shrink.
 */
class DownloadTest {
    private fun ffprobe(f: File, what: String): String =
        ProcessBuilder("ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", what, "-of", "default=nw=1:nk=1", f.path)
            .redirectErrorStream(true).start().inputStream.bufferedReader().readText().trim().lines().first()

    @Test fun everything() {
        val url = System.getenv("HERMES_TEST_URL")
        assumeTrue("no test server", !url.isNullOrBlank())
        val out = File(System.getProperty("java.io.tmpdir"), "hermes-test-out").apply { deleteRecursively(); mkdirs() }
        Settings.folder = out
        Engine.init()

        // read the link before downloading
        val info = Engine.probe(url!!)
        println("INFO: $info")
        assertTrue("no title: $info", info.title.isNotBlank())

        assertEquals(4, Engine.enqueue("$url\n", Choice(Mode.Video, 720)) +
            Engine.enqueue(url, Choice(Mode.Audio, audio = AudioFormat.Mp3)) +
            Engine.enqueue(url, Choice(Mode.Video, 720, start = 2.0, end = 5.0)) +
            Engine.enqueue("nada aqui https://localhost:1/nao-existe.mp4", Choice()))
        val end = System.currentTimeMillis() + 240_000
        while (Engine.items.any { it.active } && System.currentTimeMillis() < end) Thread.sleep(300)

        val (bad, part, audio, video) = Engine.items.toList()  // newest first
        println(Engine.items.joinToString("\n") { "${it.state} ${it.message} ${it.files} ${it.bytes} ${it.detail.takeLast(600)}" })
        assertEquals(State.Done, video.state)
        assertTrue("video file: ${video.files}", video.files.single().name.endsWith(".mp4"))
        assertTrue("video bytes: ${video.bytes}", video.bytes > 10_000)
        assertEquals(State.Done, audio.state)
        assertTrue("audio file: ${audio.files} ${audio.message}", audio.files.single().name.endsWith(".mp3"))
        assertEquals(State.Failed, bad.state)
        assertEquals("Sem internet ou o site não respondeu", bad.message)

        // only the part from 0:02 to 0:05, to the exact second
        assertEquals("part: ${part.message} ${part.detail.takeLast(600)}", State.Done, part.state)
        val secs = Engine.seconds(part.files.single())!!
        assertTrue("part is $secs s long", secs in 2.7..3.3)

        // the same title three times in the same folder gets new names, never replacing
        assertEquals("files: ${out.listFiles()!!.map { it.name }}", 3, out.listFiles()!!.size)

        // making a video fit WhatsApp: smaller picture, H.264 + AAC
        val small = File(out, "pequeno.mp4")
        assertTrue("shrink failed: ${Engine.lastFfmpeg}", Engine.shrink(video.files.single(), small, Whats.Shrink(240, 150_000, 64_000, false), 10.0, Item(1, url, Choice())))
        assertEquals("240", ffprobe(small, "stream=height"))
        assertEquals("h264", ffprobe(small, "stream=codec_name"))
        // what was asked: (150 + 64) kbit/s × 10 s ≈ 270 KB, with some room
        assertTrue("small is ${small.length()} bytes", small.length() < 450_000)
    }
}
