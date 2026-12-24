package hermes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guilherme.hermes.shared.Act
import com.guilherme.hermes.shared.Choice
import com.guilherme.hermes.shared.DownloadCard
import com.guilherme.hermes.shared.Formats
import com.guilherme.hermes.shared.Ico
import com.guilherme.hermes.shared.Icon
import com.guilherme.hermes.shared.Mode
import com.guilherme.hermes.shared.OptionsCard
import com.guilherme.hermes.shared.Pal
import com.guilherme.hermes.shared.Photos
import com.guilherme.hermes.shared.Pill
import com.guilherme.hermes.shared.Probe
import com.guilherme.hermes.shared.SmallAction
import com.guilherme.hermes.shared.T
import com.guilherme.hermes.shared.Tone
import com.guilherme.hermes.shared.doneLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** What is on the screen; the build machine's screenshots set it from outside. */
object UiState {
    var text by mutableStateOf("")
    var probe by mutableStateOf<Probe>(Probe.Idle)
    var choice by mutableStateOf(Choice())
    var details by mutableStateOf<Item?>(null)
    /** true while the screenshots are being taken: no reading of links. */
    var demo = false
    var search by mutableStateOf(0)
}

private val listRx = Regex("list=|/playlist|/sets/|/album/|/channel/|/@[^/]+/?(videos)?$")

@Composable
fun App(window: java.awt.Window) {
    LaunchedEffect(Unit) { UiState.choice = Settings.choice }
    // read the link a moment after it is pasted; plain words only when "Buscar" is pressed
    LaunchedEffect(UiState.text, UiState.search) {
        if (UiState.demo) return@LaunchedEffect
        val text = UiState.text
        val entries = Formats.split(text)
        val hasLink = Formats.linkIn(text) != null
        when {
            entries.isEmpty() -> { UiState.probe = Probe.Idle; return@LaunchedEffect }
            entries.size > 1 -> { UiState.probe = Probe.Many(entries.size); return@LaunchedEffect }
            !hasLink && UiState.search == 0 -> { UiState.probe = Probe.Idle; return@LaunchedEffect }
        }
        delay(if (hasLink) 350 else 0)
        val src = Formats.source(entries[0]) ?: return@LaunchedEffect
        if (Photos.isPhotoLink(src)) { UiState.probe = Probe.Failed(src, "Clique em Baixar para salvar a imagem ou o GIF.", "Foto ou GIF do post"); return@LaunchedEffect }
        UiState.probe = Probe.Reading(src)
        UiState.probe = try {
            val info = withContext(Dispatchers.IO) { Engine.probe(src) }
            UiState.choice = UiState.choice.copy(start = null, end = null)
            Probe.Ready(info)
        } catch (e: Throwable) {
            Probe.Failed(src, (e.message ?: "Erro") + ". Dá para tentar baixar mesmo assim.")
        }
    }
    fun clear() { UiState.text = ""; UiState.probe = Probe.Idle; UiState.search = 0 }
    fun download() {
        val info = (UiState.probe as? Probe.Ready)?.info
        if (Engine.enqueue(UiState.text, UiState.choice, info) > 0) { UiState.choice = UiState.choice.forNext(); clear() }
    }

    Column(Modifier.fillMaxSize().background(Pal.Bg)) {
        TopBar(window)
        Row(Modifier.fillMaxSize().padding(start = 22.dp, end = 12.dp, top = 18.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            // ---- left: the link and its options
            val left = rememberScrollState()
            Box(Modifier.width(480.dp).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().verticalScroll(left).padding(end = 12.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    LinkBox()
                    AnimatedVisibility(UiState.probe != Probe.Idle, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        OptionsCard(UiState.probe, UiState.choice, { UiState.choice = it }, listRx.containsMatchIn(UiState.text), { u, m -> Cover(u, m) }, ::download, ::clear, compact = true)
                    }
                    if (UiState.probe == Probe.Idle) Welcome()
                }
                VerticalScrollbar(rememberScrollbarAdapter(left), Modifier.align(Alignment.CenterEnd).fillMaxHeight(), style = barStyle())
            }
            // ---- right: the downloads
            DownloadList(Modifier.weight(1f).fillMaxHeight())
        }
    }

    UiState.details?.let { d -> Details(d) }
}

@Composable
private fun barStyle() = ScrollbarStyle(minimalHeight = 32.dp, thickness = 6.dp, shape = RoundedCornerShape(3.dp), hoverDurationMillis = 200,
    unhoverColor = Pal.Border.copy(alpha = 0.6f), hoverColor = Pal.Faint)

@Composable
private fun TopBar(window: java.awt.Window) {
    Row(Modifier.fillMaxWidth().background(Pal.Bar).padding(start = 22.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource("img/mark.png"), null, Modifier.size(28.dp))
        Spacer(Modifier.width(10.dp))
        T("Swallow", Pal.Text, 20.sp, FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Pal.Surface).border(1.dp, Pal.Line, RoundedCornerShape(10.dp)).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.Folder, Pal.Faint, 15.dp); Spacer(Modifier.width(8.dp))
            T(prettyPath(Settings.folder), Pal.Sub, 13.sp, Modifier.widthIn(max = 340.dp), lines = 1)
            Spacer(Modifier.width(4.dp))
            SmallAction("Abrir", Ico.Open, Pal.Text) { openFolder(Settings.folder) }
            SmallAction("Trocar", Ico.Folder) { pickFolder(window) }
        }
    }
}

