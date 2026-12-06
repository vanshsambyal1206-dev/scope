package app.scope.recon.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scope.recon.ScopeViewModel
import app.scope.recon.data.Ap
import app.scope.recon.data.WifiScanner
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Mono = FontFamily.Monospace

@Composable
fun RadarScreen(vm: ScopeViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(WifiScanner.hasPermission(ctx)) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = WifiScanner.hasPermission(ctx)
        if (granted) vm.refreshRadar()
    }

    LaunchedEffect(granted) {
        if (!granted) return@LaunchedEffect
        while (true) {
            WifiScanner.triggerScan(ctx)
            vm.refreshRadar()
            delay(4000)
        }
    }

    val aps = vm.aps
    val openCount = aps.count { it.open }

    Column(modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(8.dp))
        Text("> radar --scan", color = Green, fontSize = 10.5.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text(
            "  bands 2.4g / 5g / 6g · refresh 4s · passive",
            color = Dim,
            fontSize = 9.5.sp,
            fontFamily = Mono
        )
        Spacer(Modifier.height(8.dp))

        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            RadarCanvas(aps, Modifier.fillMaxSize())
        }

        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    aps.isEmpty() -> "[no data]"
                    openCount > 0 -> "[$openCount open]"
                    else -> "[all encrypted]"
                },
                color = when {
                    aps.isEmpty() -> Dim
                    openCount > 0 -> Red
                    else -> Green
                },
                fontSize = 10.sp,
                fontFamily = Mono,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            Text(
                "${aps.size} nets in range",
                color = Dim,
                fontSize = 9.5.sp,
                fontFamily = Mono
            )
        }

        Spacer(Modifier.height(8.dp))

        when {
            !granted -> PermissionPane { launcher.launch(WifiScanner.requestPermissions()) }

            aps.isEmpty() -> Column(Modifier.padding(top = 6.dp)) {
                Text(
                    "  scanning … no results yet",
                    color = Dim,
                    fontSize = 10.sp,
                    fontFamily = Mono
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    "  android throttles wifi scans. keep this screen open\n  and make sure wifi is switched on.",
                    color = Faint,
                    fontSize = 9.5.sp,
                    fontFamily = Mono,
                    lineHeight = 14.sp
                )
            }

            else -> LazyColumn(Modifier.fillMaxWidth()) {
                items(aps, key = { it.bssid }) { ap -> ApRow(ap) }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun PermissionPane(onAsk: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, Amber.copy(alpha = 0.45f))
            .padding(14.dp)
    ) {
        Text(
            "[warn] scan access not granted",
            color = Amber,
            fontSize = 10.sp,
            fontFamily = Mono,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "  android needs nearby-devices + location access\n  before an app can list nearby networks.\n  scope only reads the scan results the system\n  already produces. nothing leaves the device.",
            color = Dim,
            fontSize = 9.5.sp,
            fontFamily = Mono,
            lineHeight = 15.sp
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .border(1.dp, Green)
                .clickable { onAsk() }
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Text(
                "[ grant access ]",
                color = Green,
                fontSize = 10.sp,
                fontFamily = Mono,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun RadarCanvas(aps: List<Ap>, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "sweep")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3800, easing = LinearEasing)),
        label = "angle"
    )

    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension / 2f * 0.94f

        for (i in 1..4) {
            drawCircle(Line, radius = maxR * i / 4f, center = c, style = Stroke(1f))
        }
        drawLine(Faint, Offset(c.x - maxR, c.y), Offset(c.x + maxR, c.y), 1f)
        drawLine(Faint, Offset(c.x, c.y - maxR), Offset(c.x, c.y + maxR), 1f)

        for (i in 0 until 44) {
            val alpha = (1f - i / 44f) * 0.30f
            rotate(sweep - i * 2.2f, pivot = c) {
                drawLine(
                    color = Red.copy(alpha = alpha),
                    start = c,
                    end = Offset(c.x, c.y - maxR),
                    strokeWidth = 2f
                )
            }
        }
        rotate(sweep, pivot = c) {
            drawLine(Red.copy(alpha = 0.85f), c, Offset(c.x, c.y - maxR), 2.2f)
        }

        aps.forEach { ap ->
            val angle = ((ap.bssid.hashCode() and 0x7fffffff) % 360).toFloat()
            val norm = ((ap.level + 95f) / 65f).coerceIn(0f, 1f)
            val r = maxR * (0.92f - 0.72f * norm)
            val rad = Math.toRadians(angle.toDouble())
            val pos = Offset(
                c.x + (cos(rad) * r).toFloat(),
                c.y + (sin(rad) * r).toFloat()
            )
            val delta = angularDistance(sweep, angle)
            val glow = (1f - delta / 130f).coerceIn(0.15f, 1f)
            val base = when {
                ap.open -> Red
                ap.security == "WEP" -> Amber
                else -> Green
            }
            drawCircle(base.copy(alpha = 0.14f * glow), radius = 10f, center = pos)
            drawCircle(base.copy(alpha = 0.30f + 0.70f * glow), radius = 3.4f, center = pos)
        }

        drawCircle(Txt.copy(alpha = 0.8f), 2.2f, c)
    }
}

private fun angularDistance(a: Float, b: Float): Float {
    val d = abs((a % 360f) - (b % 360f))
    return if (d > 180f) 360f - d else d
}

@Composable
private fun ApRow(ap: Ap) {
    val levelColor = when {
        ap.level > -55 -> Green
        ap.level > -75 -> Txt
        else -> Dim
    }
    val securityColor = when {
        ap.open -> Red
        ap.security == "WEP" -> Amber
        ap.security == "WPA3" -> Green
        else -> Dim
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "%4d".format(ap.level),
                color = levelColor,
                fontSize = 10.sp,
                fontFamily = Mono
            )
            Spacer(Modifier.width(10.dp))
            Text(
                ap.ssid,
                color = if (ap.open) Red else Txt,
                fontSize = 10.sp,
                fontFamily = Mono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                ap.security.take(4),
                color = securityColor,
                fontSize = 9.sp,
                fontFamily = Mono,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(34.dp)
            )
            Text(
                "ch${ap.channel}",
                color = Faint,
                fontSize = 9.sp,
                fontFamily = Mono,
                modifier = Modifier.width(40.dp)
            )
            Text(
                ap.band,
                color = Faint,
                fontSize = 9.sp,
                fontFamily = Mono,
                modifier = Modifier.width(26.dp)
            )
        }
        Text(
            "       ${ap.bssid.uppercase()}",
            color = Faint,
            fontSize = 8.sp,
            fontFamily = Mono
        )
    }
}
