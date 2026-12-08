package app.pulse.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.MainVM
import app.pulse.data.Kind
import app.pulse.data.Track

sealed interface Detail {
    data class Album(val name: String) : Detail
    data class Artist(val name: String) : Detail
    data class Folder(val name: String) : Detail
    data class Playlist(val id: Long, val name: String) : Detail
    data class Pod(val podcast: app.pulse.data.Podcast) : Detail
}

private val sections = listOf("Titres", "Albums", "Artistes", "Dossiers", "Favoris", "Playlists", "Historique")
private val sorts = listOf("Titre", "Artiste", "Récents", "Durée")

@Composable
fun LibraryScreen(vm: MainVM, hasPermission: Boolean, requestPerm: () -> Unit, importFiles: () -> Unit, open: (Detail) -> Unit) {
    val library by vm.library.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val history by vm.history.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val counts by vm.playlistCounts.collectAsState()
    val metas by vm.metas.collectAsState()
    val player by vm.player.collectAsState()
    val scanning by vm.scanning.collectAsState()
    var section by rememberSaveable { mutableIntStateOf(0) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    var newPl by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val music = remember(library) { library }
    val filtered = remember(music, query, sort) {
        val q = query.trim().lowercase()
        val base = if (q.isEmpty()) music else music.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) || it.album.lowercase().contains(q) }
        when (sort) {
            1 -> base.sortedBy { it.artist.lowercase() }
            2 -> base.sortedByDescending { it.addedAt }
            3 -> base.sortedByDescending { it.durationMs }
            else -> base.sortedBy { it.title.lowercase() }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Bibliothèque", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(importFiles) { Icon(Icons.Rounded.FileUpload, "Importer des fichiers audio") }
            IconButton({ vm.rescan() }) { Icon(Icons.Rounded.Refresh, "Actualiser") }
        }
        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
        SearchField(query, { query = it }, "Rechercher titre, artiste, album", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sections.forEachIndexed { i, s -> FilterChip(section == i, { section = i }, { Text(s) }) }
        }

        when (section) {
            0 -> {
                if (music.isEmpty()) {
                    EmptyState(Icons.Rounded.LibraryMusic, if (hasPermission) "Aucune musique trouvée" else "Accès à la musique requis",
                        if (hasPermission) "Importe des fichiers audio ou ajoute de la musique sur ton téléphone." else "Pulse a besoin de lire les fichiers audio de ton téléphone.") {
                        if (!hasPermission) Button(requestPerm) { Text("Autoriser l'accès") }
                        OutlinedButton(importFiles) { Text("Importer des fichiers") }
                    }
                } else {
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${filtered.size} titres", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        FilledTonalButton({ vm.shuffleAll(filtered) }, contentPadding = PaddingValues(horizontal = 14.dp)) { Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Aléatoire") }
                        Box {
                            TextButton({ sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(sorts[sort]) }
                            DropdownMenu(sortMenu, { sortMenu = false }) { sorts.forEachIndexed { i, s -> DropdownMenuItem({ Text(s) }, { sort = i; sortMenu = false }) } }
                        }
                    }
                    TrackList(vm, filtered, metas, player.track?.id)
                }
            }
            1 -> {
                val groups = remember(filtered) { filtered.groupBy { it.album }.toList().sortedBy { it.first.lowercase() } }
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(groups, key = { it.first }) { (name, tr) -> GroupRow(tr.first(), name, "${tr.first().artist} · ${tr.size} titres") { open(Detail.Album(name)) } }
                }
            }
            2 -> {
                val groups = remember(filtered) { filtered.groupBy { it.artist }.toList().sortedBy { it.first.lowercase() } }
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(groups, key = { it.first }) { (name, tr) -> GroupRow(tr.first(), name, "${tr.size} titres") { open(Detail.Artist(name)) } }
                }
            }
            3 -> {
                val groups = remember(filtered) { filtered.groupBy { it.folder.ifBlank { "Autres" } }.toList().sortedBy { it.first.lowercase() } }
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(groups, key = { it.first }) { (name, tr) -> GroupRow(null, name, "${tr.size} titres") { open(Detail.Folder(name)) } }
                }
            }
            4 -> {
                if (favorites.isEmpty()) EmptyState(Icons.Rounded.FavoriteBorder, "Pas encore de favoris", "Touche le cœur à côté d'un titre pour le retrouver ici.")
                else {
                    PlayBar(vm, favorites)
                    TrackList(vm, favorites, metas, player.track?.id)
                }
            }
            5 -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    item {
                        ListItem(
                            headlineContent = { Text("Nouvelle playlist", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
                            leadingContent = { Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.clickable { newPl = true },
                        )
                    }
                    items(playlists, key = { it.id }) { p ->
                        ListItem(
                            headlineContent = { Text(p.name) },
                            supportingContent = { Text("${counts[p.id] ?: 0} titres") },
                            leadingContent = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                            trailingContent = { IconButton({ vm.deletePlaylist(p.id) }) { Icon(Icons.Rounded.Delete, "Supprimer") } },
                            modifier = Modifier.clickable { open(Detail.Playlist(p.id, p.name)) },
                        )
                    }
                }
            }
            else -> {
                if (history.isEmpty()) EmptyState(Icons.Rounded.History, "Historique vide", "Les titres que tu écoutes apparaîtront ici.")
                else {
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${history.size} derniers titres", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        TextButton({ confirmClear = true }) { Text("Effacer") }
                    }
                    TrackList(vm, history, metas, player.track?.id)
                }
            }
        }
    }
    if (newPl) NewPlaylistDialog({ newPl = false }) { vm.createPlaylist(it) }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false }, title = { Text("Effacer l'historique ?") },
        text = { Text("Tes statistiques d'écoute sont conservées.") },
        confirmButton = { TextButton({ vm.clearHistory(); confirmClear = false }) { Text("Effacer") } },
        dismissButton = { TextButton({ confirmClear = false }) { Text("Annuler") } },
    )
}

