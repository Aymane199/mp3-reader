package app.pulse.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import app.pulse.MainVM

private val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

@Composable
fun MiniPlayer(vm: MainVM, tint: Color, onOpen: () -> Unit) {
    val p by vm.player.collectAsState()
    val t = p.track ?: return
    val shape = RoundedCornerShape(24.dp)
    val progress = if (p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f
    Row(
        Modifier.fillMaxWidth().shadow(14.dp, shape, ambientColor = tint, spotColor = tint)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.38f), Color.Transparent)), shape)
            .glass(shape, 0.02f).clip(shape).clickable(onClick = onOpen).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Art(t.artUri, t.title, Modifier.size(46.dp), 14.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.size(46.dp).clip(CircleShape).clickable { vm.togglePlay() }, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxSize().padding(3.dp), strokeWidth = 2.5.dp, color = Color.White.copy(alpha = 0.12f), trackColor = Color.Transparent)
            if (p.buffering) CircularProgressIndicator(Modifier.fillMaxSize().padding(3.dp), strokeWidth = 2.5.dp, color = Color.White)
            else CircularProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxSize().padding(3.dp), strokeWidth = 2.5.dp, color = Color.White, trackColor = Color.Transparent)
            Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (p.isPlaying) "Pause" else "Lecture", Modifier.size(26.dp))
        }
        IconButton({ vm.next() }) { Icon(Icons.Rounded.SkipNext, "Suivant") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(vm: MainVM, onClose: () -> Unit, onSound: () -> Unit) {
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
    val accent by animateColorAsState(rememberArtColor(t?.artUri).value, tween(700), label = "pl-accent")
    val artScale by animateFloatAsState(if (p.isPlaying) 1f else 0.86f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "artscale")

    Box(
        Modifier.fillMaxSize().background(Brand.bg)
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.60f), accent.copy(alpha = 0.18f), Color.Transparent)))
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Réduire", Modifier.size(32.dp)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("EN LECTURE", style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp, color = Color.White.copy(alpha = 0.7f))
                    if (t != null) Text(t.album, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f))
                }
                IconButton({ showQueue = !showQueue }) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, "File d'attente", tint = if (showQueue) accent else MaterialTheme.colorScheme.onSurface) }
            }
            if (t == null) { Spacer(Modifier.weight(1f)); Text("Rien en lecture"); Spacer(Modifier.weight(1f)); return@Column }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                if (showQueue) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        itemsIndexed(p.queue, key = { i, q -> q.id + "#" + i }) { i, q ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.playItem(i) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Art(q.artUri, q.title, Modifier.size(46.dp), 12.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(q.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (i == p.index) accent else MaterialTheme.colorScheme.onSurface, fontWeight = if (i == p.index) FontWeight.Bold else FontWeight.Normal)
                                    Text(q.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (i == p.index) EqBars(p.isPlaying, accent, Modifier.size(18.dp)) else IconButton({ vm.removeFromQueue(i) }) { Icon(Icons.Rounded.Close, "Retirer") }
                            }
                        }
                    }
                } else {
                    val side = minOf(maxWidth, maxHeight)
                    val shape = RoundedCornerShape(32.dp)
                    Art(
                        t.artUri, t.title,
                        Modifier.size(side).scale(artScale).shadow(36.dp, shape, ambientColor = accent, spotColor = accent),
                        32.dp,
                    )
                }
            }

            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(t.artist, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton({ vm.toggleDislike(t) }) { Icon(Icons.Rounded.ThumbDown, "Pas aimé", tint = if (dis) MaterialTheme.colorScheme.error else Color.White.copy(alpha = 0.6f)) }
                IconButton({ vm.toggleFavorite(t) }) { Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favori", tint = if (fav) Color(0xFFFF5C8A) else Color.White, modifier = Modifier.size(28.dp)) }
            }

            val dur = p.durationMs.coerceAtLeast(1L).toFloat()
            val seekColors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.22f))
            Slider(
                value = (drag ?: p.positionMs.toFloat()).coerceIn(0f, dur), valueRange = 0f..dur,
                onValueChange = { drag = it }, onValueChangeFinished = { drag?.let { vm.seekTo(it.toLong()) }; drag = null },
                colors = seekColors,
                thumb = { Box(Modifier.size(16.dp).background(Color.White, CircleShape)) },
                track = { st -> SliderDefaults.Track(st, colors = seekColors, drawStopIndicator = null, thumbTrackGapSize = 0.dp) },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text(fmt((drag ?: p.positionMs.toFloat()).toLong()), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                Text(fmt(p.durationMs), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
            }

            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.toggleShuffle() }) { Icon(Icons.Rounded.Shuffle, "Aléatoire", tint = if (p.shuffle) accent else Color.White.copy(alpha = 0.6f)) }
                IconButton({ vm.prev() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, "Précédent", Modifier.size(38.dp)) }
                Box(
                    Modifier.size(76.dp).shadow(26.dp, CircleShape, ambientColor = accent, spotColor = accent).background(Color.White, CircleShape).clip(CircleShape).clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (p.buffering) CircularProgressIndicator(Modifier.size(34.dp), strokeWidth = 3.dp, color = Color.Black)
                    else Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (p.isPlaying) "Pause" else "Lecture", Modifier.size(42.dp), tint = Color(0xFF0B0B14))
                }
                IconButton({ vm.next() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, "Suivant", Modifier.size(38.dp)) }
                IconButton({ vm.cycleRepeat() }) {
                    Icon(if (p.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Répéter", tint = if (p.repeat != Player.REPEAT_MODE_OFF) accent else Color.White.copy(alpha = 0.6f))
                }
            }

            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.skip(-10_000) }) { Icon(Icons.Rounded.Replay10, "Reculer de 10 secondes") }
                GlassChip(Icons.Rounded.Equalizer, "Son", false, onSound)
                GlassChip(Icons.Rounded.Speed, "${"%.2f".format(p.speed).trimEnd('0').trimEnd('.')}x", p.speed != 1f) {
                    val i = speeds.indexOfFirst { it > p.speed + 0.01f }; vm.setSpeed(if (i < 0) speeds.first() else speeds[i])
                }
                Box {
                    GlassChip(Icons.Rounded.Bedtime, when { sleep > 0 -> fmt(sleep); sleep < 0 -> "Fin"; else -> "Veille" }, sleep != 0L) { sleepMenu = true }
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

@Composable
fun GlassChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).then(if (active) Modifier.background(Brand.accent, shape) else Modifier.glass(shape, 0.08f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = Color.White)
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
    }
}
