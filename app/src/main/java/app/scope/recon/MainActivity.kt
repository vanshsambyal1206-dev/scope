package app.scope.recon

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.scope.recon.ui.ArchiveScreen
import app.scope.recon.ui.Bg
import app.scope.recon.ui.BootScreen
import app.scope.recon.ui.Dim
import app.scope.recon.ui.Faint
import app.scope.recon.ui.Green
import app.scope.recon.ui.HairLine
import app.scope.recon.ui.Line
import app.scope.recon.ui.OpsScreen
import app.scope.recon.ui.RadarScreen
import app.scope.recon.ui.ScanScreen
import app.scope.recon.ui.ScopeTheme
import app.scope.recon.ui.Txt
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Mono = FontFamily.Monospace

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            ScopeTheme {
                val vm: ScopeViewModel = viewModel()
                var booted by rememberSaveable { mutableStateOf(false) }

                Box(Modifier.fillMaxSize().background(Bg)) {
                    if (!booted) {
                        BootScreen(
                            saved = vm.archive.size,
                            onDone = { booted = true }
                        )
                    } else {
                        Shell(vm)
                    }
                }
            }
        }
    }
}

@Composable
private fun Shell(vm: ScopeViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .windowInsetsPadding(WindowInsets.systemBars)
            .imePadding()
    ) {
        TopBar()
        HairLine(color = Line)
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> ScanScreen(vm, onOpenOps = { tab = 3 })
                1 -> RadarScreen(vm)
                2 -> ArchiveScreen(vm, onOpen = { dossier ->
                    vm.show(dossier)
                    tab = 0
                })
                else -> OpsScreen()
            }
        }
        HairLine(color = Line)
        CommandBar(tab) { tab = it }
    }
}

@Composable
private fun TopBar() {
    val clock by produceState(initialValue = now()) {
        while (true) {
            value = now()
            delay(1000)
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "SCOPE",
            color = Txt,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 3.sp,
            fontFamily = Mono
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "v13.6.09",
            color = Dim,
            fontSize = 9.sp,
            fontFamily = Mono
        )
        Spacer(Modifier.weight(1f))
        Text(
            "FIELD RECON",
            color = Faint,
            fontSize = 8.sp,
            fontFamily = Mono,
            letterSpacing = 2.sp
        )
        Spacer(Modifier.weight(1f))
        Text(
            clock,
            color = Dim,
            fontSize = 9.sp,
            fontFamily = Mono,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
private fun CommandBar(index: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("scan", "radar", "archive", "ops").forEachIndexed { i, label ->
            val active = i == index
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                if (active) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(Green)
                    )
                }
                Text(
                    if (active) "[$label]" else " $label ",
                    color = if (active) Green else Dim,
                    fontSize = 10.sp,
                    fontFamily = Mono,
                    letterSpacing = 1.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

private fun now(): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