@Composable
fun PlayBar(vm: MainVM, tracks: List<Track>) {
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ vm.play(tracks, 0) }) { Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Lecture") }
        FilledTonalButton({ vm.shuffleAll(tracks) }) { Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(4.dp)); Text("Aléatoire") }
    }
}

@Composable
fun TrackList(vm: MainVM, tracks: List<Track>, metas: Map<String, app.pulse.data.Meta>, currentId: String?, onRemove: ((Track) -> Unit)? = null, modifier: Modifier = Modifier) {
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 16.dp)) {
        itemsIndexed(tracks, key = { i, t -> t.id + "#" + i }) { i, t ->
            TrackRow(vm, t, metas[t.id], t.id == currentId, { vm.play(tracks, i) }, onRemove = onRemove?.let { f -> { f(t) } })
        }
    }
}

@Composable
private fun GroupRow(art: Track?, title: String, sub: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, maxLines = 1) },
        supportingContent = { Text(sub, maxLines = 1) },
        leadingContent = { if (art != null) Art(art.artUri, title, Modifier.size(48.dp), 10.dp) else Icon(Icons.Rounded.Folder, null, Modifier.size(48.dp)) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
fun DetailScreen(vm: MainVM, detail: Detail, back: () -> Unit) {
    val library by vm.library.collectAsState()
    val metas by vm.metas.collectAsState()
    val player by vm.player.collectAsState()
    if (detail is Detail.Pod) { PodcastDetail(vm, detail.podcast, back); return }
    val title: String
    val tracks: List<Track>
    var remove: ((Track) -> Unit)? = null
    when (detail) {
        is Detail.Album -> { title = detail.name; tracks = library.filter { it.album == detail.name } }
        is Detail.Artist -> { title = detail.name; tracks = library.filter { it.artist == detail.name } }
        is Detail.Folder -> { title = detail.name; tracks = library.filter { it.folder.ifBlank { "Autres" } == detail.name } }
        is Detail.Playlist -> {
            title = detail.name
            val pl by remember(detail.id) { vm.playlistTracks(detail.id) }.collectAsState(emptyList())
            tracks = pl
            remove = { t -> vm.removeFromPlaylist(detail.id, t) }
        }
        else -> { title = ""; tracks = emptyList() }
    }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp, top = 4.dp)) {
            IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
        }
        if (tracks.isEmpty()) EmptyState(Icons.Rounded.MusicNote, "Rien ici", "Cette liste est vide pour le moment.")
        else {
            PlayBar(vm, tracks)
            Spacer(Modifier.height(6.dp))
            TrackList(vm, tracks, metas, player.track?.id, remove)
        }
    }
}
