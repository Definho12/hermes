package com.guilherme.hermes.shared

// The look of Swallow and the screens both apps share (phone and PC): the options card that
// appears after a link is read, and the card of each download. Compose is the same on both.

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Neutral near-black base and one accent (Ciri's emerald), used only for what matters right now. */
object Pal {
    val Bg = Color(0xFF0E0F11)
    val Bar = Color(0xFF0B0C0E)
    val Surface = Color(0xFF15161A)
    val Field = Color(0xFF111215)
    val Raised = Color(0xFF1C1E22)
    val Line = Color(0xFF23252A)
    val Border = Color(0xFF2F3237)
    val Text = Color(0xFFEDEEF0)
    val Sub = Color(0xFFA2A6AE)
    val Faint = Color(0xFF6A6E76)
    val Accent = Color(0xFF8FD9AE)
    val AccentDim = Color(0xFF8FD9AE).copy(alpha = 0.13f)
    val OnAccent = Color(0xFF0B1F14)
    val Warn = Color(0xFFE8C07A)
    val WarnDim = Color(0xFFE8C07A).copy(alpha = 0.12f)
    val Bad = Color(0xFFF08A7E)
}

private val font: FontFamily? @Composable get() = MaterialTheme.typography.bodyMedium.fontFamily

@Composable
fun T(
    text: String, color: Color = Pal.Text, size: TextUnit = 14.sp, weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE, align: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified,
) = Text(text, color = color, fontSize = size, fontWeight = weight, fontFamily = font, maxLines = lines,
    overflow = TextOverflow.Ellipsis, modifier = modifier, textAlign = align, lineHeight = lineHeight)

/** Same, with the layout right after the size (T("…", color, 12.sp, Modifier.padding(…))). */
@Composable
fun T(
    text: String, color: Color, size: TextUnit, modifier: Modifier, lines: Int = Int.MAX_VALUE,
    lineHeight: TextUnit = TextUnit.Unspecified, weight: FontWeight = FontWeight.Normal,
) = T(text, color, size, weight, modifier, lines, null, lineHeight)

/** Small grey caps above a group of options. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier) =
    T(text.uppercase(), Pal.Faint, 11.sp, FontWeight.SemiBold, modifier.padding(start = 2.dp, bottom = 8.dp))

@Composable
fun Card(modifier: Modifier = Modifier, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.Surface).border(1.dp, Pal.Line, RoundedCornerShape(20.dp)).padding(pad), content = content)

/** Two or three options side by side, one chosen. */
@Composable
fun Segmented(options: List<Pair<String, Ico?>>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.Field).border(1.dp, Pal.Line, RoundedCornerShape(12.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, (label, ico) ->
            val on = i == selected
            Row(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(9.dp)).background(if (on) Pal.Raised else Color.Transparent)
                .clickable { onSelect(i) }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (ico != null) { Icon(ico, if (on) Pal.Accent else Pal.Faint, 16.dp); Spacer(Modifier.width(8.dp)) }
                T(label, if (on) Pal.Text else Pal.Sub, 14.sp, if (on) FontWeight.SemiBold else FontWeight.Normal, lines = 1)
            }
        }
    }
}

/** An option with an optional second line (e.g. "720p" over "38 MB"). */
@Composable
fun Option(label: String, sub: String?, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.widthIn(min = 76.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Pal.AccentDim else Pal.Field)
        .border(1.dp, if (on) Pal.Accent.copy(alpha = 0.55f) else Pal.Line, RoundedCornerShape(12.dp))
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T(label, if (on) Pal.Accent else Pal.Text, 14.sp, FontWeight.SemiBold, lines = 1)
        if (sub != null) T(sub, if (on) Pal.Accent.copy(alpha = 0.8f) else Pal.Faint, 12.sp, lines = 1)
    }
}

@Composable
fun Pill(label: String, icon: Ico?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(Pal.Raised).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, Pal.Sub, 15.dp); Spacer(Modifier.width(6.dp)) }
        T(label, Pal.Text, 13.sp, lines = 1)
    }
}

/** The main button (accent) or the quiet one next to it. */
@Composable
fun Button(label: String, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true, icon: Ico? = null, onClick: () -> Unit) {
    val bg = when { !enabled -> Pal.Raised; primary -> Pal.Accent; else -> Pal.Raised }
    val fg = when { !enabled -> Pal.Faint; primary -> Pal.OnAccent; else -> Pal.Text }
    Row(modifier.height(50.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, fg, 18.dp); Spacer(Modifier.width(8.dp)) }
        T(label, fg, 15.sp, FontWeight.SemiBold, lines = 1)
    }
}

