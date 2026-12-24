package hermes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** The palette is shared with the phone app (shared/Look.kt). */
val C = com.guilherme.hermes.shared.Pal

object F {
    private fun font(res: String, w: FontWeight) = try { Font("fonts/$res", w) } catch (_: Exception) { null }
    val Inter: FontFamily by lazy {
        val fs = listOfNotNull(
            font("inter_regular.ttf", FontWeight.Normal),
            font("inter_medium.ttf", FontWeight.Medium),
            font("inter_semibold.ttf", FontWeight.SemiBold),
        )
        if (fs.isEmpty()) FontFamily.SansSerif else FontFamily(fs)
    }
}

val Inter: FontFamily get() = F.Inter

@Composable
fun SwallowTheme(content: @Composable () -> Unit) {
    val base = Typography()
    fun TextStyle.inter() = copy(fontFamily = Inter)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Accent, onPrimary = C.OnAccent, background = C.Bg, surface = C.Surface,
            onSurface = C.Text, onBackground = C.Text, surfaceVariant = C.Raised, outline = C.Border,
            surfaceContainerHigh = C.Raised, surfaceContainer = C.Surface,
        ),
        typography = base.copy(
            bodyLarge = base.bodyLarge.inter(), bodyMedium = base.bodyMedium.inter(), bodySmall = base.bodySmall.inter(),
            labelLarge = base.labelLarge.inter(), labelMedium = base.labelMedium.inter(), labelSmall = base.labelSmall.inter(),
            titleLarge = base.titleLarge.inter(), titleMedium = base.titleMedium.inter(), titleSmall = base.titleSmall.inter(),
            headlineSmall = base.headlineSmall.inter(),
        ),
        content = content,
    )
}
