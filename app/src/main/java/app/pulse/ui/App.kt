package app.pulse.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import app.pulse.MainVM

private data class TabDef(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    TabDef("Accueil", Icons.Rounded.Home),
    TabDef("Bibliothèque", Icons.Rounded.LibraryMusic),
    TabDef("Podcasts", Icons.Rounded.Podcasts),
    TabDef("Stats", Icons.Rounded.BarChart),
)

@Composable
fun App(vm: MainVM, hasPermission: Boolean, requestPerm: () -> Unit, importFiles: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<Detail>() }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    val p by vm.player.collectAsState()
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.message.collect { snack.showSnackbar(it) } }

    BackHandler(showPlayer) { showPlayer = false }
    BackHandler(!showPlayer && stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                Column {
                    if (p.track != null) MiniPlayer(vm) { showPlayer = true }
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        tabs.forEachIndexed { i, t ->
                            NavigationBarItem(tab == i && stack.isEmpty(), { tab = i; stack.clear() }, { Icon(t.icon, t.label) }, label = { Text(t.label, maxLines = 1, softWrap = false, fontSize = 11.sp) })
                        }
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                val d = stack.lastOrNull()
                if (d != null) DetailScreen(vm, d) { stack.removeAt(stack.lastIndex) }
                else when (tab) {
                    0 -> HomeScreen(vm) { tab = it; stack.clear() }
                    1 -> LibraryScreen(vm, hasPermission, requestPerm, importFiles) { stack.add(it) }
                    2 -> PodcastsScreen(vm) { stack.add(it) }
                    else -> StatsScreen(vm)
                }
            }
        }
        AnimatedVisibility(showPlayer, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            PlayerScreen(vm) { showPlayer = false }
        }
    }
}
