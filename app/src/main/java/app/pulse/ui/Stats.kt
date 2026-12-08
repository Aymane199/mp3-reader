package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.MainVM

@Composable
fun StatsScreen(vm: MainVM) {
    val s by vm.stats.collectAsState()
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val secondary = MaterialTheme.colorScheme.secondary

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text("Statistiques", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp))
        if (s.totalMs == 0L) {
            EmptyState(Icons.Rounded.BarChart, "Pas encore de données", "Écoute quelques titres : tes habitudes d'écoute s'afficheront ici.")
            return@Column
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Aujourd'hui", fmtLong(s.todayMs), Modifier.weight(1f))
            StatTile("7 jours", fmtLong(s.weekMs), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("30 jours", fmtLong(s.monthMs), Modifier.weight(1f))
            StatTile("Série", if (s.streak > 0) "${s.streak} j 🔥" else "—", Modifier.weight(1f))
        }

        Card("7 derniers jours") {
            val max = (s.last7.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
            Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                s.last7.forEachIndexed { i, (label, v) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Canvas(Modifier.fillMaxWidth(0.55f).height(90.dp)) {
                            val h = size.height * (v.toFloat() / max)
                            drawRoundRect(track, Offset(0f, 0f), Size(size.width, size.height), CornerRadius(8f, 8f))
                            if (v > 0) drawRoundRect(if (i == 6) primary else primary.copy(alpha = 0.6f), Offset(0f, size.height - h.coerceAtLeast(8f)), Size(size.width, h.coerceAtLeast(8f)), CornerRadius(8f, 8f))
                        }
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Card("Quand tu écoutes (30 jours)") {
            val max = (s.hours.maxOrNull() ?: 0L).coerceAtLeast(1L)
            Canvas(Modifier.fillMaxWidth().height(70.dp)) {
                val bw = size.width / 24f
                s.hours.forEachIndexed { h, v ->
                    val bh = (size.height * v / max).coerceAtLeast(if (v > 0) 4f else 0f)
                    drawRoundRect(secondary.copy(alpha = if (v == max) 1f else 0.55f), Offset(h * bw + bw * 0.15f, size.height - bh), Size(bw * 0.7f, bh), CornerRadius(4f, 4f))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("0h", "6h", "12h", "18h", "24h").forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            val peak = s.hours.indices.maxByOrNull { s.hours[it] } ?: 0
            val part = when (peak) { in 5..11 -> "le matin"; in 12..17 -> "l'après-midi"; in 18..22 -> "le soir"; else -> "la nuit" }
            if (s.hours[peak] > 0) Text("Tu écoutes surtout $part (vers ${peak}h).", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }

        val total = (s.musicMs + s.podcastMs).coerceAtLeast(1L)
        Card("Musique vs podcasts (30 jours)") {
            Row(Modifier.fillMaxWidth().height(14.dp)) {
                if (s.musicMs > 0) Box(Modifier.weight(s.musicMs.toFloat()).fillMaxHeight().padding(end = 1.dp).background(primary, RoundedCornerShape(7.dp)))
                if (s.podcastMs > 0) Box(Modifier.weight(s.podcastMs.toFloat()).fillMaxHeight().background(secondary, RoundedCornerShape(7.dp)))
            }
            Text("Musique ${(100 * s.musicMs / total)} % · ${fmtLong(s.musicMs)}      Podcasts ${(100 * s.podcastMs / total)} % · ${fmtLong(s.podcastMs)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }

        if (s.topTracks.isNotEmpty()) Card("Top titres") {
            s.topTracks.forEachIndexed { i, (t, a, ms) ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", fontWeight = FontWeight.Bold, color = primary, modifier = Modifier.width(24.dp))
                    Column(Modifier.weight(1f)) { Text(t, maxLines = 1); Text(a, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(fmtLong(ms), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (s.topArtists.isNotEmpty()) Card("Top artistes") {
            val max = s.topArtists.first().second.coerceAtLeast(1L)
            s.topArtists.forEach { (a, ms) ->
                Column(Modifier.padding(vertical = 4.dp)) {
                    Row { Text(a, maxLines = 1, modifier = Modifier.weight(1f)); Text(fmtLong(ms), style = MaterialTheme.typography.labelMedium) }
                    LinearProgressIndicator(progress = { ms.toFloat() / max }, modifier = Modifier.fillMaxWidth().height(4.dp).padding(top = 2.dp))
                }
            }
        }
        Text("Total : ${fmtLong(s.totalMs)} d'écoute · ${s.plays} lectures", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    ElevatedCard(modifier, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
            content()
        }
    }
}
