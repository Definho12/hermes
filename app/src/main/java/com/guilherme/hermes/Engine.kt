package com.guilherme.hermes

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import com.guilherme.hermes.shared.Choice
import com.guilherme.hermes.shared.Formats
import com.guilherme.hermes.shared.Info
import com.guilherme.hermes.shared.Media
import com.guilherme.hermes.shared.Mode
import com.guilherme.hermes.shared.Whats
import com.guilherme.hermes.shared.Photos
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/** A saved file: where it is (to open or share it) and what kind it is. */
data class Saved(val uri: String, val name: String, val mime: String)

enum class State { Queued, Running, Done, Failed, Canceled }

data class Item(
    val id: Long,
    val source: String,
    val choice: Choice,
    val state: State = State.Queued,
    val title: String = "",
    val pct: Float = 0f,
    val message: String = "Na fila",
    /** Full error text from yt-dlp, shown when the person taps a failed download. */
    val detail: String = "",
    val files: List<Saved> = emptyList(),
    val time: Long = System.currentTimeMillis(),
    /** The cover shown in the list (from the link, read before downloading). */
    val cover: String? = null,
    /** Length of the whole video in seconds, when known. */
    val duration: Double? = null,
    /** Size of what was saved. */
    val bytes: Long = 0,
) {
    val site: String get() = Formats.site(source)
    val active: Boolean get() = state == State.Queued || state == State.Running
    val shownTitle: String get() = title.ifBlank {
        if (source.startsWith("ytsearch")) "“${source.substringAfter(':')}”" else source
    }
}

/**
 * Downloads one thing at a time with yt-dlp and puts the result where the phone's other apps
 * see it: videos in Filmes/Swallow (gallery), audio in Música/Swallow.
 */
object Engine {
    private const val TAG = "Swallow"
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ready = CompletableDeferred<Boolean>()
    private val updated = CompletableDeferred<Unit>()
    private var initError = ""
    private val queue = Channel<Long>(Channel.UNLIMITED)
    private val ids = AtomicLong(System.currentTimeMillis())
    @Volatile private var runningId = -1L
    private val canceled: MutableSet<Long> = java.util.Collections.synchronizedSet(HashSet())

    private val _items = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = _items

    private val _version = MutableStateFlow<String?>(null)
    val version: StateFlow<String?> = _version
    private val _updateStatus = MutableStateFlow<String?>(null)
    val updateStatus: StateFlow<String?> = _updateStatus

    private val prefs by lazy { app.getSharedPreferences("hermes", Context.MODE_PRIVATE) }

