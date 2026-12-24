package com.guilherme.hermes

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.guilherme.hermes.shared.Act
import com.guilherme.hermes.shared.Choice
import com.guilherme.hermes.shared.DownloadCard
import com.guilherme.hermes.shared.Formats
import com.guilherme.hermes.shared.Ico
import com.guilherme.hermes.shared.Icon
import com.guilherme.hermes.shared.Info
import com.guilherme.hermes.shared.Mode
import com.guilherme.hermes.shared.OptionsCard
import com.guilherme.hermes.shared.Pal
import com.guilherme.hermes.shared.Photos
import com.guilherme.hermes.shared.Pill
import com.guilherme.hermes.shared.Probe
import com.guilherme.hermes.shared.T
import com.guilherme.hermes.shared.Tone
import com.guilherme.hermes.shared.doneLine
import kotlinx.coroutines.delay

/** What the build machine's screenshots show (null = the real app). */
data class Demo(val text: String, val probe: Probe, val choice: Choice)

private val listRx = Regex("list=|/playlist|/sets/|/album/|/channel/|/@[^/]+/?(videos)?$")

@Composable
fun SwallowApp(incoming: String?, onIncomingUsed: () -> Unit, demo: Demo? = null) {
    val items by Engine.items.collectAsState()
    var text by remember { mutableStateOf(demo?.text ?: "") }
    var choice by remember { mutableStateOf(demo?.choice ?: Engine.lastChoice) }
    var probe by remember { mutableStateOf(demo?.probe ?: Probe.Idle) }
    var search by remember { mutableStateOf(0) }       // bumps when the person asks to search the words
    var details by remember { mutableStateOf<Item?>(null) }
    val focus = LocalFocusManager.current

    // a link shared from another app lands in the box and is read right away
    LaunchedEffect(incoming) { if (incoming != null) { text = incoming; onIncomingUsed() } }

    // read the link (after a short pause in typing); plain words only when "Buscar" is pressed
    LaunchedEffect(text, search) {
        if (demo != null) return@LaunchedEffect
        val entries = Formats.split(text)
        val hasLink = Formats.linkIn(text) != null
        when {
            entries.isEmpty() -> { probe = Probe.Idle; return@LaunchedEffect }
            entries.size > 1 -> { probe = Probe.Many(entries.size); return@LaunchedEffect }
            !hasLink && search == 0 -> { probe = Probe.Idle; return@LaunchedEffect }
        }
        delay(if (hasLink) 350 else 0)
        val src = Formats.source(entries[0]) ?: return@LaunchedEffect
        if (Photos.isPhotoLink(src)) { probe = Probe.Failed(src, "Toque em Baixar para salvar a imagem ou o GIF.", "Foto ou GIF do post"); return@LaunchedEffect }
        probe = Probe.Reading(src)
        probe = try {
            val info = Engine.probe(src)
            choice = choice.copy(start = null, end = null)
            Probe.Ready(info)
        } catch (e: Throwable) {
            Probe.Failed(src, (e.message ?: "Erro") + ". Dá para tentar baixar mesmo assim.")
        }
    }

    fun clear() { text = ""; probe = Probe.Idle; search = 0; focus.clearFocus() }
    fun download() {
        val info = (probe as? Probe.Ready)?.info
        if (Engine.enqueue(text, choice, info) > 0) { choice = choice.forNext(); clear() }
    }

    Column(Modifier.fillMaxSize().background(Pal.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        // ---- top
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(painterResource(R.drawable.mark), null, Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            T("Swallow", Pal.Text, 22.sp, FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            val busy = items.count { it.active }
            if (busy > 0) T("$busy baixando", Pal.Accent, 13.sp, FontWeight.Medium, Modifier.padding(end = 8.dp))
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { LinkBox(text, { text = it; search = 0 }, onSearch = { search++ }) }
            item {
                AnimatedVisibility(probe != Probe.Idle, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    OptionsCard(probe, choice, { choice = it }, listRx.containsMatchIn(text), { u, m -> Cover(u, m) }, ::download, ::clear)
                }
            }
            if (items.isEmpty() && probe == Probe.Idle) item { Welcome() }
            if (items.isNotEmpty()) item {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("Downloads", Pal.Text, 16.sp, FontWeight.SemiBold, Modifier.weight(1f))
                    if (items.any { !it.active }) T("Limpar concluídos", Pal.Faint, 13.sp,
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable { Engine.clearFinished() }.padding(horizontal = 8.dp, vertical = 6.dp))
                }
            }
            items(items, key = { it.id }) { DownloadRow(it) { d -> details = d } }
            item { Footer() }
        }
    }

    details?.let { d -> Details(d) { details = null } }
}

/** Shows a cover from the internet (or one of the build machine's sample pictures). */
@Composable
fun Cover(url: String?, modifier: Modifier) {
    when {
        url == null -> {}
        url.startsWith("demo:") -> androidx.compose.foundation.Image(painterResource(when (url) {
            "demo:a" -> R.drawable.demo_a; "demo:b" -> R.drawable.demo_b; else -> R.drawable.demo_c
        }), null, modifier, contentScale = ContentScale.Crop)
        else -> AsyncImage(model = url, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    }
}

@Composable
private fun LinkBox(text: String, setText: (String) -> Unit, onSearch: () -> Unit) {
    val clip = LocalClipboardManager.current
    val words = text.isNotBlank() && Formats.linkIn(text) == null
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.Surface).border(1.dp, Pal.Line, RoundedCornerShape(20.dp)).padding(6.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (words) Ico.Search else Ico.Down, if (text.isBlank()) Pal.Faint else Pal.Accent, 18.dp)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                if (text.isEmpty()) T("Cole um link ou pesquise um vídeo", Pal.Faint, 15.sp, lines = 1)
                BasicTextField(
                    value = text, onValueChange = setText, maxLines = 4,
                    textStyle = TextStyle(color = Pal.Text, fontSize = 15.sp, fontFamily = Inter),
                    cursorBrush = SolidColor(Pal.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = if (words) ImeAction.Search else ImeAction.Done),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (text.isEmpty()) Pill("Colar", Ico.Paste) { clip.getText()?.text?.let(setText) }
            else Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { setText("") }, contentAlignment = Alignment.Center) { Icon(Ico.Close, Pal.Sub, 16.dp) }
        }
        if (words) com.guilherme.hermes.shared.Button("Buscar no YouTube", Modifier.fillMaxWidth().padding(4.dp), primary = false, icon = Ico.Search, onClick = onSearch)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Welcome() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        T("Baixe de onde quiser", Pal.Text, 16.sp, FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in listOf("YouTube", "TikTok", "Instagram", "X", "Facebook", "Reddit", "Kwai", "Twitch", "Pinterest", "SoundCloud", "Vimeo", "Threads", "Bluesky", "Dailymotion"))
                T(s, Pal.Sub, 13.sp, Modifier.clip(RoundedCornerShape(9.dp)).background(Pal.Surface).border(1.dp, Pal.Line, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
            T("e mais de 1.800 sites", Pal.Faint, 13.sp, Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
        }
        T("Dica: em qualquer app, toque em Compartilhar e escolha Swallow.", Pal.Faint, 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun DownloadRow(item: Item, onDetails: (Item) -> Unit) {
    val ctx = LocalContext.current
    val tone = when (item.state) {
        State.Running -> Tone.Busy; State.Done -> Tone.Good; State.Failed -> Tone.Bad; else -> Tone.Normal
    }
    val video = item.files.firstOrNull()?.mime?.startsWith("video") ?: (item.choice.mode == Mode.Video)
    val acts = when (item.state) {
        State.Queued, State.Running -> listOf(Act("Cancelar", Ico.Stop) { Engine.cancel(item.id) })
        State.Done -> listOfNotNull(
            Act("Tirar", Ico.Close) { Engine.remove(item.id) },
            if (item.files.size == 1) Act("Compartilhar", Ico.Share, strong = true) { share(ctx, item) } else null,
            Act("Abrir", Ico.Open, strong = true) { open(ctx, item) },
        )
        State.Failed -> listOf(Act("Tirar", Ico.Close) { Engine.remove(item.id) }, Act("Detalhes", Ico.Alert) { onDetails(item) },
            Act("Tentar de novo", Ico.Retry, strong = true) { Engine.retry(item.id) })
        State.Canceled -> listOf(Act("Tirar", Ico.Close) { Engine.remove(item.id) }, Act("Tentar de novo", Ico.Retry, strong = true) { Engine.retry(item.id) })
    }
    DownloadCard(
        title = item.shownTitle, meta = "${item.site} · ${item.choice.label}", status = item.message, tone = tone, pct = item.pct,
        mode = item.choice.mode, cover = item.cover, thumb = { u, m -> Cover(u, m) }, actions = acts,
        extra = if (item.state == State.Done && item.bytes > 0) doneLine(item.bytes, video) else null,
        onClick = when (item.state) { State.Done -> ({ open(ctx, item) }); State.Failed -> ({ onDetails(item) }); else -> null },
    )
}

@Composable
private fun Details(d: Item, close: () -> Unit) {
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = close, containerColor = Pal.Surface,
        title = { T(d.message, Pal.Text, 17.sp, FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                T(d.source, Pal.Sub, 13.sp)
                Spacer(Modifier.height(10.dp))
                SelectionContainer { T(d.detail.ifBlank { "Sem mais detalhes." }, Pal.Faint, 12.sp, lineHeight = 16.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { Engine.retry(d.id); close() }) { T("Tentar de novo", Pal.Accent, 14.sp, FontWeight.SemiBold) } },
        dismissButton = {
            TextButton(onClick = {
                clip.setText(AnnotatedString(d.source + "\n\n" + d.detail))
                Toast.makeText(ctx, "Copiado", Toast.LENGTH_SHORT).show()
            }) { T("Copiar detalhes", Pal.Sub, 14.sp) }
        },
    )
}

@Composable
private fun Footer() {
    val version by Engine.version.collectAsState()
    val status by Engine.updateStatus.collectAsState()
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T("Vídeos ficam em Filmes › Swallow, fotos em Imagens › Swallow e áudios em Música › Swallow.", Pal.Faint, 12.sp, lineHeight = 17.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Motor de download " + (version ?: "preparando…") + (status?.let { " · $it" } ?: ""), Pal.Faint, 12.sp, Modifier.weight(1f))
            T("Atualizar", Pal.Sub, 12.sp, Modifier.clip(RoundedCornerShape(8.dp)).clickable { Engine.updateYtDlp() }.padding(horizontal = 8.dp, vertical = 6.dp))
        }
    }
}

private fun open(ctx: Context, item: Item) {
    val f = item.files.firstOrNull() ?: return
    val i = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(f.uri), f.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { ctx.startActivity(i) } catch (_: Exception) {
        Toast.makeText(ctx, "O arquivo não existe mais ou não há app para abrir", Toast.LENGTH_SHORT).show()
    }
}

private fun share(ctx: Context, item: Item) {
    val f = item.files.firstOrNull() ?: return
    val i = Intent(Intent.ACTION_SEND).setType(f.mime).putExtra(Intent.EXTRA_STREAM, Uri.parse(f.uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { ctx.startActivity(Intent.createChooser(i, "Compartilhar")) } catch (_: Exception) {}
}
