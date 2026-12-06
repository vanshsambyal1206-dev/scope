package app.scope.recon.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scope.recon.data.OpsVault
import app.scope.recon.data.VaultLine
import app.scope.recon.data.VaultProject
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val OpsMono = FontFamily.Monospace

private const val GLYPHS = "ABCDEF0123456789<>/\\#*+=%:"

private val GATE_STEPS = listOf(
    "verifying session key",
    "decrypting dossier",
    "reconstructing timeline",
    "mounting credentials",
    "sealing output"
)

// ------------------------------------------------------------------ screen
/**
 * OPS — offline vault of the RE work. List -> access gate -> light typewriter dossier.
 * All content is baked into assets/vault.json, so it reads without a network.
 */
@Composable
fun OpsScreen() {
    val context = LocalContext.current
    val projects = remember { OpsVault.load(context) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var entered by rememberSaveable { mutableStateOf(false) }

    val selected = projects.firstOrNull { it.id == selectedId }

    BackHandler(enabled = selected != null) {
        selectedId = null
        entered = false
    }

    when {
        selected == null -> OpsList(projects) { project ->
            selectedId = project.id
            entered = false
        }

        !entered -> AccessGate(
            project = selected,
            onDone = { entered = true },
            onCancel = {
                selectedId = null
                entered = false
            }
        )

        else -> Dossier(
            project = selected,
            onBack = {
                selectedId = null
                entered = false
            }
        )
    }
}

// ------------------------------------------------------------------ list
@Composable
private fun OpsList(projects: List<VaultProject>, onOpen: (VaultProject) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Text(
                "[OPS] RECON VAULT",
                color = Txt,
                fontSize = 13.sp,
                fontFamily = OpsMono,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${projects.size} engagements · offline copy · built 2026-12-06",
                color = Dim,
                fontSize = 8.5.sp,
                fontFamily = OpsMono
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "credentials · findings · recovery paths",
                color = Faint,
                fontSize = 8.sp,
                fontFamily = OpsMono
            )
        }
        HairLine(Line)
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(projects) { project ->
                ProjectRow(project) { onOpen(project) }
                HairLine(Faint.copy(alpha = 0.55f))
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        HairLine(Line)
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(
                "tap a project · access gate · light typewriter",
                color = Dim,
                fontSize = 8.sp,
                fontFamily = OpsMono
            )
            Text(
                "vault · assets/vault.json · offline copy",
                color = Faint,
                fontSize = 7.5.sp,
                fontFamily = OpsMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProjectRow(project: VaultProject, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("> ", color = Green, fontSize = 11.sp, fontFamily = OpsMono)
                Text(
                    project.name,
                    color = Txt,
                    fontSize = 12.sp,
                    fontFamily = OpsMono,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                project.host,
                color = Dim,
                fontSize = 8.5.sp,
                fontFamily = OpsMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${project.tag} · ${project.date}",
                color = Faint,
                fontSize = 8.sp,
                fontFamily = OpsMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                project.status,
                color = statusColor(project.status),
                fontSize = 8.5.sp,
                fontFamily = OpsMono,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "${project.lineCount} lines",
                color = Faint,
                fontSize = 7.5.sp,
                fontFamily = OpsMono
            )
        }
    }
}

private fun statusColor(status: String): Color = when (status) {
    "ACTIVE" -> Green
    "PAUSED" -> Amber
    "OWNED" -> Cyan
    "CLOSED" -> Dim
    else -> Dim
}

// ------------------------------------------------------------------ gate
@Composable
private fun AccessGate(project: VaultProject, onDone: () -> Unit, onCancel: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var t by remember { mutableFloatStateOf(0f) }
    var step by remember { mutableIntStateOf(0) }
    var granted by remember { mutableStateOf(false) }

    LaunchedEffect(project.id) {
        val start = withFrameNanos { it }
        var milestone = 0
        while (true) {
            val now = withFrameNanos { it }
            val raw = ((now - start) / 1_000_000_000f / 3.0f).coerceIn(0f, 1f)
            val eased = 1f - (1f - raw) * (1f - raw) * (1f - raw)
            t = eased
            step = (raw * GATE_STEPS.size).toInt().coerceIn(0, GATE_STEPS.size - 1)
            val m = (raw * 3f).toInt()
            if (m > milestone) {
                milestone = m
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            if (raw >= 1f) break
        }
        t = 1f
        granted = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        delay(430)
        onDone()
    }

    BackHandler { onCancel() }

    Box(Modifier.fillMaxSize()) {
        GateCanvas(t)

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 26.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "[ SECURE ACCESS ]",
                color = Cyan,
                fontSize = 8.5.sp,
                fontFamily = OpsMono,
                letterSpacing = 4.sp
            )
            Spacer(Modifier.height(18.dp))
            Text(
                if (granted) "ACCESS GRANTED" else scramble(project.name, t),
                color = if (granted) Green else Txt,
                fontSize = 23.sp,
                fontFamily = OpsMono,
                fontWeight = FontWeight.Black,
                letterSpacing = 3.sp,
                maxLines = 1
            )
            Spacer(Modifier.height(8.dp))
            Text(
                project.host,
                color = Dim,
                fontSize = 9.sp,
                fontFamily = OpsMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(30.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                repeat(36) { i ->
                    val on = t * 36f > i
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .background(
                                when {
                                    on && granted -> Green
                                    on -> Cyan
                                    else -> Faint
                                }
                            )
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "${(t * 100).toInt().toString().padStart(3, '0')}%",
                    color = if (granted) Green else Cyan,
                    fontSize = 9.sp,
                    fontFamily = OpsMono,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    if (granted) "dossier mounted" else GATE_STEPS[step],
                    color = Dim,
                    fontSize = 9.sp,
                    fontFamily = OpsMono,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                project.headline,
                color = Faint,
                fontSize = 8.5.sp,
                fontFamily = OpsMono,
                lineHeight = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(14.dp))
            Text(
                hexLine(t),
                color = Faint.copy(alpha = 0.75f),
                fontSize = 7.5.sp,
                fontFamily = OpsMono,
                maxLines = 1
            )
        }

        Text(
            "tap to skip",
            color = Dim,
            fontSize = 8.5.sp,
            fontFamily = OpsMono,
            letterSpacing = 1.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
                .clickable { onDone() }
        )
    }
}

@Composable
private fun GateCanvas(t: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.40f
        val r = size.minDimension * 0.30f

        // perspective grid — neutral hairline, no colour wash
        val grid = w / 14f
        var x = 0f
        while (x <= w) {
            drawLine(Color.White.copy(alpha = 0.030f), Offset(x, 0f), Offset(x, h), 1f)
            x += grid
        }
        var y = 0f
        while (y <= h) {
            drawLine(Color.White.copy(alpha = 0.030f), Offset(0f, y), Offset(w, y), 1f)
            y += grid
        }

        // rotating squares
        rotate(degrees = t * 170f, pivot = Offset(cx, cy)) {
            drawRect(
                color = Green.copy(alpha = 0.28f),
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 1.6f)
            )
        }
        rotate(degrees = 45f - t * 125f, pivot = Offset(cx, cy)) {
            val rr = r * 0.76f
            drawRect(
                color = Cyan.copy(alpha = 0.22f),
                topLeft = Offset(cx - rr, cy - rr),
                size = Size(rr * 2f, rr * 2f),
                style = Stroke(width = 1f)
            )
        }

        // radial tick ring
        for (i in 0 until 72) {
            val a = i * (PI / 36.0) + t * 1.1
            val long = i % 6 == 0
            val r1 = r * 1.10f
            val r2 = r1 + if (long) 20f else 9f
            drawLine(
                color = Cyan.copy(alpha = if (long) 0.45f else 0.16f),
                start = Offset(cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1),
                end = Offset(cx + cos(a).toFloat() * r2, cy + sin(a).toFloat() * r2),
                strokeWidth = if (long) 2f else 1f
            )
        }

        // crosshair
        drawLine(Cyan.copy(alpha = 0.20f), Offset(cx - r * 1.3f, cy), Offset(cx + r * 1.3f, cy), 1f)
        drawLine(Cyan.copy(alpha = 0.20f), Offset(cx, cy - r * 1.3f), Offset(cx, cy + r * 1.3f), 1f)

        // corner brackets
        val c = 30f
        val bc = Green.copy(alpha = 0.42f)
        drawLine(bc, Offset(0f, 0f), Offset(c, 0f), 2f)
        drawLine(bc, Offset(0f, 0f), Offset(0f, c), 2f)
        drawLine(bc, Offset(w, 0f), Offset(w - c, 0f), 2f)
        drawLine(bc, Offset(w, 0f), Offset(w, c), 2f)
        drawLine(bc, Offset(0f, h), Offset(c, h), 2f)
        drawLine(bc, Offset(0f, h), Offset(0f, h - c), 2f)
        drawLine(bc, Offset(w, h), Offset(w - c, h), 2f)
        drawLine(bc, Offset(w, h), Offset(w, h - c), 2f)

        // scan head: one hard hairline. No gradient wash - black stays black.
        val sy = t * h
        drawLine(Cyan.copy(alpha = 0.34f), Offset(0f, sy), Offset(w, sy), 1.2f)
        drawLine(Cyan.copy(alpha = 0.10f), Offset(0f, sy - 3f), Offset(w, sy - 3f), 1f)
    }
}

