package app.scope.recon.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------- palette
val Bg = Color(0xFF000000)
val Txt = Color(0xFFE8E8E8)
val Dim = Color(0xFF7C7C7C)
val Faint = Color(0xFF3D3D3D)
val Red = Color(0xFFFF4B4B)
val Green = Color(0xFF54E88A)
val Amber = Color(0xFFFFC24B)
val Cyan = Color(0xFF66D1FF)
val Key = Color(0xFFFFFFFF)
val Panel = Color(0xFF070707)
val Line = Color(0xFF1D1D1D)

fun gradeColor(grade: String): Color = when (grade) {
    "A" -> Green
    "B" -> Color(0xFFAFE05B)
    "C" -> Amber
    "D" -> Color(0xFFFF9647)
    else -> Red
}

fun httpColor(status: Int): Color = when {
    status == 0 -> Red
    status < 400 -> Green
    status < 500 -> Amber
    else -> Red
}

private val Scheme = darkColorScheme(
    primary = Green,
    onPrimary = Bg,
    secondary = Dim,
    background = Bg,
    onBackground = Txt,
    surface = Panel,
    onSurface = Txt,
    surfaceVariant = Panel,
    onSurfaceVariant = Dim,
    outline = Line
)

@Composable
fun ScopeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