@Composable
private fun LinkBox() {
    val clip = LocalClipboardManager.current
    val text = UiState.text
    val words = text.isNotBlank() && Formats.linkIn(text) == null
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.Surface).border(1.dp, Pal.Line, RoundedCornerShape(20.dp)).padding(6.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (words) Ico.Search else Ico.Down, if (text.isBlank()) Pal.Faint else Pal.Accent, 18.dp)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                if (text.isEmpty()) T("Cole um link (ou vários, um por linha) ou pesquise", Pal.Faint, 15.sp, lines = 1)
                BasicTextField(
                    value = text, onValueChange = { UiState.text = it; UiState.search = 0 }, maxLines = 5,
                    textStyle = TextStyle(color = Pal.Text, fontSize = 15.sp, fontFamily = Inter),
                    cursorBrush = SolidColor(Pal.Accent),
                    modifier = Modifier.fillMaxWidth().onPreviewKeyEvent {
                        // Enter searches the words; Shift+Enter adds a line (several links)
                        if (it.key == Key.Enter && !it.isShiftPressed && words) {
                            if (it.type == KeyEventType.KeyDown) UiState.search++
                            true
                        } else false
                    },
                )
            }
            if (text.isEmpty()) Pill("Colar", Ico.Paste) { clip.getText()?.text?.let { UiState.text = it } }
            else Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { UiState.text = ""; UiState.search = 0 }, contentAlignment = Alignment.Center) { Icon(Ico.Close, Pal.Sub, 16.dp) }
        }
        if (words) com.guilherme.hermes.shared.Button("Buscar no YouTube", Modifier.fillMaxWidth().padding(4.dp), primary = false, icon = Ico.Search) { UiState.search++ }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Welcome() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        T("Baixe de onde quiser", Pal.Text, 16.sp, FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in listOf("YouTube", "TikTok", "Instagram", "X", "Facebook", "Reddit", "Kwai", "Twitch", "Pinterest", "SoundCloud", "Vimeo", "Threads", "Bluesky", "Dailymotion"))
                T(s, Pal.Sub, 13.sp, Modifier.clip(RoundedCornerShape(9.dp)).background(Pal.Surface).border(1.dp, Pal.Line, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
            T("e mais de 1.800 sites", Pal.Faint, 13.sp, Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
        }
        T("Cole o link e escolha a qualidade, um trecho do vídeo e se ele precisa caber no WhatsApp.", Pal.Faint, 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun DownloadList(modifier: Modifier) {
    val items = Engine.items
    val state = rememberLazyListState()
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Downloads", Pal.Text, 16.sp, FontWeight.SemiBold)
            val busy = items.count { it.active }
            if (busy > 0) T("  ·  $busy baixando", Pal.Accent, 13.sp, FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            if (items.any { !it.active }) SmallAction("Limpar concluídos", Ico.Close, Pal.Faint) { Engine.clearFinished() }
        }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = state, verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 22.dp)) {
                if (items.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, Pal.Line, RoundedCornerShape(18.dp)).padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Ico.Down, Pal.Faint, 26.dp)
                        T("Os seus downloads aparecem aqui", Pal.Sub, 14.sp)
                    }
                }
                items(items, key = { it.id }) { DownloadRow(it) }
                item { Footer() }
            }
            VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight(), style = barStyle())
        }
    }
}