private fun scramble(text: String, t: Float): String {
    if (t >= 0.995f) return text
    val settled = (t * text.length * 1.25f).toInt()
    val seed = (t * 9000f).toInt()
    val sb = StringBuilder(text.length)
    for (i in text.indices) {
        val c = text[i]
        if (c == ' ' || c == '/' || c == '-') {
            sb.append(c)
        } else if (i < settled) {
            sb.append(c)
        } else {
            val idx = (((seed + i * 7) * 31) and 0x7FFFFFFF) % GLYPHS.length
            sb.append(GLYPHS[idx])
        }
    }
    return sb.toString()
}

private fun hexLine(t: Float): String {
    val seed = (t * 4096f).toInt()
    val sb = StringBuilder()
    for (i in 0 until 8) {
        val v = (((seed + i * 131) * 7919) + i * 104729) and 0xFFFF
        sb.append(Integer.toHexString(v).uppercase().padStart(4, '0'))
        if (i < 7) sb.append(' ')
    }
    return sb.toString()
}

// ------------------------------------------------------------------ dossier
private sealed class BodyRow {
    abstract val start: Int
    data class Gap(override val start: Int) : BodyRow()
    data class Head(val title: String, override val start: Int) : BodyRow()
    data class TextRow(val line: VaultLine, override val start: Int) : BodyRow()
}