@Composable
fun SmallAction(label: String, icon: Ico, color: Color = Pal.Sub, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(9.dp)).clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, color, 15.dp); Spacer(Modifier.width(6.dp)); T(label, color, 13.sp, lines = 1)
    }
}

@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) = Switch(
    checked = on, onCheckedChange = onChange,
    colors = SwitchDefaults.colors(checkedThumbColor = Pal.OnAccent, checkedTrackColor = Pal.Accent,
        uncheckedThumbColor = Pal.Sub, uncheckedTrackColor = Pal.Field, uncheckedBorderColor = Pal.Border),
)

@Composable
fun Progress(pct: Float, modifier: Modifier = Modifier) = LinearProgressIndicator(
    progress = { (pct / 100f).coerceIn(0f, 1f) }, modifier = modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
    color = Pal.Accent, trackColor = Pal.Raised, gapSize = 0.dp, drawStopIndicator = {},
)

/** A placeholder where a cover is still loading or missing. */
@Composable
fun NoCover(mode: Mode, modifier: Modifier = Modifier) {
    Box(modifier.background(Brush.linearGradient(listOf(Pal.Raised, Pal.Field))), contentAlignment = Alignment.Center) {
        Icon(if (mode == Mode.Audio) Ico.Audio else Ico.Video, Pal.Faint, 22.dp)
    }
}

/** A small dark label on top of a cover (the length, "Playlist"). */
@Composable
fun BoxScope.Badge(text: String, alignment: Alignment = Alignment.BottomEnd) {
    T(text, Color.White, 12.sp, FontWeight.SemiBold, Modifier.align(alignment).padding(8.dp).clip(RoundedCornerShape(6.dp))
        .background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 7.dp, vertical = 3.dp), lines = 1)
}

// ---------------------------------------------------------------- the options card

/** What the screen knows about the text in the box. */
sealed class Probe {
    data object Idle : Probe()
    data class Reading(val source: String) : Probe()
    data class Ready(val info: Info) : Probe()
    /** The link could not be read: it can still be tried with the usual options. */
    data class Failed(val source: String, val message: String, val heading: String = "Não consegui ver as opções desse link") : Probe()
    /** Several links pasted at once: no reading, the same options for all. */
    data class Many(val count: Int) : Probe()
}

/**
 * Everything to decide before downloading: format, quality (with size), the whole video or
 * a part, and whether it fits WhatsApp. [thumb] draws a cover from its address (each app loads
 * pictures its own way).
 */