@Composable
private fun DownloadRow(item: Item) {
    val tone = when (item.state) { State.Running -> Tone.Busy; State.Done -> Tone.Good; State.Failed -> Tone.Bad; else -> Tone.Normal }
    val video = item.files.firstOrNull()?.extension?.lowercase()?.let { it in setOf("mp4", "mkv", "webm", "mov") } ?: (item.choice.mode == Mode.Video)
    val acts = when (item.state) {
        State.Queued, State.Running -> listOf(Act("Cancelar", Ico.Stop) { Engine.cancel(item) })
        State.Done -> listOf(Act("Tirar da lista", Ico.Close) { Engine.remove(item) }, Act("Mostrar na pasta", Ico.Folder, true) { showInFolder(item) },
            Act("Abrir", Ico.Open, true) { openFile(item) })
        State.Failed -> listOf(Act("Tirar da lista", Ico.Close) { Engine.remove(item) }, Act("Detalhes", Ico.Alert) { UiState.details = item },
            Act("Tentar de novo", Ico.Retry, true) { Engine.retry(item) })
        State.Canceled -> listOf(Act("Tirar da lista", Ico.Close) { Engine.remove(item) }, Act("Tentar de novo", Ico.Retry, true) { Engine.retry(item) })
    }
    DownloadCard(
        title = item.shownTitle, meta = "${item.site} · ${item.choice.label}", status = item.message, tone = tone, pct = item.pct,
        mode = item.choice.mode, cover = item.cover, thumb = { u, m -> Cover(u, m) }, actions = acts,
        extra = if (item.state == State.Done && item.bytes > 0) doneLine(item.bytes, video) else null,
        onClick = when (item.state) { State.Done -> ({ openFile(item) }); State.Failed -> ({ UiState.details = item }); else -> null },
    )
}

@Composable
private fun Details(d: Item) {
    val clip = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = { UiState.details = null }, containerColor = Pal.Surface,
        title = { T(d.message, Pal.Text, 17.sp, FontWeight.SemiBold) },
        text = {
            Column(Modifier.width(560.dp).heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                T(d.source, Pal.Sub, 13.sp)
                Spacer(Modifier.height(10.dp))
                SelectionContainer { T(d.detail.ifBlank { "Sem mais detalhes." }, Pal.Faint, 12.sp, lineHeight = 16.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { Engine.retry(d); UiState.details = null }) { T("Tentar de novo", Pal.Accent, 14.sp, FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = { clip.setText(AnnotatedString(d.source + "\n\n" + d.detail)) }) { T("Copiar detalhes", Pal.Sub, 14.sp) } },
    )
}

@Composable
private fun Footer() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        T("Motor de download " + (Engine.version ?: "preparando…") + (Engine.updateStatus?.let { " · $it" } ?: ""), Pal.Faint, 12.sp, Modifier.weight(1f))
        SmallAction("Atualizar", Ico.Retry) { Engine.updateYtDlp() }
    }
}

// ---------- covers ----------

private val covers = ConcurrentHashMap<String, ImageBitmap>()

/** A cover from the internet (cached while the app is open), or one of the screenshots' samples. */
@Composable
fun Cover(url: String?, modifier: Modifier) {
    url ?: return
    var img by remember(url) { mutableStateOf(covers[url]) }
    LaunchedEffect(url) {
        if (img == null) img = withContext(Dispatchers.IO) { loadCover(url) }?.also { covers[url] = it }
    }
    img?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
}

private fun loadCover(url: String): ImageBitmap? = try {
    val bytes = if (url.startsWith("demo:")) {
        Thread.currentThread().contextClassLoader.getResourceAsStream("img/demo_${url.removePrefix("demo:")}.jpg")?.use { it.readBytes() }
    } else {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Swallow")
        c.inputStream.use { it.readBytes() }
    }
    bytes?.let { org.jetbrains.skia.Image.makeFromEncoded(it).toComposeImageBitmap() }
} catch (e: Exception) { Log.w("capa não carregou: $url (${e.message})"); null }

// ---------- files and folders ----------

fun prettyPath(f: File): String {
    val home = System.getProperty("user.home")
    return if (f.path.startsWith(home)) f.path.removePrefix(home).trimStart('\\', '/') else f.path
}

fun openFile(item: Item) {
    val f = item.files.firstOrNull { it.exists() }
    if (f == null) { UiState.details = null; item.message = "O arquivo não está mais na pasta"; return }
    if (item.files.size > 1) { openFolder(f.parentFile); return }
    try { Desktop.getDesktop().open(f) } catch (e: Exception) { Log.error("abrir arquivo", e); showInFolder(item) }
}

fun showInFolder(item: Item) {
    val f = item.files.firstOrNull { it.exists() } ?: return openFolder(Settings.folder)
    try {
        if (isWindows) ProcessBuilder("explorer.exe", "/select,", f.path).start()
        else Desktop.getDesktop().open(f.parentFile)
    } catch (e: Exception) { Log.error("mostrar na pasta", e) }
}

fun openFolder(dir: File) {
    try { dir.mkdirs(); Desktop.getDesktop().open(dir) } catch (e: Exception) { Log.error("abrir pasta", e) }
}

fun pickFolder(window: java.awt.Window) {
    val ch = javax.swing.JFileChooser(Settings.folder.takeIf { it.exists() } ?: File(System.getProperty("user.home")))
    ch.fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
    ch.dialogTitle = "Onde salvar os downloads"
    if (ch.showDialog(window, "Usar esta pasta") == javax.swing.JFileChooser.APPROVE_OPTION) {
        Settings.folder = ch.selectedFile
        Settings.save()
    }
}