private fun flatten(project: VaultProject): List<BodyRow> {
    val rows = ArrayList<BodyRow>()
    var cursor = 0
    for (section in project.sections) {
        rows.add(BodyRow.Gap(cursor))
        rows.add(BodyRow.Head(section.title, cursor))
        for (line in section.lines) {
            rows.add(BodyRow.TextRow(line, cursor))
            cursor += line.text.length
        }
    }
    return rows
}

private fun totalChars(rows: List<BodyRow>): Int =
    rows.sumOf { row -> if (row is BodyRow.TextRow) row.line.text.length else 0 }

@Composable
private fun Dossier(project: VaultProject, onBack: () -> Unit) {
    val rows = remember(project.id) { flatten(project) }
    val total = remember(project.id) { totalChars(rows) }
    val listState = rememberLazyListState()
    var reveal by remember(project.id) { mutableIntStateOf(0) }
    var done by remember(project.id) { mutableStateOf(total == 0) }
    var activeRow by remember(project.id) { mutableIntStateOf(-1) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(project.id) {
        if (total <= 0) {
            done = true
            return@LaunchedEffect
        }
        // ~18 s per dossier at 60 fps, never slower than 1 char per frame
        val perFrame = max(1, (total / 1080f).toInt() + 1)
        val start = withFrameNanos { it }
        var tick = 0
        while (reveal < total) {
            val now = withFrameNanos { it }
            val secs = (now - start) / 1_000_000_000f
            val target = (secs * 60f * perFrame).toInt().coerceAtMost(total)
            if (target > reveal) {
                reveal = target
                val idx = rows.indexOfLast { it.start < target }
                if (idx != activeRow) activeRow = idx
                val mark = target / 300
                if (mark > tick) {
                    tick = mark
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
        done = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // keep the writing edge in view, anchored about a third of the way down
    LaunchedEffect(activeRow, done) {
        if (done || activeRow < 0 || reveal >= total) return@LaunchedEffect
        val listIndex = activeRow + 1
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == listIndex }
        val bottomLimit = info.viewportEndOffset - info.afterContentPadding - 64
        val offscreen = item == null || item.offset + item.size > bottomLimit
        if (offscreen) {
            listState.animateScrollToItem(
                index = listIndex,
                scrollOffset = -(info.viewportSize.height / 3)
            )
        }
    }

    val skip = {
        reveal = total
        done = true
    }

    Column(Modifier.fillMaxSize()) {
        DossierHeader(project, onBack)
        HairLine(Line)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = skip
                    ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                item {
                    Text(
                        project.headline,
                        color = Dim,
                        fontSize = 9.sp,
                        fontFamily = OpsMono,
                        lineHeight = 14.sp
                    )
                }
                items(rows) { row ->
                    when (row) {
                        is BodyRow.Gap -> Spacer(Modifier.height(10.dp))
                        is BodyRow.Head -> SectionHead(row.title, reveal >= row.start)
                        is BodyRow.TextRow -> {
                            val shown = (reveal - row.start).coerceIn(0, row.line.text.length)
                            VaultTextRow(row.line, shown)
                        }
                    }
                }
                item { Spacer(Modifier.height(44.dp)) }
            }
            ScanSweep(Modifier.fillMaxSize())
        }

        HairLine(Line)
        DossierFooter(project, reveal, total, done, onSkip = skip)
    }
}

@Composable
private fun DossierHeader(project: VaultProject, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "[<]",
            color = Cyan,
            fontSize = 11.sp,
            fontFamily = OpsMono,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clickable { onBack() }
                .padding(end = 12.dp, top = 2.dp, bottom = 2.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                project.name,
                color = Txt,
                fontSize = 12.5.sp,
                fontFamily = OpsMono,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                maxLines = 1
            )
            Text(
                project.host,
                color = Dim,
                fontSize = 8.sp,
                fontFamily = OpsMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            project.status,
            color = statusColor(project.status),
            fontSize = 8.sp,
            fontFamily = OpsMono,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun SectionHead(title: String, visible: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (visible) title else " ",
            color = Cyan,
            fontSize = 9.sp,
            fontFamily = OpsMono,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Line))
    }
}

@Composable
private fun VaultTextRow(line: VaultLine, shown: Int) {
    val tone = toneColor(line.tone)
    if (shown <= 0) {
        Text(
            " ",
            color = tone,
            fontSize = 10.5.sp,
            fontFamily = OpsMono,
            lineHeight = 16.sp,
            modifier = Modifier.padding(start = 14.dp)
        )
        return
    }

    val visible = line.text.take(shown)
    val typing = shown < line.text.length
    val annotated = buildAnnotatedString {
        if (typing) {
            val trail = 3
            if (visible.length > trail) {
                append(visible.dropLast(trail))
                withStyle(
                    SpanStyle(
                        color = Txt,
                        shadow = Shadow(Cyan, Offset.Zero, 8f)
                    )
                ) { append(visible.takeLast(trail)) }
            } else {
                withStyle(
                    SpanStyle(
                        color = Txt,
                        shadow = Shadow(Cyan, Offset.Zero, 8f)
                    )
                ) { append(visible) }
            }
            withStyle(
                SpanStyle(
                    color = tone,
                    shadow = Shadow(tone, Offset.Zero, 13f),
                    fontWeight = FontWeight.Bold
                )
            ) { append("▌") }
        } else {
            append(visible)
        }
    }

    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(
            glyphFor(line.tone),
            color = tone.copy(alpha = 0.5f),
            fontSize = 10.sp,
            fontFamily = OpsMono,
            modifier = Modifier.width(14.dp)
        )
        Text(
            annotated,
            color = tone,
            fontSize = 10.5.sp,
            fontFamily = OpsMono,
            lineHeight = 16.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun toneColor(tone: String): Color = when (tone) {
    "ok" -> Green
    "err" -> Red
    "warn" -> Amber
    "info" -> Cyan
    "key" -> Key
    else -> Dim
}

private fun glyphFor(tone: String): String = when (tone) {
    "ok" -> "+"
    "err" -> "!"
    "warn" -> "~"
    "info" -> ">"
    "key" -> "*"
    else -> "."
}

@Composable
private fun DossierFooter(
    project: VaultProject,
    reveal: Int,
    total: Int,
    done: Boolean,
    onSkip: () -> Unit
) {
    val fraction = if (total <= 0) 1f else (reveal.toFloat() / total).coerceIn(0f, 1f)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !done) { onSkip() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (done) "[ done ]" else "[ writing ]",
            color = if (done) Green else Cyan,
            fontSize = 8.5.sp,
            fontFamily = OpsMono,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(3.dp).background(Faint)) {
            if (fraction > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(if (done) Green else Cyan)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "${(fraction * 100).toInt()}%",
            color = Dim,
            fontSize = 8.5.sp,
            fontFamily = OpsMono
        )
        if (!done) {
            Spacer(Modifier.width(10.dp))
            Text(
                "skip",
                color = Faint,
                fontSize = 8.5.sp,
                fontFamily = OpsMono
            )
        } else {
            Spacer(Modifier.width(10.dp))
            Text(
                "${project.lineCount}L",
                color = Faint,
                fontSize = 8.sp,
                fontFamily = OpsMono
            )
        }
    }
}

@Composable
private fun ScanSweep(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "scan")
    val p by transition.animateFloat(
        initialValue = -0.1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanY"
    )
    Canvas(modifier) {
        val y = p * size.height
        drawLine(Cyan.copy(alpha = 0.16f), Offset(0f, y), Offset(size.width, y), 1f)
    }
}
