package hermes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.delay
import java.io.File

fun main() {
    try {
        realMain()
    } catch (e: Throwable) {
        Log.error("abrir o Swallow", e)
        try {
            javax.swing.JOptionPane.showMessageDialog(
                null, "O Swallow não conseguiu abrir:\n${e::class.java.simpleName}: ${e.message}\n\nDetalhes em %APPDATA%\\Swallow\\log.txt",
                "Swallow", javax.swing.JOptionPane.ERROR_MESSAGE
            )
        } catch (_: Throwable) {}
        kotlin.system.exitProcess(1)
    }
}

object Win {
    var window: java.awt.Window? = null
    var state: androidx.compose.ui.window.WindowState? = null
    fun bringToFront() {
        state?.isMinimized = false
        window?.let { it.toFront(); it.requestFocus() }
    }
}

private fun realMain() {
    Log.w("iniciando (Java ${System.getProperty("java.version")}, ${System.getProperty("os.name")})")
    Thread.setDefaultUncaughtExceptionHandler { t, e -> Log.error("thread ${t.name}", e) }
    val shot = System.getenv("HERMES_SCREENSHOT")
    if (shot != null) System.setProperty("skiko.renderApi", "SOFTWARE")
    if (shot == null && !SingleInstance.claim { Win.bringToFront() }) return
    javax.swing.SwingUtilities.invokeAndWait {
        Settings.load()
        Engine.init()
        if (shot != null) { Engine.demo(); UiState.demo = true }
    }

    application {
        val state = rememberWindowState(width = 1200.dp, height = 800.dp)
        fun quit() {
            Log.w("saindo")
            Settings.save(); Engine.cancelAll(); Engine.saveHistory()
            exitApplication(); kotlin.system.exitProcess(0)
        }
        Window(
            onCloseRequest = {
                val busy = Engine.items.count { it.active }
                if (busy == 0 || shot != null) quit()
                else {
                    val r = javax.swing.JOptionPane.showConfirmDialog(
                        Win.window, "Ainda tem $busy download(s) em andamento. Fechar e cancelar?",
                        "Swallow", javax.swing.JOptionPane.YES_NO_OPTION, javax.swing.JOptionPane.QUESTION_MESSAGE,
                    )
                    if (r == javax.swing.JOptionPane.YES_OPTION) quit()
                }
            },
            title = "Swallow",
            icon = painterResource("img/icon.png"),
            state = state,
        ) {
            window.minimumSize = java.awt.Dimension(980, 620)
            SideEffect { Win.window = window; Win.state = state }
            LaunchedEffect(window) { TitleBar.applyDark(window) }
            SwallowTheme { App(window) }
            if (shot != null) ScreenshotRunner(shot, window) { quit() }
        }
    }
}

// ---------- screenshot check (build machine only) ----------

@Composable
private fun ScreenshotRunner(path: String, window: java.awt.Window, done: () -> Unit) {
    LaunchedEffect(Unit) {
        val MB = 1_048_576L
        val info = com.guilherme.hermes.shared.Info(
            "https://www.youtube.com/watch?v=demo", "Pôr do sol em Ouro Preto — timelapse 4K", "Viagem Lenta", "YouTube", 312.0, "demo:b",
            videos = listOf(2160 to 800, 1440 to 420, 1080 to 210, 720 to 95, 480 to 48, 360 to 30).map { com.guilherme.hermes.shared.VideoOpt(it.first, it.second * MB) },
            audioBytes = 5 * MB,
        )
        val c = com.guilherme.hermes.shared.Choice(com.guilherme.hermes.shared.Mode.Video, 720)
        fun shot(n: Int) = capture(window, path.replace(".png", "-$n.png"))
        delay(3000)
        // 1: a link read, with a part of it chosen (fits WhatsApp)
        UiState.text = info.source; UiState.probe = com.guilherme.hermes.shared.Probe.Ready(info); UiState.choice = c.copy(start = 75.0, end = 140.0)
        delay(1500); shot(1)
        // 2: the whole video at 720p (too big for WhatsApp: offers to shrink)
        UiState.choice = c; delay(900); shot(2)
        // 3: shrinking turned on
        UiState.choice = c.copy(whatsapp = true); delay(900); shot(3)
        // 4: reading a link
        UiState.probe = com.guilherme.hermes.shared.Probe.Reading(info.source); delay(900); shot(4)
        // 5: what went wrong with a download
        UiState.text = ""; UiState.probe = com.guilherme.hermes.shared.Probe.Idle
        UiState.details = Engine.items.firstOrNull { it.state == State.Failed }; delay(1000); shot(5)
        // 6: first time (nothing yet)
        UiState.details = null; Engine.items.clear(); delay(900); shot(6)
        done()
    }
}

private fun capture(w: java.awt.Window, path: String) {
    try {
        val r = java.awt.Rectangle(w.locationOnScreen, w.size)
        val img = java.awt.Robot().createScreenCapture(r)
        javax.imageio.ImageIO.write(img, "png", File(path))
    } catch (e: Exception) {
        System.err.println("screenshot failed: $e")
    }
}
