package app.scope.recon.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scope.recon.ScopeViewModel
import app.scope.recon.data.Dossier
import app.scope.recon.data.ReconResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Mono = FontFamily.Monospace

@Composable
fun ScanScreen(
    vm: ScopeViewModel,
    modifier: Modifier = Modifier,
    onOpenOps: () -> Unit = {}
) {
    val steps by vm.steps.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(vm.lastQuery) {
        if (vm.lastQuery.isNotBlank() && !vm.scanning) input = vm.lastQuery
    }

    Column(modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Box(Modifier.weight(1f)) {
            when {
                vm.dossier != null -> Report(
                    d = vm.dossier!!,
                    r = vm.recon,
                    deepening = vm.deepening,
                    steps = steps
                )
                vm.scanning -> ScanLog(steps)
                vm.error != null -> ErrorPane(vm.error.orEmpty())
                else -> Intro(
                    vm = vm,
                    onRun = { target ->
                        input = target
                        keyboard?.hide()
                        vm.runScan(target)
                    },
                    onOpenOps = onOpenOps
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        ModeBar(
            deep = vm.deep,
            busy = vm.scanning,
            onStd = { vm.setDeepMode(false) },
            onDeep = { vm.setDeepMode(true) }
        )
        Spacer(Modifier.height(6.dp))
        InputBar(
            value = input,
            onChange = { input = it },
            busy = vm.scanning,
            onRun = {
                keyboard?.hide()
                vm.runScan(input)
            }
        )
        Spacer(Modifier.height(6.dp))
    }
}

// ----------------------------------------------------------------- mode

@Composable
private fun ModeBar(deep: Boolean, busy: Boolean, onStd: () -> Unit, onDeep: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(26.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ModeChip("std", selected = !deep, enabled = !busy, accent = Dim, onClick = onStd)
        Spacer(Modifier.width(5.dp))
        ModeChip("deep", selected = deep, enabled = !busy, accent = Cyan, onClick = onDeep)
        Spacer(Modifier.weight(1f))
        Text(
            if (deep) "expansion · ~380 paths · 60-90s" else "quick pass · base dossier",
            color = if (deep) Cyan.copy(alpha = 0.78f) else Faint,
            fontSize = 8.5.sp,
            fontFamily = Mono,
            letterSpacing = 0.3.sp
        )
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val tone = when {
        !enabled -> Faint
        selected -> accent
        else -> Dim
    }
    Box(
        Modifier
            .fillMaxHeight()
            .border(1.dp, if (selected) accent.copy(alpha = 0.75f) else Line)
            .background(if (selected) accent.copy(alpha = 0.09f) else Color.Transparent)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (selected) "[$label]" else " $label ",
            color = tone,
            fontSize = 9.sp,
            fontFamily = Mono,
            letterSpacing = 1.1.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

// ----------------------------------------------------------------- input

@Composable
private fun InputBar(
    value: String,
    onChange: (String) -> Unit,
    busy: Boolean,
    onRun: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().height(44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(">", color = Green, fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(7.dp))
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Panel)
                .border(1.dp, Line)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    "enter domain or url",
                    color = Faint,
                    fontSize = 11.sp,
                    fontFamily = Mono
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = Txt,
                    fontSize = 12.sp,
                    fontFamily = Mono
                ),
                cursorBrush = SolidColor(Green),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(onGo = { if (!busy) onRun() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .fillMaxHeight()
                .width(58.dp)
                .border(1.dp, if (busy) Faint else Green)
                .clickable(enabled = !busy) { onRun() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (busy) "..." else "RUN",
                color = if (busy) Faint else Green,
                fontSize = 10.sp,
                fontFamily = Mono,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ----------------------------------------------------------------- log

@Composable
private fun ScanLog(steps: List<String>) {
    val state = rememberLazyListState()
    LaunchedEffect(steps.size) {
        if (steps.isNotEmpty()) state.animateScrollToItem(steps.lastIndex)
    }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        item {
            Text(
                "  live trace — one pass over the target",
                color = Faint,
                fontSize = 9.sp,
                fontFamily = Mono,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        items(steps) { line -> StepRow(line) }
        item {
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BlinkBlock(color = Green, width = 7.dp, height = 11.dp)
                Spacer(Modifier.width(6.dp))
                Text("working", color = Green, fontSize = 10.sp, fontFamily = Mono)
            }
        }
    }
}

@Composable
private fun StepRow(line: String) {
    val tag = line.take(6).trim()
    val message = line.drop(6).trimStart()
    val tagColor = when (tag) {
        "DONE" -> Green
        "DNS", "TLS", "INTEL", "SUBS", "PROBE", "JS", "CVE" -> Cyan
        "PORTS", "HARDEN", "PATHS", "DEEP" -> Amber
        "SECRET" -> Red
        "HTTP" -> Txt
        else -> Dim
    }
    val messageColor = when {
        message.contains("failed", ignoreCase = true) -> Red
        tag == "DONE" -> Green
        else -> Txt
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 1.5.dp)) {
        Text("[", color = Faint, fontSize = 9.5.sp, fontFamily = Mono)
        Text(tag.padEnd(6), color = tagColor, fontSize = 9.5.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
        Text("]", color = Faint, fontSize = 9.5.sp, fontFamily = Mono)
        Spacer(Modifier.width(6.dp))
        Text(message, color = messageColor, fontSize = 9.5.sp, fontFamily = Mono, lineHeight = 14.sp)
    }
}

// ----------------------------------------------------------------- intro

@Composable
private fun Intro(vm: ScopeViewModel, onRun: (String) -> Unit, onOpenOps: () -> Unit) {
    val recent = remember(vm.archive) {
        vm.archive.sortedByDescending { it.scannedAt }.take(4)
    }
    val cores = Runtime.getRuntime().availableProcessors()
    val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
    val node = vm.localNode
    val context = LocalContext.current
    val vaultCount = remember {
        runCatching { app.scope.recon.data.OpsVault.load(context).size }.getOrElse { 0 }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { scroll.scrollTo(0) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
    ) {
        Spacer(Modifier.height(10.dp))

        // ------------------------------------------------------- live node
        Column(
            Modifier
                .fillMaxWidth()
                .border(1.dp, Line)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (node == null) "[ PROBING ]" else "[ LIVE NODE ]",
                    color = if (node == null) Amber else Green,
                    fontSize = 9.5.sp,
                    fontFamily = Mono,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.width(8.dp))
                BlinkBlock(color = if (node == null) Amber else Green, width = 6.dp, height = 10.dp)
                Spacer(Modifier.weight(1f))
                Text(
                    if (vm.surveying) "refreshing" else node?.at?.let { clock(it) } ?: "--:--:--",
                    color = Dim,
                    fontSize = 8.5.sp,
                    fontFamily = Mono
                )
            }
            Spacer(Modifier.height(9.dp))
            if (node == null) {
                Text(
                    "  sampling uplink, gateway, dns and egress",
                    color = Dim,
                    fontSize = 9.5.sp,
                    fontFamily = Mono
                )
            } else {
                val uplink = buildString {
                    append(node.transport)
                    if (node.ssid.isNotBlank()) append(" · ").append(node.ssid)
                }
                MetaLine("uplink", uplink, if (node.connected) Txt else Red)
                MetaLine("local", node.localIp.ifBlank { "none" }, if (node.localIp.isBlank()) Red else Txt)
                MetaLine("gateway", node.gateway.ifBlank { "none" }, if (node.gateway.isBlank()) Amber else Txt)
                MetaLine("dns", node.dns.joinToString(" ").ifBlank { "none" }, Dim)
                MetaLine(
                    "egress",
                    listOf(node.publicIp, node.asn, node.org)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                        .ifBlank { "unavailable" },
                    Txt
                )
                MetaLine("country", node.country.ifBlank { "unknown" }, Dim)
                val gp = node.gatewayPorts
                MetaLine(
                    "gw ports",
                    if (gp.isEmpty()) "none answering" else gp.joinToString(" ") { ":$it" },
                    when {
                        21 in gp || 23 in gp -> Red
                        80 in gp || 443 in gp || 7547 in gp -> Amber
                        else -> Green
                    }
                )
                MetaLine("verdict", node.verdict, nodeVerdictColor(node))
            }
        }

        // --------------------------------------------------------- actions
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth()) {
            ActionBtn(
                label = if (vm.surveying) "probing" else "probe again",
                accent = Green,
                enabled = !vm.surveying
            ) { vm.surveyLocal() }
            Spacer(Modifier.width(5.dp))
            ActionBtn(
                label = "inspect gw",
                accent = Cyan,
                enabled = node != null && node.gateway.isNotBlank() && !vm.scanning
            ) { if (node != null && node.gateway.isNotBlank()) onRun(node.gateway) }
            Spacer(Modifier.width(5.dp))
            ActionBtn(label = "ops $vaultCount", accent = Amber) { onOpenOps() }
        }

        // --------------------------------------------------------- targets
        SectionLabel("run now")
        listOf("wikipedia.org", "github.com", "openai.com").forEach { sample ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onRun(sample) }
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("run", color = Green, fontSize = 9.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(sample, color = Cyan, fontSize = 10.5.sp, fontFamily = Mono)
                Spacer(Modifier.weight(1f))
                Text("->", color = Faint, fontSize = 10.sp, fontFamily = Mono)
            }
        }

        if (recent.isNotEmpty()) {
            SectionLabel("recent")
            recent.forEach { d ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.show(d) }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        d.grade,
                        color = gradeColor(d.grade),
                        fontSize = 11.sp,
                        fontFamily = Mono,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.width(16.dp)
                    )
                    Text(
                        d.host,
                        color = Txt,
                        fontSize = 10.sp,
                        fontFamily = Mono,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        shortDate(d.scannedAt),
                        color = Dim,
                        fontSize = 8.5.sp,
                        fontFamily = Mono
                    )
                }
            }
        }

        SectionLabel("probed")
        listOf(
            "21 ftp" to "22 ssh",
            "25 smtp" to "80 http",
            "443 https" to "3306 mysql",
            "3389 rdp" to "5432 postgres",
            "8080 http-alt" to "8443 https-alt"
        ).forEach { (left, right) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 1.5.dp)) {
                Text("  ${left.padEnd(20)}", color = Dim, fontSize = 9.sp, fontFamily = Mono, modifier = Modifier.weight(1f))
                Text(right, color = Dim, fontSize = 9.sp, fontFamily = Mono, modifier = Modifier.weight(1f))
            }
        }

        SectionLabel("limits")
        LimitLine("root", "not available · no syn · no inject · no monitor")
        LimitLine("reach", "tcp connect only · 450 ms budget")
        LimitLine("scope", "passive sources · your own targets")
        LimitLine("device", "$cores cores · $abi · android ${Build.VERSION.RELEASE}")

        Spacer(Modifier.height(12.dp))
        Text(
            "  only inspect systems you own or have permission to test.",
            color = Faint,
            fontSize = 9.sp,
            fontFamily = Mono,
            lineHeight = 14.sp
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ActionBtn(
    label: String,
    accent: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tone = if (enabled) accent else Faint
    Box(
        Modifier
            .weight(1f)
            .height(30.dp)
            .border(1.dp, if (enabled) tone.copy(alpha = 0.8f) else Line)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = tone,
            fontSize = 9.sp,
            fontFamily = Mono,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
    }
}

private fun nodeVerdictColor(n: app.scope.recon.data.LocalNode): Color = when {
    !n.connected || n.gateway.isBlank() -> Amber
    23 in n.gatewayPorts || 21 in n.gatewayPorts -> Red
    80 in n.gatewayPorts || 443 in n.gatewayPorts || 7547 in n.gatewayPorts -> Amber
    else -> Green
}

@Composable
private fun LimitLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.5.dp)) {
        Text(
            label.padEnd(9),
            color = Red.copy(alpha = 0.65f),
            fontSize = 9.sp,
            fontFamily = Mono
        )
        Text(value, color = Dim, fontSize = 9.sp, fontFamily = Mono, lineHeight = 13.sp)
    }
}

private fun clock(ms: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms))