@Composable
fun OptionsCard(
    probe: Probe, choice: Choice, setChoice: (Choice) -> Unit, listLink: Boolean,
    thumb: @Composable (String?, Modifier) -> Unit, onDownload: () -> Unit, onCancel: () -> Unit,
    /** PC: the cover beside the title, so the whole card fits the window. */
    compact: Boolean = false,
) {
    val info = (probe as? Probe.Ready)?.info
    Card(Modifier.animateContentSize(), pad = 0.dp) {
        // ---- what it is
        when (probe) {
            is Probe.Reading -> Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 96.dp, height = 54.dp).clip(RoundedCornerShape(10.dp)).background(Pal.Raised))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    T("Lendo o link…", Pal.Text, 15.sp, FontWeight.Medium)
                    T(Formats.site(probe.source), Pal.Faint, 13.sp, lines = 1)
                    Spacer(Modifier.height(10.dp)); Progress(35f, Modifier.width(120.dp))
                }
            }
            is Probe.Ready -> if (compact) SideHeader(probe.info, choice.mode, thumb) else Header(probe.info, choice.mode, thumb)
            is Probe.Failed -> Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Pal.WarnDim), contentAlignment = Alignment.Center) { Icon(Ico.Alert, Pal.Warn, 18.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    T(probe.heading, Pal.Text, 15.sp, FontWeight.Medium)
                    T(probe.message, Pal.Sub, 13.sp, lineHeight = 18.sp)
                }
            }
            is Probe.Many -> Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Pal.AccentDim), contentAlignment = Alignment.Center) { Icon(Ico.Down, Pal.Accent, 18.dp) }
                Spacer(Modifier.width(12.dp))
                Column { T("${probe.count} links", Pal.Text, 15.sp, FontWeight.SemiBold); T("As mesmas opções para todos", Pal.Faint, 13.sp) }
            }
            Probe.Idle -> {}
        }
        if (probe is Probe.Reading || probe == Probe.Idle) return@Card

        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            // ---- video or audio
            val audioOnly = info != null && !info.isPlaylist && info.audioOnly
            if (audioOnly && choice.mode == Mode.Video) LaunchedEffect(Unit) { setChoice(choice.copy(mode = Mode.Audio)) }
            if (!audioOnly) Column {
                Label("Formato")
                Segmented(listOf("Vídeo" to Ico.Video, "Só o áudio" to Ico.Audio), if (choice.mode == Mode.Video) 0 else 1,
                    { setChoice(choice.copy(mode = if (it == 0) Mode.Video else Mode.Audio)) })
            }

            // ---- quality, with what each one weighs
            Column {
                Label("Qualidade")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (choice.mode == Mode.Video) {
                        val opts = info?.videos.orEmpty()
                        if (opts.isNotEmpty()) {
                            val chosen = Media.pick(info!!, choice.height)?.height
                            for (o in opts) {
                                val sz = Media.estimate(info, choice.copy(height = o.height))
                                Option(Media.heightLabel(o.height), sz?.let { Media.mb(it) }, o.height == chosen) { setChoice(choice.copy(height = o.height)) }
                            }
                        } else for (q in Quality.entries) Option(q.label, null, choice.height == q.height) { setChoice(choice.copy(height = q.height)) }
                    } else {
                        for (a in AudioFormat.entries) {
                            val sz = info?.let { Media.estimate(it, choice.copy(audio = a)) }
                            Option(a.label, sz?.let { Media.mb(it) }, choice.audio == a) { setChoice(choice.copy(audio = a)) }
                        }
                    }
                }
                if (choice.mode == Mode.Audio) T(
                    if (choice.audio == AudioFormat.Mp3) "MP3 toca em qualquer lugar." else "Original: o som como o site tem, sem converter.",
                    Pal.Faint, 12.sp, Modifier.padding(top = 8.dp, start = 2.dp))
            }

            // ---- whole or a part
            val d = info?.duration
            if (info != null && !info.isPlaylist && !info.live && d != null && d > 1) Trim(choice, setChoice, d)

            // ---- the list
            if (info?.isPlaylist == true) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Ico.Down, Pal.Sub, 16.dp); Spacer(Modifier.width(8.dp))
                T("Vai baixar os ${info.count} itens da lista", Pal.Sub, 13.sp)
            } else if (listLink) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("Baixar a lista inteira", Pal.Text, 14.sp)
                    T("Desligado: só o vídeo do link", Pal.Faint, 12.sp)
                }
                Toggle(choice.playlist) { setChoice(choice.copy(playlist = it)) }
            }

            // ---- WhatsApp
            if (choice.mode == Mode.Video && info?.isPlaylist != true) WhatsBox(info, choice, setChoice)

            // ---- go
            val total = info?.let { Media.estimate(it, choice) }
            val shrinking = choice.whatsapp && total != null && total > Whats.SAFE
            val label = when {
                probe is Probe.Many -> "Baixar ${probe.count} links"
                shrinking -> "Baixar · ≈ ${Media.mb(Whats.TARGET)}"
                total != null -> "Baixar · ${Media.mb(total)}"
                else -> "Baixar"
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button("Cancelar", primary = false, onClick = onCancel)
                Button(label, Modifier.weight(1f), icon = Ico.Down, onClick = onDownload)
            }
        }
    }
}

@Composable
private fun Header(info: Info, mode: Mode, thumb: @Composable (String?, Modifier) -> Unit) {
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(Pal.Raised)) {
        if (info.thumbnail != null) thumb(info.thumbnail, Modifier.fillMaxSize()) else NoCover(mode, Modifier.fillMaxSize())
        when {
            info.isPlaylist -> Badge("Playlist · ${info.count}")
            info.live -> Badge("AO VIVO")
            info.duration != null -> Badge(Clock.format(info.duration))
        }
    }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
        T(info.title.ifBlank { "Sem título" }, Pal.Text, 17.sp, FontWeight.SemiBold, lines = 2, lineHeight = 22.sp)
        Spacer(Modifier.height(3.dp))
        T(listOf(info.site, info.uploader).filter { it.isNotBlank() }.joinToString(" · "), Pal.Faint, 13.sp, lines = 1)
    }
}

