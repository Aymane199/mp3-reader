package app.pulse.ui

import androidx.compose.foundation.clickable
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
fun HomeScreen(vm: MainVM, goTab: (Int) -> Unit) {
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
        Text(greeting, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp))
        Text(
            if (stats.todayMs > 0) "Déjà ${fmtLong(stats.todayMs)} d'écoute aujourd'hui" else "Qu'est-ce qu'on écoute ?",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        if (last != null) {
            val m = metas[last.id]
            val prog = if (m != null && last.durationMs > 0 && !m.completed) (m.positionMs.toFloat() / last.durationMs).coerceIn(0f, 1f) else 0f
            ElevatedCard(
                Modifier.fillMaxWidth().padding(20.dp, 16.dp, 20.dp, 4.dp).clickable { vm.resumeLast() },
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Art(last.artUri, last.title, Modifier.size(72.dp), 16.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Reprendre", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(last.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(last.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
                        if (prog > 0f) LinearProgressIndicator(progress = { prog }, modifier = Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp))
                    }
                    FilledIconButton({ vm.resumeLast() }) { Icon(Icons.Rounded.PlayArrow, "Reprendre") }
                }
            }
        }

        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip({ vm.shuffleAll(library.filter { it.kind == Kind.MUSIC }) }, { Text("Aléatoire") }, leadingIcon = { Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp)) })
            AssistChip({ vm.shuffleAll(favorites) }, { Text("Mix favoris") }, leadingIcon = { Icon(Icons.Rounded.Favorite, null, Modifier.size(18.dp)) })
            AssistChip({ vm.shuffleAll(unplayed) }, { Text("Découverte") }, leadingIcon = { Icon(Icons.Rounded.Explore, null, Modifier.size(18.dp)) })
        }

        if (stats.streak > 0 || stats.weekMs > 0) {
            ElevatedCard(Modifier.fillMaxWidth().padding(horizontal = 20.dp).clickable { goTab(3) }, shape = RoundedCornerShape(20.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(32.dp))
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