    var lastChoice: Choice
        get() = Choice.decode(prefs.getString("choice", null))
        set(v) { prefs.edit().putString("choice", v.encode()).apply() }

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        _items.value = loadHistory()
        scope.launch {
            val ok = try {
                YoutubeDL.init(app)
                FFmpeg.init(app)
                _version.value = YoutubeDL.version(app)
                true
            } catch (e: Throwable) {
                Log.e(TAG, "init failed", e)
                initError = e.stackTraceToString().take(3000)
                _updateStatus.value = "O motor de download não iniciou"
                false
            }
            ready.complete(ok)
            // sites change all the time: keep yt-dlp fresh (at most every 12 hours)
            if (ok && System.currentTimeMillis() - prefs.getLong("lastUpdate", 0L) > 12 * 3600_000L) {
                if (doUpdate()) prefs.edit().putLong("lastUpdate", System.currentTimeMillis()).apply()
            }
            updated.complete(Unit)
        }
        scope.launch {
            updated.await()
            for (id in queue) {
                if (id in canceled) continue
                runningId = id
                try {
                    run(id)
                } catch (e: Throwable) {
                    Log.e(TAG, "download crashed", e)
                    set(id) { it.copy(state = State.Failed, message = "Erro inesperado: ${e.message ?: e}", detail = e.stackTraceToString().take(3000)) }
                }
                runningId = -1L
                saveHistory()
            }
        }
    }

    /**
     * Adds one download per link (or one search) in the text. [info] is what was read from the
     * link beforehand (title, cover, length), when there is a single one. Returns how many were added.
     */
    fun enqueue(text: String, choice: Choice, info: Info? = null): Int {
        val entries = Formats.split(text)
        for (e in entries) {
            val src = Formats.source(e) ?: continue
            val id = ids.incrementAndGet()
            val i = info?.takeIf { entries.size == 1 }
            val c = if (i?.isPlaylist == true) choice.copy(playlist = true) else choice
            _items.update { listOf(Item(id, src, c, title = i?.title.orEmpty(), cover = i?.thumbnail, duration = i?.duration)) + it }
            queue.trySend(id)
        }
        if (entries.isNotEmpty()) {
            lastChoice = choice.forNext()
            DownloadService.start(app)
        }
        return entries.size
    }

    /** Reads a link without downloading it: title, cover, length, qualities and sizes. */
    suspend fun probe(source: String): Info = kotlinx.coroutines.withContext(Dispatchers.IO) {
        if (!ready.await()) error("O motor de download não iniciou")
        try { YoutubeDL.destroyProcessById("probe") } catch (_: Throwable) {}
        val req = YoutubeDLRequest(source)
        req.addCommands(Media.probeArgs(source))
        val out = try {
            YoutubeDL.execute(req, "probe", false, null).out
        } catch (e: Throwable) {
            error(Formats.friendly(e.message ?: ""))
        }
        val json = Media.jsonIn(out) ?: error(Formats.friendly(out))
        Media.parse(json, source)
    }

    fun retry(id: Long) {
        canceled.remove(id)
        set(id) { it.copy(state = State.Queued, pct = 0f, message = "Na fila", detail = "") }
        queue.trySend(id)
        DownloadService.start(app)
    }

    fun cancel(id: Long) {
        canceled.add(id)
        set(id) { it.copy(state = State.Canceled, message = "Cancelado", pct = 0f) }
        if (runningId == id) try { YoutubeDL.destroyProcessById("dl-$id") } catch (_: Throwable) {}
        saveHistory()
    }

    fun remove(id: Long) {
        _items.update { l -> l.filterNot { it.id == id && !it.active } }
        saveHistory()
    }

    fun clearFinished() {
        _items.update { l -> l.filter { it.active } }
        saveHistory()
    }

    fun updateYtDlp() {
        scope.launch {
            if (!ready.await()) { _updateStatus.value = "O motor de download não iniciou"; return@launch }
            if (doUpdate()) prefs.edit().putLong("lastUpdate", System.currentTimeMillis()).apply()
        }
    }

    private fun doUpdate(): Boolean {
        _updateStatus.value = "Atualizando…"
        return try {
            val r = YoutubeDL.updateYoutubeDL(app, YoutubeDL.UpdateChannel.NIGHTLY)
            _version.value = YoutubeDL.version(app)
            _updateStatus.value = if (r == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) "Já está atualizado" else "Atualizado!"
            true
        } catch (e: Throwable) {
            Log.e(TAG, "update failed", e)
            _updateStatus.value = "Não consegui atualizar agora"
            false
        }
    }

    // ---------- internals ----------

    private fun set(id: Long, change: (Item) -> Item) {
        _items.update { list -> list.map { if (it.id == id) change(it) else it } }
    }

    private fun get(id: Long) = _items.value.firstOrNull { it.id == id }

    private suspend fun run(id: Long) {
        val item = get(id) ?: return
        set(id) { it.copy(state = State.Running, pct = 0f, message = "Preparando…") }
        if (!ready.await()) {
            set(id) { it.copy(state = State.Failed, message = "O motor de download não iniciou", detail = initError) }
            return
        }
        val dir = File(app.cacheDir, "dl/$id").apply { deleteRecursively(); mkdirs() }
        val c = item.choice
        // A part of a video up to 20 minutes: download it whole and cut it here to the exact
        // second (yt-dlp alone would start at the nearest keyframe). Longer ones: only the part.
        val cutHere = c.trimmed && c.mode == Mode.Video && !c.playlist && (item.duration ?: Double.MAX_VALUE) <= 20 * 60
        val req = YoutubeDLRequest(item.source)
        req.addCommands(Formats.args(c, preciseCut = false, cutHere = !cutHere))
        req.addOption("-o", File(dir, Formats.TEMPLATE).absolutePath)
        if (item.source.startsWith("ytsearch")) req.addOption("--playlist-items", "1")

        var error = ""
        var lastUi = 0L
        var pos: Pair<Int, Int>? = null
        // a link to one photo (x.com/…/photo/1): yt-dlp only knows video, go straight to the picture
        val photoOnly = Photos.isPhotoLink(item.source)
        if (!photoOnly) try {
            YoutubeDL.execute(req, "dl-$id", false) { progress, _, line ->
                if (id in canceled) return@execute
                Formats.titleFrom(line)?.let { t -> set(id) { it.copy(title = t) } }
                Formats.step(line)?.let { s -> set(id) { it.copy(message = s, pct = 100f) } }
                Formats.playlistPos(line)?.let { pos = it }
                val now = System.currentTimeMillis()
                if (progress >= 0f && now - lastUi > 250) {
                    lastUi = now
                    val p = progress.coerceIn(0f, 100f)
                    val where = pos?.let { "${it.first} de ${it.second} · " } ?: ""
                    set(id) { it.copy(pct = p, message = "${where}Baixando · ${p.toInt()}%") }
                }
            }
        } catch (e: Throwable) {
            error = e.message ?: e.toString()
            Log.w(TAG, "yt-dlp: $error")
        }
        if (id in canceled) { dir.deleteRecursively(); return }

        var made = dir.listFiles().orEmpty().filter { f ->
            f.isFile && f.length() > 0 && f.extension.lowercase() !in Formats.leftovers && !f.name.contains(".temp.") &&
                !Regex("\\.f\\d+[-\\w]*\\.\\w+$").containsMatchIn(f.name)
        }.sortedBy { it.lastModified() }
        // no video there: maybe it is a post with only pictures
        var photoTrace = ""
        if (made.isEmpty() && (photoOnly || Photos.tweet(item.source) != null || Photos.worthTrying(error))) {
            set(id) { it.copy(message = "Procurando a mídia do post…", pct = 0f) }
            val pd = File(dir, "fotos").apply { mkdirs() }
            made = try {
                Photos.download(item.source, pd) { i, n -> set(id) { it.copy(message = if (n > 1) "Baixando $i de $n" else "Baixando do post", pct = 100f * (i - 1) / n) } }
            } catch (e: Throwable) { emptyList() }
            photoTrace = Photos.trace.toString()
            if (id in canceled) { dir.deleteRecursively(); return }
        }
        if (made.isEmpty()) {
            val msg = if (photoOnly) "Não consegui pegar a imagem ou o GIF desse post" else Formats.friendly(error)
            val detail = listOf(error, photoTrace).filter { it.isNotBlank() }.joinToString("\n\nImagens:\n")
            set(id) { it.copy(state = State.Failed, message = msg, detail = detail.take(4000)) }
            dir.deleteRecursively()
            return
        }

        // exact cut and/or WhatsApp size, with the phone's video encoder
        if (made.size == 1 && c.mode == Mode.Video && !c.playlist && made[0].extension.lowercase() in setOf("mp4", "mkv", "webm", "mov")) {
            val f = made[0]
            val whole = Edit.seconds(f) ?: item.duration
            val len = if (cutHere) c.length(whole) else whole
            val predicted = if (cutHere && whole != null && len != null && whole > 0) (f.length() * (len / whole)).toLong() else f.length()
            val shrink = if (c.whatsapp && predicted > Whats.SAFE && len != null) Whats.shrink(len) else null
            if (cutHere || shrink != null) {
                val out = File(dir, "editado-" + f.nameWithoutExtension + ".mp4")
                val what = if (shrink != null) "Diminuindo para o WhatsApp" else "Cortando o trecho"
                set(id) { it.copy(message = "$what…", pct = 0f) }
                try {
                    Edit.run(app, f, out, if (cutHere) c.start else null, if (cutHere) c.end else null, shrink) { p ->
                        set(id) { it.copy(message = "$what · $p%", pct = p.toFloat()) }
                    }
                    if (id in canceled) { dir.deleteRecursively(); return }
                    val finalName = File(dir, f.nameWithoutExtension + ".mp4")
                    f.delete(); out.renameTo(finalName)
                    made = listOf(finalName)
                } catch (e: Throwable) {
                    Log.e(TAG, "edit failed", e)
                    if (id in canceled) { dir.deleteRecursively(); return }
                    set(id) { it.copy(state = State.Failed, message = if (shrink != null) "Não consegui diminuir o vídeo" else "Não consegui cortar o trecho",
                        detail = e.stackTraceToString().take(3000)) }
                    dir.deleteRecursively()
                    return
                }
            }
        }

        set(id) { it.copy(message = "Salvando…", pct = 100f) }
        val bytes = made.sumOf { it.length() }
        val saved = ArrayList<Saved>()
        var saveError = ""
        for (f in made) {
            try {
                saved += save(f)
            } catch (e: Throwable) {
                Log.e(TAG, "save failed", e)
                saveError = e.message ?: e.toString()
            }
        }
        dir.deleteRecursively()
        if (saved.isEmpty()) {
            set(id) { it.copy(state = State.Failed, message = "Não consegui salvar o arquivo", detail = saveError) }
            return
        }
        val title = if (saved.size == 1) saved[0].name.substringBeforeLast('.') else get(id)?.title.orEmpty()
        val msg = if (saved.size == 1) "Pronto" else "Pronto · ${saved.size} arquivos"
        set(id) { it.copy(state = State.Done, message = msg, pct = 100f, files = saved, title = it.title.ifBlank { title }, detail = "", bytes = bytes) }
        DownloadService.notifyDone(app, get(id)!!)
    }

    fun folderFor(mime: String): String = when {
        mime.startsWith("video") -> Environment.DIRECTORY_MOVIES + "/Swallow"
        mime.startsWith("audio") -> Environment.DIRECTORY_MUSIC + "/Swallow"
        mime.startsWith("image") -> Environment.DIRECTORY_PICTURES + "/Swallow"
        else -> Environment.DIRECTORY_DOWNLOADS + "/Swallow"
    }

    private fun mimeOf(f: File): String {
        val ext = f.extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "opus", "ogg" -> "audio/ogg"
            "m4a" -> "audio/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            else -> "application/octet-stream"
        }
    }

    /** Copies a finished file into the shared storage (never replacing anything already there). */
    private fun save(f: File): Saved {
        val mime = mimeOf(f)
        val collection = when {
            mime.startsWith("video") -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            mime.startsWith("audio") -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            mime.startsWith("image") -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folderFor(mime))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val r = app.contentResolver
        val uri: Uri = r.insert(collection, values) ?: error("o Android não deixou criar o arquivo")
        try {
            r.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out, 256 * 1024) } }
            r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            r.delete(uri, null, null)
            throw e
        }
        // the name Android actually used (it adds " (1)" when the name is taken)
        val name = r.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: f.name
        return Saved(uri.toString(), name, mime)
    }

    /** A few made-up downloads in every state, for the build machine's screenshots. */
    fun demo() {
        val MB = 1_048_576L
        _items.value = listOf(
            Item(1, "https://www.youtube.com/watch?v=demo1", Choice(Mode.Video, 1080), State.Running, "Pôr do sol em Ouro Preto — timelapse 4K",
                62f, "Baixando · 62%", cover = "demo:b", duration = 312.0),
            Item(2, "https://www.tiktok.com/@cozinha/video/1", Choice(Mode.Video, 720, start = 12.0, end = 47.5, whatsapp = true), State.Done,
                "Receita de pão de queijo em 30 segundos", 100f, "Pronto", files = listOf(Saved("", "a.mp4", "video/mp4")), cover = "demo:c", bytes = 18 * MB),
            Item(3, "https://x.com/a/status/1", Choice(), State.Failed, "", 0f, "Esse conteúdo é privado", detail = "ERROR: [twitter] 1: private"),
            Item(4, "ytsearch1:lofi para estudar", Choice(Mode.Audio), State.Done, "Lofi para estudar — 1 hora", 100f, "Pronto",
                files = listOf(Saved("", "a.mp3", "audio/mpeg")), cover = "demo:a", bytes = 82 * MB),
        )
        _version.value = "2026.12.20"
    }

    // ---------- history (finished downloads survive closing the app) ----------

    private fun saveHistory() {
        val arr = JSONArray()
        for (it in _items.value.filter { !it.active }.take(150)) {
            arr.put(JSONObject().apply {
                put("id", it.id); put("source", it.source); put("choice", it.choice.encode())
                put("state", it.state.name); put("title", it.title); put("message", it.message)
                put("detail", it.detail.take(2000)); put("time", it.time)
                put("cover", it.cover ?: ""); put("duration", it.duration ?: -1.0); put("bytes", it.bytes)
                put("files", JSONArray().apply {
                    it.files.forEach { s -> put(JSONObject().put("uri", s.uri).put("name", s.name).put("mime", s.mime)) }
                })
            })
        }
        prefs.edit().putString("history", arr.toString()).apply()
    }

    private fun loadHistory(): List<Item> = try {
        val arr = JSONArray(prefs.getString("history", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val fs = o.optJSONArray("files") ?: JSONArray()
            Item(
                id = o.getLong("id"), source = o.getString("source"), choice = Choice.decode(o.optString("choice")),
                state = runCatching { State.valueOf(o.getString("state")) }.getOrDefault(State.Failed),
                title = o.optString("title"), pct = 100f, message = o.optString("message"),
                detail = o.optString("detail"), time = o.optLong("time"),
                cover = o.optString("cover").takeIf { it.isNotBlank() }, duration = o.optDouble("duration", -1.0).takeIf { it > 0 },
                bytes = o.optLong("bytes", 0),
                files = (0 until fs.length()).map { k ->
                    val s = fs.getJSONObject(k); Saved(s.getString("uri"), s.getString("name"), s.getString("mime"))
                },
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}
