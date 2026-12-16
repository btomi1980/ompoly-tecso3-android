package hu.ompolytecso.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import hu.ompolytecso.android.R

/** A PC-s fooldal (styles.css :root) szinei. */
object OmpolyColors {
    val Background = Color(0xFF06100C)
    val Panel = Color(0xE60E1F17)          // rgba(14,31,23,.9)
    val PanelSolid = Color(0xFF0F2018)
    val Panel2 = Color(0xFF173025)
    val Line = Color(0x1AC5E5A5)           // rgba(197,229,165,.1)
    val LineStrong = Color(0x30C5E5A5)
    val Text = Color(0xFFF3F7E9)
    val Muted = Color(0xFF91A38E)
    val Accent = Color(0xFFB8ED55)
    val AccentStrong = Color(0xFF8FCF2E)
    val AccentSoft = Color(0x21B8ED55)
    val Coral = Color(0xFFFF8C68)
    val Water = Color(0xFF59C8AE)
    val Danger = Color(0xFFFF796F)
    val Warning = Color(0xFFF4BF62)
    val Neon = Color(0xFF69FF45)
    // Letoltes szakaszai: letoltes sarga, atalakitas/osszefuzes narancs, kesz zold
    val DlYellow = Color(0xFFFFE14D)
    val DlOrange = Color(0xFFFF9B2F)
    val DlDone = Color(0xFF4CE06A)
    val BrandBg = Color(0xFF07110C)
}

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold)
)

private fun TextStyle.inter() = copy(fontFamily = Inter)

private val base = Typography()
private val InterTypography = Typography(
    displayLarge = base.displayLarge.inter(), displayMedium = base.displayMedium.inter(),
    displaySmall = base.displaySmall.inter(), headlineLarge = base.headlineLarge.inter(),
    headlineMedium = base.headlineMedium.inter(), headlineSmall = base.headlineSmall.inter(),
    titleLarge = base.titleLarge.inter(), titleMedium = base.titleMedium.inter(),
    titleSmall = base.titleSmall.inter(), bodyLarge = base.bodyLarge.inter(),
    bodyMedium = base.bodyMedium.inter(), bodySmall = base.bodySmall.inter(),
    labelLarge = base.labelLarge.inter(), labelMedium = base.labelMedium.inter(),
    labelSmall = base.labelSmall.inter()
)

@Composable
fun OmpolyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = OmpolyColors.Accent,
            secondary = OmpolyColors.Coral,
            background = OmpolyColors.Background,
            surface = OmpolyColors.PanelSolid,
            onBackground = OmpolyColors.Text,
            onSurface = OmpolyColors.Text
        ),
        typography = InterTypography,
        content = content
    )
}
