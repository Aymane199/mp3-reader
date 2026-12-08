package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pulse.MainVM
import app.pulse.data.Kind
import java.util.Calendar

@Composable
fun HomeScreen(vm: MainVM, goTab: (Int) -> Unit, onSound: () -> Unit) {
    val library by vm.library.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val history by vm.history.collectAsState()
    val latest by vm.latestEpisodes.collectAsState()
    val metas by vm.metas.collectAsState()
    val stats by vm.stats.collectAsState()
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when { hour < 5 -> "Bonne nuit"; hour < 12 -> "Bonjour"; hour < 18 -> "Bon après-midi"; else -> "Bonsoir" }
    val now = remember { System.currentTimeMillis() }
    val seed = remember { kotlin.random.Random.nextLong() }   // stable order while the screen lives
    val unplayed = remember(library, metas) { library.filter { (metas[it.id]?.playCount ?: 0) == 0 && metas[it.id]?.disliked != true }.shuffled(kotlin.random.Random(seed)).take(15) }
    val forgotten = remember(library, metas) {
        library.filter { val m = metas[it.id]; m != null && m.playCount > 0 && now - m.lastPlayed > 30L * 86_400_000 && !m.disliked }.shuffled(kotlin.random.Random(seed)).take(15)
    }
    val last = history.firstOrNull()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Row(Modifier.padding(start = 20.dp, top = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting, style = MaterialTheme.typography.headlineMedium.copy(brush = Brush.horizontalGradient(listOf(Color(0xFFC4B5FD), Color(0xFF67E8F9)))))
                Text(
                    if (stats.todayMs > 0) "Déjà ${fmtLong(stats.todayMs)} d'écoute aujourd'hui" else "Qu'est-ce qu'on écoute ?",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalIconButton(onSound, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.White.copy(alpha = 0.08f))) { Icon(Icons.Rounded.Equalizer, "Réglages du son") }
        }

        if (last != null) {
            val m = metas[last.id]
            val prog = if (m != null && last.durationMs > 0 && !m.completed) (m.positionMs.toFloat() / last.durationMs).coerceIn(0f, 1f) else 0f
            val tint by rememberArtColor(last.artUri)
            val heroShape = RoundedCornerShape(30.dp)
            Box(
                Modifier.fillMaxWidth().padding(20.dp, 16.dp, 20.dp, 4.dp).clip(heroShape)
                    .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.85f), Color(0xFF14101F))), heroShape)
                    .clickable { vm.resumeLast() },
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Art(last.artUri, last.title, Modifier.size(84.dp).shadow(16.dp, RoundedCornerShape(20.dp)), 20.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("REPRENDRE", style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp, color = Color.White.copy(alpha = 0.75f))
                        Text(last.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Text(last.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White.copy(alpha = 0.75f))
                        if (prog > 0f) LinearProgressIndicator(progress = { prog }, modifier = Modifier.padding(top = 10.dp).fillMaxWidth().height(4.dp).clip(CircleShape), color = Color.White, trackColor = Color.White.copy(alpha = 0.25f))
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(52.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, "Reprendre", tint = Color(0xFF0B0B14), modifier = Modifier.size(30.dp)) }
                }
            }
        }

        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip(Icons.Rounded.Shuffle, "Aléatoire", false) { vm.shuffleAll(library.filter { it.kind == Kind.MUSIC }) }
            GlassChip(Icons.Rounded.Favorite, "Mix favoris", false) { vm.shuffleAll(favorites) }
            GlassChip(Icons.Rounded.Explore, "Découverte", false) { vm.shuffleAll(unplayed) }
        }

        if (stats.streak > 0 || stats.weekMs > 0) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(24.dp)).glass(RoundedCornerShape(24.dp), 0.06f).clickable { goTab(3) }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color(0xFFFF9A3C), modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (stats.streak > 1) "${stats.streak} jours de suite !" else "Cette semaine", fontWeight = FontWeight.SemiBold)
                        Text("${fmtLong(stats.weekMs)} d'écoute sur 7 jours", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, null)
                }
            }
        }

        if (history.size > 1) {
            SectionTitle("Écoutés récemment")
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(history.take(15), key = { it.id }) { t ->
                    val m = metas[t.id]
                    TrackCard(t, { vm.play(history, history.indexOf(t)) }, if (t.kind == Kind.PODCAST && m != null && t.durationMs > 0) m.positionMs.toFloat() / t.durationMs else null)
                }
            }
        }

        if (latest.isNotEmpty()) {
            SectionTitle("Nouveaux épisodes") { TextButton({ goTab(2) }) { Text("Tout voir") } }
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(latest.take(12), key = { it.id }) { t ->
                    val m = metas[t.id]
                    TrackCard(t, { vm.play(latest, latest.indexOf(t)) }, if (m != null && t.durationMs > 0 && !m.completed) m.positionMs.toFloat() / t.durationMs else null)
                }
            }
        }

        if (unplayed.isNotEmpty()) {
            SectionTitle("À découvrir")
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(unplayed, key = { it.id }) { t -> TrackCard(t, { vm.play(unplayed, unplayed.indexOf(t)) }) }
            }
        }
        if (forgotten.isNotEmpty()) {
            SectionTitle("Oubliés depuis un moment")
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(forgotten, key = { it.id }) { t -> TrackCard(t, { vm.play(forgotten, forgotten.indexOf(t)) }) }
            }
        }

        if (library.isEmpty() && history.isEmpty() && latest.isEmpty()) {
            EmptyState(Icons.Rounded.MusicNote, "Bienvenue sur Pulse", "Ajoute de la musique depuis ton téléphone ou abonne-toi à un podcast pour commencer.") {
                Button({ goTab(1) }) { Text("Ouvrir la bibliothèque") }
                OutlinedButton({ goTab(2) }) { Text("Trouver des podcasts") }
            }
        }
    }
}
