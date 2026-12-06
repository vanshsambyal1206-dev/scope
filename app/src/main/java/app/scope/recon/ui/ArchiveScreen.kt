package app.scope.recon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scope.recon.ScopeViewModel
import app.scope.recon.data.Dossier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Mono = FontFamily.Monospace

@Composable
fun ArchiveScreen(
    vm: ScopeViewModel,
    onOpen: (Dossier) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "> archive --list",
                color = Green,
                fontSize = 10.5.sp,
                fontFamily = Mono,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            if (vm.archive.isNotEmpty()) {
                Text(
                    "[clear]",
                    color = Dim,
                    fontSize = 9.sp,
                    fontFamily = Mono,
                    modifier = Modifier.clickable { vm.clearArchive() }
                )
            }
        }

        Spacer(Modifier.height(3.dp))
        Text(
            "  ${vm.archive.size} saved · newest first",
            color = Dim,
            fontSize = 9.5.sp,
            fontFamily = Mono
        )
        Spacer(Modifier.height(10.dp))

        if (vm.archive.isEmpty()) {
            Text(
                "  [empty] no dossiers stored yet",
                color = Faint,
                fontSize = 10.sp,
                fontFamily = Mono
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "  every scan is saved here automatically.",
                color = Faint,
                fontSize = 9.5.sp,
                fontFamily = Mono
            )
        } else {
            LazyColumn(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(vm.archive, key = { it.host }) { dossier ->
                    ArchiveRow(
                        d = dossier,
                        onOpen = { onOpen(dossier) },
                        onDelete = { vm.delete(dossier.host) }
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun ArchiveRow(d: Dossier, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(2.dp)
                .height(24.dp)
                .background(gradeColor(d.grade).copy(alpha = 0.60f))
        )
        Spacer(Modifier.width(7.dp))
        Text(
            d.grade,
            color = gradeColor(d.grade),
            fontSize = 12.sp,
            fontFamily = Mono,
            fontWeight = FontWeight.Black,
            modifier = Modifier.width(18.dp)
        )
        Text(
            d.host,
            color = Txt,
            fontSize = 10.5.sp,
            fontFamily = Mono,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            d.identity.ip.take(15),
            color = Dim,
            fontSize = 8.5.sp,
            fontFamily = Mono,
            maxLines = 1,
            modifier = Modifier.width(96.dp)
        )
        Text(
            SimpleDateFormat("dd MMM", Locale.US).format(Date(d.scannedAt)),
            color = Faint,
            fontSize = 8.5.sp,
            fontFamily = Mono,
            modifier = Modifier.width(46.dp)
        )
        Text(
            "x",
            color = Faint,
            fontSize = 10.sp,
            fontFamily = Mono,
            modifier = Modifier
                .clickable { onDelete() }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
