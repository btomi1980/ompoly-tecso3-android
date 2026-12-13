package hu.ompolytecso.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Ideiglenes trópusi színek – a PC-s főoldal alapján finomítjuk
object OmpolyColors {
    val Background = Color(0xFF0B1A12)
    val Surface = Color(0xFF13281C)
    val Accent = Color(0xFF3DDC84)
    val Accent2 = Color(0xFFFF4F8B)
    val Text = Color(0xFFE8F5EC)
    val TextDim = Color(0xFF9DB8A6)
}

@Composable
fun OmpolyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = OmpolyColors.Accent,
            secondary = OmpolyColors.Accent2,
            background = OmpolyColors.Background,
            surface = OmpolyColors.Surface,
            onBackground = OmpolyColors.Text,
            onSurface = OmpolyColors.Text
        ),
        content = content
    )
}
