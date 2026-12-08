package app.pulse.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainVM

private data class TabDef(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    TabDef("Accueil", Icons.Rounded.Home),
    TabDef("Biblio", Icons.Rounded.LibraryMusic),
    TabDef("Podcasts", Icons.Rounded.Podcasts),
    TabDef("Stats", Icons.Rounded.BarChart),
)

@Composable
fun App(vm: MainVM, hasPermission: Boolean, requestPerm: () -> Unit, importFiles: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<Detail>() }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showSound by rememberSaveable { mutableStateOf(false) }
    val p by vm.player.collectAsState()
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.message.collect { snack.showSnackbar(it) } }

    val accent by rememberArtColor(p.track?.artUri)
    val glow by animateColorAsState(accent, tween(900), label = "glow")

    BackHandler(showSound) { showSound = false }
    BackHandler(showPlayer && !showSound) { showPlayer = false }
    BackHandler(!showPlayer && !showSound && stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }

    Box(
        Modifier.fillMaxSize().background(Brand.bg).drawBehind {
            drawRect(Brush.radialGradient(listOf(glow.copy(alpha = 0.30f), Color.Transparent), Offset(0f, 0f), size.width * 1.2f))
            drawRect(Brush.radialGradient(listOf(Brand.cyan.copy(alpha = 0.10f), Color.Transparent), Offset(size.width, size.height * 0.1f), size.width * 0.9f))
        }
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                    if (p.track != null) { MiniPlayer(vm, glow) { showPlayer = true }; Spacer(Modifier.height(8.dp)) }
                    FloatingNav(tab, stack.isEmpty()) { tab = it; stack.clear() }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                val d = stack.lastOrNull()
                if (d != null) DetailScreen(vm, d) { stack.removeAt(stack.lastIndex) }
                else Crossfade(tab, animationSpec = tween(220), label = "tabs") { t ->
                    when (t) {
                        0 -> HomeScreen(vm, { tab = it; stack.clear() }, { showSound = true })
                        1 -> LibraryScreen(vm, hasPermission, requestPerm, importFiles) { stack.add(it) }
                        2 -> PodcastsScreen(vm) { stack.add(it) }
                        else -> StatsScreen(vm)
                    }
                }
            }
        }
        AnimatedVisibility(showPlayer, enter = slideInVertically(tween(380)) { it } + fadeIn(), exit = slideOutVertically(tween(300)) { it } + fadeOut()) {
            PlayerScreen(vm, onClose = { showPlayer = false }, onSound = { showSound = true })
        }
        AnimatedVisibility(showSound, enter = slideInVertically(tween(320)) { it } + fadeIn(), exit = slideOutVertically(tween(260)) { it } + fadeOut()) {
            SoundScreen(vm) { showSound = false }
        }
    }
}

@Composable
private fun FloatingNav(tab: Int, active: Boolean, onTab: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f), shape).glass(shape, 0.03f).padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        tabs.forEachIndexed { i, t ->
            val sel = active && tab == i
            val tint by animateColorAsState(if (sel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, tween(200), label = "nt")
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                ) { onTab(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(width = 52.dp, height = 30.dp).then(if (sel) Modifier.background(Brand.accent, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(22.dp)) }
                Text(t.label, color = tint, fontSize = 11.sp, maxLines = 1, softWrap = false, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}
