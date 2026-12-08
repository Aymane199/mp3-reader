package app.pulse.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pulse.MainVM
import app.pulse.data.Podcast
import app.pulse.data.toTrack
import java.text.DateFormat
import java.util.Date

private val topics = listOf("Actualités", "Histoire", "Science", "Humour", "Technologie", "Musique", "Sport", "Santé")

@Composable
fun PodcastsScreen(vm: MainVM, open: (Detail) -> Unit) {
    val subs by vm.subscriptions.collectAsState()
    val results by vm.searchResults.collectAsState()
    val searching by vm.searching.collectAsState()
    val error by vm.searchError.collectAsState()
    val latest by vm.latestEpisodes.collectAsState()
    val metas by vm.metas.collectAsState()
    val player by vm.player.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { Text("Podcasts", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp)) }
        item {
            SearchField(query, { query = it; if (it.isEmpty()) vm.clearSearch() }, "Chercher un podcast ou coller un lien RSS", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) { vm.search(query) }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                topics.forEach { t -> SuggestionChip({ query = t; vm.search(t) }, { Text(t) }) }
            }
        }
        if (searching) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) }
        if (error != null) item { Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }

        if (results.isNotEmpty()) {
            item { SectionTitle("Résultats") { TextButton({ query = ""; vm.clearSearch() }) { Text("Fermer") } } }
            items(results, key = { it.feedUrl }) { p ->
                val subscribed = subs.any { it.feedUrl == p.feedUrl }
                ListItem(
                    headlineContent = { Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(p.author, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Art(p.artUrl, p.title, Modifier.size(56.dp), 12.dp) },
                    trailingContent = {
                        if (subscribed) Icon(Icons.Rounded.CheckCircle, "Abonné", tint = MaterialTheme.colorScheme.primary)
                        else FilledTonalIconButton({ vm.subscribe(p) }) { Icon(Icons.Rounded.Add, "S'abonner") }
                    },
                    modifier = Modifier.clickable { vm.openPodcast(p); open(Detail.Pod(p)) },
                )
            }
        } else {
            if (subs.isNotEmpty()) {
                item { SectionTitle("Mes abonnements") }
                item {
                    val rows = (subs.size + 2) / 3
                    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().height((rows * 150).dp).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), userScrollEnabled = false) {
                        items(subs, key = { it.feedUrl }) { p ->
                            Column(Modifier.clickable { vm.openPodcast(p); open(Detail.Pod(p)) }) {
                                Art(p.artUrl, p.title, Modifier.fillMaxWidth().aspectRatio(1f), 14.dp)
                                Text(p.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
            if (latest.isNotEmpty()) {
                item { SectionTitle("Derniers épisodes") }
                itemsIndexed(latest, key = { i, t -> t.id + i }) { i, t ->
                    TrackRow(vm, t, metas[t.id], t.id == player.track?.id, { vm.play(latest, i) })
                }
            }
            if (subs.isEmpty() && !searching) item {
                EmptyState(Icons.Rounded.Podcasts, "Aucun abonnement", "Cherche un sujet ci-dessus ou colle l'adresse d'un flux RSS.")
            }
        }
    }
}


@Composable
fun PodcastDetail(vm: MainVM, podcast: Podcast, back: () -> Unit) {
    val pod by remember(podcast.feedUrl) { vm.podcast(podcast.feedUrl) }.collectAsState(initial = podcast)
    val episodes by remember(podcast.feedUrl) { vm.episodes(podcast.feedUrl) }.collectAsState(initial = emptyList())
    val subs by vm.subscriptions.collectAsState()
    val metas by vm.metas.collectAsState()
    val player by vm.player.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val downloading by vm.downloading.collectAsState()
    val p = pod ?: podcast
    val subscribed = subs.any { it.feedUrl == p.feedUrl }
    val df = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(Modifier.padding(end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
                Spacer(Modifier.weight(1f))
            }
            Row(Modifier.padding(horizontal = 20.dp)) {
                Art(p.artUrl, p.title, Modifier.size(104.dp), 18.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(p.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(p.author, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    if (subscribed) OutlinedButton({ vm.unsubscribe(p.feedUrl) }) { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Abonné") }
                    else Button({ vm.subscribe(p) }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("S'abonner") }
                }
            }
            if (p.description.isNotBlank()) Text(p.description, maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp, 12.dp))
            if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp))
            SectionTitle("${episodes.size} épisodes")
        }
        if (episodes.isEmpty() && !refreshing) item { EmptyState(Icons.Rounded.CloudOff, "Aucun épisode", "Vérifie ta connexion puis réessaie.") }
        itemsIndexed(episodes, key = { _, e -> e.id }) { i, e ->
            val m = metas[e.id]
            val busy = e.id in downloading
            Column(Modifier.fillMaxWidth().clickable { vm.playEpisodes(episodes, i) }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text(e.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                    color = if (e.id == player.track?.id) MaterialTheme.colorScheme.primary else if (m?.completed == true) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                Text(listOfNotNull(if (e.pubDate > 0) df.format(Date(e.pubDate)) else null, if (e.durationMs > 0) fmtLong(e.durationMs) else null, if (m?.completed == true) "Écouté" else null).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (e.description.isNotBlank()) Text(e.description, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (m != null && e.durationMs > 0 && m.positionMs > 0 && !m.completed) LinearProgressIndicator(progress = { (m.positionMs.toFloat() / e.durationMs).coerceIn(0f, 1f) }, modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ vm.playEpisodes(episodes, i) }) { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Lire") }
                    TextButton({ vm.enqueue(e.toTrack()) }) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("File") }
                    when {
                        busy -> CircularProgressIndicator(Modifier.size(20.dp).padding(2.dp), strokeWidth = 2.dp)
                        e.localPath != null -> TextButton({ vm.deleteDownload(e) }) { Icon(Icons.Rounded.DownloadDone, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Hors ligne") }
                        else -> TextButton({ vm.download(e) }) { Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Télécharger") }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}