@Composable
private fun MetaLine(label: String, value: String, color: Color = Txt) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.5.dp)) {
        Text(
            label.padEnd(9),
            color = Dim,
            fontSize = 9.5.sp,
            fontFamily = Mono
        )
        Text(
            value,
            color = color,
            fontSize = 9.5.sp,
            fontFamily = Mono,
            lineHeight = 14.sp
        )
    }
}

@Composable
private fun SectionLabel(name: String) {
    Spacer(Modifier.height(14.dp))
    Text(
        "-- ${name.uppercase()} " + "-".repeat((26 - name.length).coerceAtLeast(3)),
        color = Faint,
        fontSize = 9.sp,
        fontFamily = Mono
    )
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun CapLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.5.dp)) {
        Text(
            label.padEnd(10),
            color = Cyan.copy(alpha = 0.72f),
            fontSize = 9.5.sp,
            fontFamily = Mono
        )
        Text(
            value,
            color = Dim,
            fontSize = 9.5.sp,
            fontFamily = Mono,
            lineHeight = 14.sp
        )
    }
}

private fun shortDate(ms: Long): String =
    SimpleDateFormat("dd MMM", Locale.US).format(Date(ms))

@Composable
private fun ErrorPane(message: String) {
    Column(Modifier.fillMaxSize().padding(top = 18.dp)) {
        Text("[error] $message", color = Red, fontSize = 10.5.sp, fontFamily = Mono, lineHeight = 16.sp)
        Spacer(Modifier.height(8.dp))
        Text("  adjust the target and run again.", color = Faint, fontSize = 9.5.sp, fontFamily = Mono)
    }
}

