package app.pulse.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.sp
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
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(32.dp))
                .background(Brand.accent, RoundedCornerShape(32.dp)).padding(24.dp),
        ) {
            Column {
                Text("AUJOURD'HUI", style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp, color = Color.White.copy(alpha = 0.8f))
                Text(fmtLong(s.todayMs), fontSize = 46.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = (-1.5).sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeroPill(if (s.streak > 0) "🔥 ${s.streak} j de suite" else "🔥 —")
                    HeroPill("${s.plays} lectures")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("7 jours", fmtLong(s.weekMs), Modifier.weight(1f))
            StatTile("30 jours", fmtLong(s.monthMs), Modifier.weight(1f))
        }

        Card("7 derniers jours") {
            val max = (s.last7.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
            Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                s.last7.forEachIndexed { i, (label, v) ->
                    val grow by animateFloatAsState(if (v > 0) v.toFloat() / max else 0f, tween(900, delayMillis = i * 70), label = "bar$i")
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Canvas(Modifier.fillMaxWidth(0.55f).height(90.dp)) {
                            val h = (size.height * grow).coerceAtLeast(if (v > 0) 10f else 0f)
                            drawRoundRect(track, Offset(0f, 0f), Size(size.width, size.height), CornerRadius(14f, 14f))
                            if (v > 0) drawRoundRect(
                                Brush.verticalGradient(listOf(if (i == 6) Brand.pink else primary, Color(0xFF8B5CF6).copy(alpha = if (i == 6) 1f else 0.55f)), startY = size.height - h, endY = size.height),
                                Offset(0f, size.height - h), Size(size.width, h), CornerRadius(14f, 14f),
                            )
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
            val sweep by animateFloatAsState(360f * s.musicMs / total, tween(1000), label = "donut")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val st = Stroke(16.dp.toPx(), cap = StrokeCap.Round)
                        val inset = 8.dp.toPx()
                        val sz = Size(size.width - 2 * inset, size.height - 2 * inset)
                        drawArc(secondary, 0f, 360f, false, Offset(inset, inset), sz, style = st)
                        drawArc(Brush.sweepGradient(listOf(Brand.violet, Brand.pink, Brand.violet)), -90f, sweep, false, Offset(inset, inset), sz, style = st)
                    }
                    Text("${100 * s.musicMs / total}%", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Spacer(Modifier.width(20.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LegendDot(Brand.violet, "Musique", fmtLong(s.musicMs))
                    LegendDot(secondary, "Podcasts", fmtLong(s.podcastMs))
                }
            }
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
private fun HeroPill(text: String) {
    Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp))
}

@Composable
private fun LegendDot(color: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Column { Text(label, fontSize = 13.sp); Text(value, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Box(modifier.glass(RoundedCornerShape(24.dp), 0.06f)) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp).glass(RoundedCornerShape(28.dp), 0.05f)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
            content()
        }
    }
}
