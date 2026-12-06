package app.scope.recon.ui

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ------------------------------------------------------------ square glyphs

private val GLYPHS: Map<Char, List<String>> = mapOf(
    'C' to listOf("01110", "10001", "10000", "10000", "10000", "10001", "01110"),
    'O' to listOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
    'M' to listOf("10001", "11011", "10101", "10101", "10001", "10001", "10001"),
    'P' to listOf("11110", "10001", "10001", "11110", "10000", "10000", "10000"),
    'U' to listOf("10001", "10001", "10001", "10001", "10001", "10001", "01110"),
    'T' to listOf("11111", "00100", "00100", "00100", "00100", "00100", "00100"),
    'I' to listOf("11111", "00100", "00100", "00100", "00100", "00100", "11111"),
    'N' to listOf("10001", "11001", "10101", "10011", "10001", "10001", "10001"),
    'G' to listOf("01110", "10001", "10000", "10111", "10001", "10001", "01111")
)

private data class BootCheck(
    val flag: String,
    val label: String,
    val value: String,
    val warn: Boolean = false
)

@Composable
fun BootScreen(saved: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val checks = remember(saved) { buildChecks(ctx, saved) }

    var started by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }

    val reveal by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(1500, easing = LinearEasing),
        label = "reveal"
    )

    LaunchedEffect(Unit) {
        delay(180)
        started = true
        while (progress < 100) {
            delay(if (progress < 60) 16L else 38L)
            progress = (progress + 1 + (0..2).random()).coerceAtMost(100)
        }
        delay(180)
        ready = true
        delay(1000)
        onDone()
    }

    val thresholds = listOf(6, 22, 40, 58, 76, 92)
    val visibleChecks = thresholds.count { progress >= it }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 22.dp, vertical = 26.dp)
    ) {
        Text(
            "scope bootloader",
            color = Dim,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )

        Spacer(Modifier.height(44.dp))

        SquareWord(
            word = "COMPUTING",
            reveal = reveal,
            modifier = Modifier.fillMaxWidth().height(46.dp)
        )

        Spacer(Modifier.height(12.dp))

        Text(
            "initializing terminal · v13.6.09",
            color = Faint,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )

        Spacer(Modifier.height(36.dp))

        LoadingBar(progress)

        Spacer(Modifier.height(24.dp))

        checks.take(visibleChecks).forEach { check ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(
                    "[${check.flag}]",
                    color = if (check.warn) Amber else Green,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    check.label.padEnd(12),
                    color = Dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    check.value,
                    color = if (check.warn) Amber else Txt,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(Modifier.weight(1f))

        if (ready) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "> ",
                    color = Green,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "READY TO WORK",
                    color = Green,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.width(9.dp))
                BlinkBlock(color = Green)
            }
        }
    }
}

@Composable
private fun LoadingBar(progress: Int) {
    val cells = 24
    val filled = (progress * cells + 50) / 100
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "loading ",
            color = Dim,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
        Text("[", color = Faint, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        Text(
            "#".repeat(filled),
            color = if (progress >= 100) Green else Cyan,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
        Text(
            "-".repeat(cells - filled),
            color = Faint,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
        Text("]", color = Faint, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(10.dp))
        Text(
            progress.toString().padStart(3, '0') + "%",
            color = if (progress >= 100) Green else Txt,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SquareWord(word: String, reveal: Float, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shimmer by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "shimmerValue"
    )

    Canvas(modifier) {
        val glyphW = 5
        val glyphH = 7
        val spacing = 1
        val letters = word.uppercase()
        val totalCols = letters.length * glyphW + (letters.length - 1) * spacing
        val cell = size.width / totalCols
        val gap = cell * 0.18f
        val top = (size.height - glyphH * cell) / 2f

        var colIndex = 0
        letters.forEachIndexed { letterIndex, ch ->
            val glyph = GLYPHS[ch] ?: return@forEachIndexed
            for (row in 0 until glyphH) {
                for (col in 0 until glyphW) {
                    if (glyph[row][col] != '1') continue
                    val seed = ((letterIndex * 131 + row * 31 + col * 7) % 100) / 100f
                    val threshold = seed * 0.92f
                    val lit = reveal > threshold
                    val color: Color = when {
                        !lit -> Faint.copy(alpha = 0.22f)
                        ((seed * 13f + shimmer) % 1f) < 0.055f -> Red
                        else -> Txt
                    }
                    drawRect(
                        color = color,
                        topLeft = Offset(
                            (colIndex + col) * cell + gap / 2f,
                            top + row * cell + gap / 2f
                        ),
                        size = Size(cell - gap, cell - gap)
                    )
                }
            }
            colIndex += glyphW + spacing
        }
    }
}

private fun buildChecks(ctx: Context, saved: Int): List<BootCheck> {
    val pm = ctx.packageManager
    val network = try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.activeNetwork != null
    } catch (_: Exception) {
        false
    }
    val wifi = pm.hasSystemFeature(PackageManager.FEATURE_WIFI)
    val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"

    return listOf(
        BootCheck("OK", "device", "${Build.MANUFACTURER} ${Build.MODEL}"),
        BootCheck("OK", "android", "${Build.VERSION.RELEASE} · api ${Build.VERSION.SDK_INT}"),
        BootCheck(
            "OK",
            "cpu",
            "${Runtime.getRuntime().availableProcessors()} cores · $abi"
        ),
        BootCheck(
            if (network) "OK" else "WARN",
            "network",
            if (network) "online" else "offline",
            warn = !network
        ),
        BootCheck(
            if (wifi) "OK" else "WARN",
            "wifi radio",
            if (wifi) "present" else "absent",
            warn = !wifi
        ),
        BootCheck("OK", "archive", if (saved == 0) "empty" else "$saved dossiers")
    )
}
