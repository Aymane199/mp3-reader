package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.pulse.MainVM

private val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

@Composable
fun MiniPlayer(vm: MainVM, onOpen: () -> Unit) {
    val p by vm.player.collectAsState()
    val t = p.track ?: return
    Surface(
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
        color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 3.dp,
    ) {
        Column {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Art(t.artUri, t.title, Modifier.size(44.dp), 10.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (p.buffering) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                IconButton({ vm.togglePlay() }) { Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (p.isPlaying) "Pause" else "Lecture", Modifier.size(30.dp)) }
                IconButton({ vm.next() }) { Icon(Icons.Rounded.SkipNext, "Suivant") }
            }
            LinearProgressIndicator(progress = { if (p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth().height(2.dp), trackColor = Color.Transparent)
        }
    }
}

@Composable
fun PlayerScreen(vm: MainVM, onClose: () -> Unit) {
    val p by vm.player.collectAsState()
    val metas by vm.metas.collectAsState()
    val sleep by vm.sleep.collectAsState()
    var showQueue by remember { mutableStateOf(false) }
    var sleepMenu by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val t = p.track
    val meta = t?.let { metas[it.id] }
    val fav = meta?.favorite == true
    val dis = meta?.disliked == true

    Surface(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }, color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Réduire", Modifier.size(32.dp)) }
                Text("En lecture", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                IconButton({ showQueue = !showQueue }) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, "File d'attente", tint = if (showQueue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
            }
            if (t == null) { Spacer(Modifier.weight(1f)); Text("Rien en lecture"); Spacer(Modifier.weight(1f)); return@Column }

            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                if (showQueue) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        itemsIndexed(p.queue, key = { i, q -> q.id + "#" + i }) { i, q ->
                            Row(Modifier.fillMaxWidth().clickable { vm.playItem(i) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Art(q.artUri, q.title, Modifier.size(44.dp), 8.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(q.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (i == p.index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = if (i == p.index) FontWeight.Bold else FontWeight.Normal)
                                    Text(q.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (i != p.index) IconButton({ vm.removeFromQueue(i) }) { Icon(Icons.Rounded.Close, "Retirer") }
                            }
                        }
                    }
                } else {
                    Art(t.artUri, t.title, Modifier.fillMaxWidth().aspectRatio(1f), 28.dp)
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(t.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton({ vm.toggleDislike(t) }) { Icon(Icons.Rounded.ThumbDown, "Pas aimé", tint = if (dis) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton({ vm.toggleFavorite(t) }) { Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favori", tint = if (fav) Color(0xFFFF5C8A) else MaterialTheme.colorScheme.onSurface) }
            }

            val dur = p.durationMs.coerceAtLeast(1L).toFloat()
            Slider(
                value = (drag ?: p.positionMs.toFloat()).coerceIn(0f, dur), valueRange = 0f..dur,
                onValueChange = { drag = it }, onValueChangeFinished = { drag?.let { vm.seekTo(it.toLong()) }; drag = null },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text(fmt((drag ?: p.positionMs.toFloat()).toLong()), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text(fmt(p.durationMs), style = MaterialTheme.typography.labelMedium)
            }

            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.toggleShuffle() }) { Icon(Icons.Rounded.Shuffle, "Aléatoire", tint = if (p.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton({ vm.prev() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, "Précédent", Modifier.size(36.dp)) }
                FilledIconButton({ vm.togglePlay() }, Modifier.size(72.dp)) {
                    if (p.buffering) CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (p.isPlaying) "Pause" else "Lecture", Modifier.size(40.dp))
                }
                IconButton({ vm.next() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, "Suivant", Modifier.size(36.dp)) }
                IconButton({ vm.cycleRepeat() }) {
                    Icon(if (p.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Répéter", tint = if (p.repeat != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.skip(-10_000) }) { Icon(Icons.Rounded.Replay10, "Reculer de 10 secondes") }
                AssistChip({ val i = speeds.indexOfFirst { it > p.speed + 0.01f }; vm.setSpeed(if (i < 0) speeds.first() else speeds[i]) }, { Text("${"%.2f".format(p.speed).trimEnd('0').trimEnd('.')}x") }, leadingIcon = { Icon(Icons.Rounded.Speed, null, Modifier.size(18.dp)) })
                Box {
                    AssistChip(
                        { sleepMenu = true },
                        { Text(when { sleep > 0 -> fmt(sleep); sleep < 0 -> "Fin du titre"; else -> "Sommeil" }) },
                        leadingIcon = { Icon(Icons.Rounded.Bedtime, null, Modifier.size(18.dp)) },
                        colors = if (sleep != 0L) AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else AssistChipDefaults.assistChipColors(),
                    )
                    DropdownMenu(sleepMenu, { sleepMenu = false }) {
                        listOf(15 to "15 minutes", 30 to "30 minutes", 45 to "45 minutes", 60 to "1 heure", -1 to "Fin du titre", 0 to "Désactiver").forEach { (m, label) ->
                            DropdownMenuItem({ Text(label) }, { vm.setSleep(m); sleepMenu = false })
                        }
                    }
                }
                IconButton({ vm.skip(30_000) }) { Icon(Icons.Rounded.Forward30, "Avancer de 30 secondes") }
            }
        }
    }
}