// ----------------------------------------------------------------- report

private data class TermLine(val text: String, val color: Color = Txt, val bold: Boolean = false)

@Composable
private fun Report(d: Dossier, r: ReconResult?, deepening: Boolean, steps: List<String>) {
    val lines = remember(d, r) {
        buildReport(d) + (if (r != null) buildReconReport(r) else emptyList())
    }
    val tail = remember(deepening, steps.size) {
        if (!deepening) emptyList()
        else {
            val start = steps.indexOfLast { it.startsWith("DEEP") || it.startsWith("SUBS") }
                .let { if (it < 0) maxOf(0, steps.size - 8) else it }
            steps.drop(start).takeLast(9).map { line ->
                TermLine(
                    "  " + line.take(60),
                    if (line.contains("failed", true)) Red else Dim
                )
            }
        }
    }

    val state = rememberLazyListState()
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(1.5.dp)
    ) {
        items(lines) { line ->
            Text(
                line.text,
                color = line.color,
                fontSize = 10.sp,
                fontFamily = Mono,
                lineHeight = 15.sp,
                fontWeight = if (line.bold) FontWeight.Bold else FontWeight.Normal
            )
        }
        if (deepening) {
            item {
                Spacer(Modifier.height(4.dp))
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BlinkBlock(color = Cyan, width = 7.dp, height = 11.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("deep pass running", color = Cyan, fontSize = 9.5.sp, fontFamily = Mono)
                }
            }
            items(tail) { line ->
                Text(
                    line.text,
                    color = line.color,
                    fontSize = 9.5.sp,
                    fontFamily = Mono,
                    lineHeight = 14.sp
                )
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

private fun buildReport(d: Dossier): List<TermLine> {
    val out = mutableListOf<TermLine>()

    fun section(name: String) {
        out.add(TermLine(""))
        val tail = "-".repeat((24 - name.length).coerceAtLeast(3))
        out.add(TermLine("-- ${name.uppercase()} $tail", Faint))
    }

    fun kv(key: String, value: String, color: Color = Txt) {
        if (value.isBlank()) return
        out.add(TermLine("  ${key.padEnd(10)} $value", color))
    }

    out.add(TermLine("> ${d.host}", Txt, bold = true))
    out.add(
        TermLine(
            "  ${formatDate(d.scannedAt)} · grade ${d.grade} · ${d.score}/100",
            gradeColor(d.grade)
        )
    )

    // One-line verdict: what is actually wrong with this host, in priority order.
    val issues = mutableListOf<String>()
    if (!d.tls.valid) {
        issues += "no valid tls"
    } else if (d.tls.daysLeft < 30) {
        issues += "cert ${d.tls.daysLeft}d"
    }
    val missingHeaders = d.headers.count { !it.present }
    if (missingHeaders > 0) issues += "${missingHeaders} headers missing"
    val riskyPorts = d.ports.filter { it.open && it.port in listOf(21, 3306, 3389, 5432) }
    if (riskyPorts.isNotEmpty()) issues += riskyPorts.joinToString(" ") { ":${it.port}" }
    if (d.http.status >= 400) issues += "http ${d.http.status}"
    if (d.http.status == 0 && d.http.error.isNotBlank()) issues += "http unreachable"
    out.add(
        if (issues.isEmpty()) {
            TermLine("  ! clean surface · nothing obvious", Green)
        } else {
            TermLine("  ! " + issues.take(3).joinToString(" · "), Amber)
        }
    )

    section("identity")
    kv("ip", d.identity.ip.ifBlank { "unresolved" }, if (d.identity.ip.isBlank()) Red else Txt)
    kv("ipv6", d.identity.ipv6)
    kv("ptr", d.identity.ptr)
    kv("asn", d.identity.asn)
    kv("org", d.identity.org)
    kv(
        "geo",
        listOfNotNull(
            d.identity.city.takeIf { it.isNotBlank() },
            d.identity.country.takeIf { it.isNotBlank() }
        ).joinToString(", ")
    )

    section("transport")
    if (!d.tls.valid) {
        out.add(TermLine("  no valid tls", Red))
        kv("error", d.tls.error, Red)
    } else {
        kv("protocol", d.tls.protocol)
        kv("cipher", d.tls.cipher)
        kv("issuer", d.tls.issuer)
        val expiryColor = when {
            d.tls.daysLeft < 15 -> Red
            d.tls.daysLeft < 45 -> Amber
            else -> Green
        }
        kv("expires", "${d.tls.daysLeft} days", expiryColor)
        kv(
            "hostname",
            if (d.tls.hostnameOk) "verified" else "mismatch",
            if (d.tls.hostnameOk) Green else Red
        )
        kv("sans", d.tls.sanCount.toString())
    }

    section("surface")
    kv(
        "http",
        if (d.http.status == 0) d.http.error.ifBlank { "unreachable" } else d.http.status.toString(),
        httpColor(d.http.status)
    )
    kv("server", d.http.server)
    kv("final", d.http.finalUrl, Dim)
    kv("payload", "${d.http.bytes / 1024} kb")
    kv("redirects", d.http.redirects.toString())
    if (d.http.tech.isNotEmpty()) {
        kv("tech", d.http.tech.joinToString(" ") { it.lowercase() }, Cyan)
    }

    section("hardening")
    out.add(TermLine("  ${d.hardening}/100 · ${d.hardeningGrade}", gradeColor(d.hardeningGrade)))
    d.headers.forEach { check ->
        val mark = if (check.present) "[ok]" else "[--]"
        val extra = if (check.value.isNotBlank()) "  ${check.value.take(26)}" else ""
        out.add(
            TermLine(
                "  $mark ${check.name.lowercase()}$extra",
                if (check.present) Green else Red
            )
        )
    }

    section("services")
    val open = d.ports.filter { it.open }
    if (open.isEmpty()) {
        out.add(TermLine("  none exposed", Green))
    } else {
        open.forEach { port ->
            val risky = port.port in listOf(21, 3306, 3389, 5432)
            val note = if (risky) "exposed · risky" else "open"
            out.add(
                TermLine(
                    "  ${port.port}  ${port.label.lowercase()}  $note",
                    if (risky) Red else Txt
                )
            )
        }
    }

    if (d.warnings.isNotEmpty()) {
        section("warnings")
        d.warnings.forEach { warning ->
            out.add(TermLine("  ! $warning", Amber))
        }
    }

    section("dns")
    if (d.dns.isEmpty()) {
        out.add(TermLine("  no records", Dim))
    } else {
        d.dns.groupBy { it.type }.forEach { (type, list) ->
            list.take(3).forEachIndexed { index, record ->
                val label = if (index == 0) type.padEnd(5) else "     "
                out.add(TermLine("  $label ${record.value.take(58)}", Dim))
            }
            if (list.size > 3) {
                out.add(TermLine("        +${list.size - 3} more", Faint))
            }
        }
    }

    return out
}

// ------------------------------------------------------------ deep report

private fun buildReconReport(r: ReconResult): List<TermLine> {
    val out = mutableListOf<TermLine>()

    fun section(name: String) {
        out.add(TermLine(""))
        val tail = "-".repeat((24 - name.length).coerceAtLeast(3))
        out.add(TermLine("-- ${name.uppercase()} $tail", Faint))
    }

    section("expansion")
    out.add(
        TermLine(
            "  ${r.liveSubs} live subs · ${r.interestingPaths} paths · " +
                "${r.secrets.size} secrets · ${r.cves.size} cves",
            Cyan
        )
    )
    out.add(
        TermLine(
            "  ${r.requests} requests · ${r.elapsed / 1000}s · ${formatDate(r.at)}",
            Faint
        )
    )

    // ---------------------------------------------------------- subdomains
    if (r.subs.isNotEmpty()) {
        section("subdomains")
        r.subs.take(16).forEach { s ->
            val color = when {
                s.status == 0 -> Faint
                s.status in 200..399 -> Green
                s.status in 401..403 -> Amber
                else -> Dim
            }
            val st = if (s.status == 0) "---" else s.status.toString()
            val note = when {
                s.title.isNotBlank() -> s.title.take(22)
                s.server.isNotBlank() -> s.server.take(22)
                else -> s.source.take(22)
            }
            out.add(TermLine("  $st  ${s.name.take(38)}", color))
            if (note.isNotBlank()) out.add(TermLine("       $note", Faint))
        }
        if (r.subs.size > 16) out.add(TermLine("       +${r.subs.size - 16} more", Faint))
    }

    // -------------------------------------------------------------- paths
    if (r.paths.isNotEmpty()) {
        section("paths")
        r.paths.sortedWith(compareBy({ it.status }, { it.path })).take(20).forEach { p ->
            val color = when {
                p.status in 200..299 -> Green
                p.status in 300..399 -> Amber
                p.status == 401 || p.status == 403 -> Amber
                else -> Dim
            }
            val note = when {
                p.note.isNotBlank() -> " · ${p.note}"
                p.size > 0 -> " · ${p.size / 1024}kb"
                else -> ""
            }
            out.add(TermLine("  ${p.status}  ${p.path.take(40)}$note", color))
        }
        if (r.paths.size > 20) out.add(TermLine("       +${r.paths.size - 20} more", Faint))
    }

    // ---------------------------------------------------------- endpoints
    if (r.endpoints.isNotEmpty()) {
        section("endpoints")
        r.endpoints.take(14).forEach { e ->
            out.add(TermLine("  ${e.take(58)}", Dim))
        }
        if (r.endpoints.size > 14) out.add(TermLine("       +${r.endpoints.size - 14} more", Faint))
    }

    // ------------------------------------------------------------ secrets
    if (r.secrets.isNotEmpty()) {
        section("secrets")
        r.secrets.take(14).forEach { s ->
            val color = when (s.severity) {
                "critical" -> Red
                "high" -> Red.copy(alpha = 0.82f)
                "medium" -> Amber
                else -> Dim
            }
            val sev = s.severity.take(4).uppercase().padEnd(4)
            out.add(TermLine("  [$sev] ${s.kind.take(24)}  ${s.masked}", color))
            if (s.where.isNotBlank()) out.add(TermLine("         ${s.where.take(52)}", Faint))
        }
        if (r.secrets.size > 14) out.add(TermLine("       +${r.secrets.size - 14} more", Faint))
    }

    // --------------------------------------------------------------- cve
    if (r.cves.isNotEmpty()) {
        section("cves · stack keyword")
        r.cves.take(12).forEach { c ->
            val color = when {
                c.score >= 9.0 -> Red
                c.score >= 7.5 -> Amber
                else -> Txt
            }
            val poc = if (c.hasPoc) " poc" else ""
            out.add(TermLine("  ${c.id}  ${"%.1f".format(c.score)}$poc", color))
            if (c.summary.isNotBlank()) out.add(TermLine("       ${c.summary.take(46)}", Faint))
        }
        if (r.cves.size > 12) out.add(TermLine("       +${r.cves.size - 12} more", Faint))
        out.add(TermLine("       recent 4mo · match by stack, not version", Faint))
    }

    return out
}

private fun formatDate(ms: Long): String =
    SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US).format(Date(ms))
