package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainVM
import app.pulse.data.Kind
import app.pulse.data.Meta
import app.pulse.data.Track
import coil.compose.AsyncImage

fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

fun titres(n: Int) = if (n > 1) "$n titres" else "$n titre"

fun fmtLong(ms: Long): String {
    val m = ms / 60_000
    return when {
        m < 1 -> if (ms < 1000) "0 min" else "${ms / 1000} s"
        m < 60 -> "$m min"
        else -> "${m / 60} h ${"%02d".format(m % 60)}"
    }
}

private val palette = listOf(
    0xFF6A45D8, 0xFF0F8F7A, 0xFFC2417A, 0xFF2F6FDB, 0xFFD2742B, 0xFF7A8F0F, 0xFF8E3FB5, 0xFF1F8AA8,
)

/** Artwork with a colourful gradient + initial as placeholder; the image covers it once loaded. */
@Composable
fun Art(url: String?, seed: String, modifier: Modifier = Modifier, corner: Dp = 12.dp) {
    val c = Color(palette[(seed.hashCode() and 0x7fffffff) % palette.size])
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(Brush.linearGradient(listOf(c, c.copy(alpha = 0.55f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            seed.trim().firstOrNull()?.uppercase() ?: "♪", color = Color.White.copy(alpha = 0.85f),
            fontSize = 22.sp, fontWeight = FontWeight.Bold,
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, modifier: Modifier = Modifier, actions: @Composable ColumnScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        actions()
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, onSearch: (() -> Unit)? = null) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, modifier = modifier,
        placeholder = { Text(hint) }, shape = RoundedCornerShape(28.dp),
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton({ onChange("") }) { Icon(Icons.Rounded.Close, "Effacer") } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
    )
}

@Composable
fun TrackRow(
    vm: MainVM, track: Track, meta: Meta?, playing: Boolean, onClick: () -> Unit,
    modifier: Modifier = Modifier, onRemove: (() -> Unit)? = null, extra: String? = null,
) {
    var menu by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    val disliked = meta?.disliked == true
    val fav = meta?.favorite == true
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Art(track.artUri, track.title, Modifier.size(48.dp), 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                color = when { playing -> MaterialTheme.colorScheme.primary; disliked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f); else -> MaterialTheme.colorScheme.onSurface },
            )
            val sub = listOfNotNull(track.artist.ifBlank { null }, if (track.durationMs > 0) fmt(track.durationMs) else null, extra).joinToString(" · ")
            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (meta != null && track.kind == Kind.PODCAST && meta.positionMs > 0 && track.durationMs > 0 && !meta.completed) {
                LinearProgressIndicator(progress = { (meta.positionMs.toFloat() / track.durationMs).coerceIn(0f, 1f) }, modifier = Modifier.padding(top = 4.dp).fillMaxWidth(0.6f).height(3.dp))
            }
        }
        if (playing) Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 4.dp))
        IconButton({ vm.toggleFavorite(track) }) {
            Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (fav) "Retirer des favoris" else "Ajouter aux favoris", tint = if (fav) Color(0xFFFF5C8A) else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "Plus") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("Lire ensuite") }, { menu = false; vm.playNext(track) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) })
                DropdownMenuItem({ Text("Ajouter à la file") }, { menu = false; vm.enqueue(track) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) })
                DropdownMenuItem({ Text("Ajouter à une playlist") }, { menu = false; pick = true }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) })
                DropdownMenuItem(
                    { Text(if (disliked) "Retirer « pas aimé »" else "Pas aimé (exclu du mix)") },
                    { menu = false; vm.toggleDislike(track) },
                    leadingIcon = { Icon(Icons.Rounded.ThumbDown, null) },
                )
                if (onRemove != null) DropdownMenuItem({ Text("Retirer de la liste") }, { menu = false; onRemove() }, leadingIcon = { Icon(Icons.Rounded.Delete, null) })
            }
        }
    }
    if (pick) PlaylistPicker(vm, track) { pick = false }
}

@Composable
fun PlaylistPicker(vm: MainVM, track: Track, onDismiss: () -> Unit) {
    val lists by vm.playlists.collectAsState()
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter à une playlist") },
        text = {
            Column {
                if (creating) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nom de la playlist") }, singleLine = true)
                } else {
                    lists.forEach { p ->
                        Text(p.name, Modifier.fillMaxWidth().clickable { vm.addToPlaylist(p.id, track); onDismiss() }.padding(vertical = 12.dp))
                    }
                    Text("+ Nouvelle playlist", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().clickable { creating = true }.padding(vertical = 12.dp))
                }
            }
        },
        confirmButton = { if (creating) TextButton({ vm.createPlaylist(name, track); onDismiss() }, enabled = name.isNotBlank()) { Text("Créer") } },
        dismissButton = { TextButton(onDismiss) { Text("Annuler") } },
    )
}

@Composable
fun NewPlaylistDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Nouvelle playlist") },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Nom") }, singleLine = true) },
        confirmButton = { TextButton({ onCreate(name); onDismiss() }, enabled = name.isNotBlank()) { Text("Créer") } },
        dismissButton = { TextButton(onDismiss) { Text("Annuler") } },
    )
}

/** Square card used in horizontal carousels. */
@Composable
fun TrackCard(track: Track, onClick: () -> Unit, progress: Float? = null) {
    Column(Modifier.width(132.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)) {
        Art(track.artUri, track.title, Modifier.size(132.dp), 14.dp)
        if (progress != null && progress > 0f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp).clip(CircleShape))
        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