@Composable
private fun SideHeader(info: Info, mode: Mode, thumb: @Composable (String?, Modifier) -> Unit) {
    Row(Modifier.padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(width = 176.dp, height = 99.dp).clip(RoundedCornerShape(12.dp)).background(Pal.Raised)) {
            if (info.thumbnail != null) thumb(info.thumbnail, Modifier.fillMaxSize()) else NoCover(mode, Modifier.fillMaxSize())
            when {
                info.isPlaylist -> Badge("Playlist · ${info.count}")
                info.live -> Badge("AO VIVO")
                info.duration != null -> Badge(Clock.format(info.duration))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            T(info.title.ifBlank { "Sem título" }, Pal.Text, 16.sp, FontWeight.SemiBold, lines = 3, lineHeight = 21.sp)
            Spacer(Modifier.height(4.dp))
            T(listOf(info.site, info.uploader).filter { it.isNotBlank() }.joinToString(" · "), Pal.Faint, 13.sp, lines = 2)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Trim(choice: Choice, setChoice: (Choice) -> Unit, d: Double) {
    Column {
        Label("Trecho")
        Segmented(listOf("Vídeo inteiro" to null, "Só um trecho" to Ico.Cut), if (choice.trimmed) 1 else 0, {
            setChoice(if (it == 0) choice.copy(start = null, end = null)
                else choice.copy(start = choice.start ?: 0.0, end = choice.end ?: min(d, max(10.0, d / 4))))
        })
        AnimatedVisibility(choice.trimmed, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            val a = (choice.start ?: 0.0).coerceIn(0.0, d); val b = (choice.end ?: d).coerceIn(a, d)
            Column(Modifier.padding(top = 12.dp)) {
                RangeSlider(
                    value = a.toFloat()..b.toFloat(), valueRange = 0f..d.toFloat(),
                    onValueChange = { r -> setChoice(choice.copy(start = r.start.toDouble().roundTenth(), end = r.endInclusive.toDouble().roundTenth())) },
                    colors = SliderDefaults.colors(thumbColor = Pal.Accent, activeTrackColor = Pal.Accent, inactiveTrackColor = Pal.Raised),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimeBox("Início", a, Modifier.weight(1f), 0.0, b - 0.5) { setChoice(choice.copy(start = it)) }
                    Spacer(Modifier.width(10.dp))
                    TimeBox("Fim", b, Modifier.weight(1f), a + 0.5, d) { setChoice(choice.copy(end = it)) }
                }
                Spacer(Modifier.height(8.dp))
                T("Trecho de ${Clock.format(b - a)} (o vídeo tem ${Clock.format(d)})", Pal.Faint, 12.sp, Modifier.padding(start = 2.dp))
            }
        }
    }
}

private fun Double.roundTenth() = (this * 10).roundToInt() / 10.0

/** A time the person can type ("1:12") or nudge one second at a time. */
@Composable
private fun TimeBox(label: String, value: Double, modifier: Modifier, min: Double, max: Double, set: (Double) -> Unit) {
    var text by remember { mutableStateOf(Clock.format(value)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) { if (!focused) text = Clock.format(value) }
    val bad = Clock.parse(text)?.let { it < min - 0.05 || it > max + 0.05 } ?: true
    Column(modifier) {
        T(label, Pal.Faint, 12.sp, Modifier.padding(start = 2.dp, bottom = 4.dp))
        Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(11.dp)).background(Pal.Field)
            .border(1.dp, if (focused && bad) Pal.Bad.copy(alpha = 0.7f) else if (focused) Pal.Accent.copy(alpha = 0.5f) else Pal.Line, RoundedCornerShape(11.dp)),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clickable { set((value - 1).coerceIn(min, max)) }, contentAlignment = Alignment.Center) { Icon(Ico.Minus, Pal.Sub, 14.dp) }
            BasicTextField(
                value = text,
                onValueChange = { t -> text = t; Clock.parse(t)?.let { v -> if (v in min..max) set(v) } },
                singleLine = true,
                textStyle = TextStyle(color = Pal.Text, fontSize = 15.sp, fontFamily = font, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(Pal.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { text = Clock.format(value) }),
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused; if (!it.isFocused) text = Clock.format(value) },
            )
            Box(Modifier.size(40.dp).clickable { set((value + 1).coerceIn(min, max)) }, contentAlignment = Alignment.Center) { Icon(Ico.Plus, Pal.Sub, 14.dp) }
        }
    }
}

/** Says if the video fits WhatsApp, and offers to make it fit. */
@Composable
private fun WhatsBox(info: Info?, choice: Choice, setChoice: (Choice) -> Unit) {
    val size = info?.let { Media.estimate(it, choice.copy(whatsapp = false)) }
    val len = choice.length(info?.duration)
    val fit = Whats.fit(size)
    val ok = fit == Whats.Fit.Yes
    val shrink = len?.let { Whats.shrink(it) }
    val color = when { ok || (choice.whatsapp && shrink != null) -> Pal.Accent; fit == Whats.Fit.Unknown -> Pal.Sub; else -> Pal.Warn }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (color == Pal.Warn) Pal.WarnDim else Pal.Field)
        .border(1.dp, Pal.Line, RoundedCornerShape(14.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Ico.Chat, color, 18.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                val head = when {
                    choice.whatsapp && !ok && shrink != null -> "Vai sair com ≈ ${Media.mb(Whats.TARGET)} em ${shrink.height}p: cabe no WhatsApp"
                    size != null -> "${Media.mb(size)} · ${Whats.text(fit)}"
                    else -> Whats.text(fit)
                }
                T(head, color, 14.sp, FontWeight.Medium, lineHeight = 19.sp)
                if (len != null) T(
                    if (Whats.status(len)) "Dá para postar no Status (até 90 s)" else "Para o Status, escolha um trecho de até 90 s",
                    Pal.Faint, 12.sp, Modifier.padding(top = 2.dp))
            }
        }
        if (!ok && len != null && shrink != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("Deixar no tamanho do WhatsApp", Pal.Text, 14.sp)
                T(if (shrink.poor) "Vai ficar com qualidade baixa: corte um trecho menor" else "Diminui o vídeo para caber (≈ ${Media.mb(Whats.TARGET)})",
                    if (shrink.poor) Pal.Warn else Pal.Faint, 12.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(10.dp))
            Toggle(choice.whatsapp) { setChoice(choice.copy(whatsapp = it)) }
        } else if (fit == Whats.Fit.Unknown) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("Garantir que cabe no WhatsApp", Pal.Text, 14.sp)
                T("Se passar do limite, eu diminuo depois de baixar", Pal.Faint, 12.sp)
            }
            Spacer(Modifier.width(10.dp))
            Toggle(choice.whatsapp) { setChoice(choice.copy(whatsapp = it)) }
        }
    }
}

// ---------------------------------------------------------------- one download

enum class Tone { Normal, Busy, Good, Bad }

data class Act(val label: String, val icon: Ico, val strong: Boolean = false, val onClick: () -> Unit)

/** One download in the list: cover, title, what it is, where it is, and what can be done with it. */
@Composable
fun DownloadCard(
    title: String, meta: String, status: String, tone: Tone, pct: Float, mode: Mode, cover: String?,
    thumb: @Composable (String?, Modifier) -> Unit, actions: List<Act>, extra: String? = null, onClick: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Pal.Surface).border(1.dp, Pal.Line, RoundedCornerShape(18.dp))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(12.dp).animateContentSize()) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(width = 104.dp, height = 58.dp).clip(RoundedCornerShape(10.dp)).background(Pal.Raised)) {
                if (cover != null) thumb(cover, Modifier.fillMaxSize()) else NoCover(mode, Modifier.fillMaxSize())
                if (tone == Tone.Good || tone == Tone.Bad) Box(Modifier.align(Alignment.TopStart).padding(5.dp).size(20.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (tone == Tone.Good) Pal.Accent else Pal.Bad), contentAlignment = Alignment.Center) {
                    Icon(if (tone == Tone.Good) Ico.Check else Ico.Alert, Pal.OnAccent, 12.dp)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T(title, Pal.Text, 14.sp, FontWeight.Medium, lines = 2, lineHeight = 19.sp)
                Spacer(Modifier.height(2.dp))
                T(meta, Pal.Faint, 12.sp, lines = 1)
                Spacer(Modifier.height(3.dp))
                T(status, when (tone) { Tone.Bad -> Pal.Bad; Tone.Busy -> Pal.Accent; else -> Pal.Sub }, 13.sp, lines = 2)
                if (extra != null) T(extra, if (extra.contains("Cabe")) Pal.Accent else Pal.Faint, 12.sp, lines = 1)
            }
        }
        if (tone == Tone.Busy) { Spacer(Modifier.height(10.dp)); Progress(pct) }
        if (actions.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            for (a in actions) SmallAction(a.label, a.icon, if (a.strong) Pal.Text else Pal.Faint, a.onClick)
        }
    }
}

/** "48 MB · Cabe no WhatsApp" for a finished video. */
fun doneLine(bytes: Long, video: Boolean): String =
    if (video) "${Media.mb(bytes)} · ${Whats.text(Whats.fit(bytes))}" else Media.mb(bytes)
