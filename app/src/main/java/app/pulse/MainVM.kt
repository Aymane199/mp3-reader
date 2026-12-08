package app.pulse

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.pulse.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class PlayerUi(
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val queue: List<Track> = emptyList(),
    val index: Int = 0,
)

data class Stats(
    val todayMs: Long = 0, val weekMs: Long = 0, val monthMs: Long = 0, val totalMs: Long = 0,
    val streak: Int = 0, val plays: Int = 0,
    val last7: List<Pair<String, Long>> = emptyList(),
    val hours: List<Long> = List(24) { 0L },
    val topTracks: List<Triple<String, String, Long>> = emptyList(),
    val topArtists: List<Pair<String, Long>> = emptyList(),
    val musicMs: Long = 0, val podcastMs: Long = 0,
)

object StatsCalc {
    private val dayNames = listOf("L", "M", "M", "J", "V", "S", "D")

    fun compute(logs: List<LogRow>, totalMs: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Stats {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val perDay = HashMap<LocalDate, Long>()
        val hours = LongArray(24)
        val tracks = HashMap<String, Triple<String, String, Long>>()
        val artists = HashMap<String, Long>()
        var music = 0L; var pod = 0L; var plays = 0
        val monthStart = now - 30L * 86_400_000
        for (l in logs) {
            val d = Instant.ofEpochMilli(l.ts).atZone(zone).toLocalDate()
            perDay[d] = (perDay[d] ?: 0) + l.ms
            if (l.ms >= 30_000) plays++
            if (l.ts >= monthStart) {
                hours[Instant.ofEpochMilli(l.ts).atZone(zone).hour] += l.ms
                val cur = tracks[l.mediaId]
                tracks[l.mediaId] = Triple(l.title, l.artist, (cur?.third ?: 0) + l.ms)
                artists[l.artist] = (artists[l.artist] ?: 0) + l.ms
                if (l.kind == Kind.PODCAST.name) pod += l.ms else music += l.ms
            }
        }
        val last7 = (6 downTo 0).map { i ->
            val d = today.minusDays(i.toLong())
            dayNames[d.dayOfWeek.value - 1] to (perDay[d] ?: 0)
        }
        var streak = 0
        var d = if ((perDay[today] ?: 0) >= 60_000) today else today.minusDays(1)
        while ((perDay[d] ?: 0) >= 60_000) { streak++; d = d.minusDays(1) }
        return Stats(
            todayMs = perDay[today] ?: 0,
            weekMs = (0..6).sumOf { perDay[today.minusDays(it.toLong())] ?: 0 },
            monthMs = (0..29).sumOf { perDay[today.minusDays(it.toLong())] ?: 0 },
            totalMs = totalMs, streak = streak, plays = plays, last7 = last7, hours = hours.toList(),
            topTracks = tracks.values.sortedByDescending { it.third }.take(5),
            topArtists = artists.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
            musicMs = music, podcastMs = pod,
        )
    }
}

@OptIn(UnstableApi::class)
class MainVM(app: Application) : AndroidViewModel(app) {
    private val repo = (app as PulseApp).repo
    val dao = repo.dao
    private val scope get() = viewModelScope

    // ---- Library ----
    private val scanned = MutableStateFlow<List<Track>>(emptyList())
    val scanning = MutableStateFlow(false)
    val metas: StateFlow<Map<String, Meta>> =
        dao.allMeta().map { l -> l.associateBy { it.id } }.stateIn(scope, SharingStarted.Eagerly, emptyMap())
    val library: StateFlow<List<Track>> = combine(scanned, dao.allMeta()) { s, m ->
        s + m.filter { it.imported }.map { it.toTrack() }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val favorites: StateFlow<List<Track>> = dao.allMeta()
        .map { l -> l.filter { it.favorite }.sortedBy { it.title.lowercase() }.map { it.toTrack() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val history: StateFlow<List<Track>> = dao.allMeta()
        .map { l -> l.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }.take(200).map { it.toTrack() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val subscriptions = dao.subscriptions().stateIn(scope, SharingStarted.Eagerly, emptyList())
    val latestEpisodes = dao.latestEpisodes().map { l -> l.map { it.toTrack() } }.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val playlists = dao.playlists().stateIn(scope, SharingStarted.Eagerly, emptyList())
    val playlistCounts = dao.playlistCounts().map { l -> l.associate { it.playlistId to it.c } }.stateIn(scope, SharingStarted.Eagerly, emptyMap())
    private val totalListened = MutableStateFlow(0L)
    val stats: StateFlow<Stats> = dao.logs(System.currentTimeMillis() - 365L * 86_400_000)
        .map { logs -> StatsCalc.compute(logs, logs.sumOf { it.ms }) }
        .stateIn(scope, SharingStarted.Eagerly, Stats())

    // ---- Podcast UI state ----
    val searchResults = MutableStateFlow<List<Podcast>>(emptyList())
    val searching = MutableStateFlow(false)
    val searchError = MutableStateFlow<String?>(null)
    val refreshing = MutableStateFlow(false)
    val downloading = MutableStateFlow<Set<String>>(emptySet())
    val message = MutableSharedFlow<String>(extraBufferCapacity = 4)

    // ---- Sound ----
    val sound = repo.sound
    val eqInfo = repo.eqInfo
    private fun bandsNow() = Presets.resample(sound.value.bands, eqInfo.value.bands)
    fun setEqEnabled(on: Boolean) = repo.updateSound(sound.value.copy(enabled = on))
    fun setPreset(name: String) = repo.updateSound(sound.value.copy(preset = name, bands = Presets.curve(name, eqInfo.value.bands)))
    fun setBand(i: Int, db: Float) {
        val b = bandsNow().toMutableList(); if (i in b.indices) b[i] = db
        repo.updateSound(sound.value.copy(preset = "Perso", bands = b))
    }
    fun setBass(v: Int) = repo.updateSound(sound.value.copy(bass = v))
    fun setSurround(v: Int) = repo.updateSound(sound.value.copy(surround = v))
    fun setBoost(v: Int) = repo.updateSound(sound.value.copy(boost = v))
    fun resetSound() = repo.updateSound(SoundState(bands = List(eqInfo.value.bands) { 0f }))

    // ---- Player ----
    private var ctrl: MediaController? = null
    private val _player = MutableStateFlow(PlayerUi())
    val player: StateFlow<PlayerUi> = _player
    val sleep = PlaybackService.sleepRemaining

    init {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        f.addListener({
            runCatching { f.get() }.getOrNull()?.let { c ->
                ctrl = c
                c.addListener(object : Player.Listener {
                    override fun onEvents(p: Player, events: Player.Events) = sync()
                })
                sync()
            }
        }, ContextCompat.getMainExecutor(app))
        scope.launch {
            while (true) {
                delay(400)
                val c = ctrl ?: continue
                if (c.isPlaying) _player.update { it.copy(positionMs = c.currentPosition.coerceAtLeast(0)) }
            }
        }
        rescan()
        scope.launch(Dispatchers.IO) { repo.refreshAll() }
    }

    private fun sync() {
        val c = ctrl ?: return
        val item = c.currentMediaItem
        val dur = if (c.duration == C.TIME_UNSET) 0 else c.duration
        _player.value = PlayerUi(
            track = item?.toTrack(),
            isPlaying = c.isPlaying,
            buffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = if (dur > 0) dur else item?.toTrack()?.durationMs ?: 0,
            speed = c.playbackParameters.speed,
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            queue = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toTrack() },
            index = c.currentMediaItemIndex,
        )
    }

    fun rescan() {
        scope.launch {
            scanning.value = true
            scanned.value = repo.scan()
            scanning.value = false
        }
    }

    fun importFiles(uris: List<Uri>) = scope.launch { repo.importFiles(uris) }

    // ---- Playback actions ----
    private fun resumePos(t: Track): Long {
        val m = metas.value[t.id] ?: return 0
        val long = t.kind == Kind.PODCAST || t.durationMs > 10 * 60_000
        return if (long && !m.completed && m.positionMs > 5_000) m.positionMs else 0
    }

    fun play(list: List<Track>, index: Int, shuffle: Boolean = false) {
        val c = ctrl ?: return
        if (list.isEmpty()) return
        val start = index.coerceIn(0, list.lastIndex)
        c.shuffleModeEnabled = shuffle
        c.setMediaItems(list.map { it.toMediaItem() }, start, resumePos(list[start]))
        c.prepare(); c.play()
    }

    /** Shuffled playback that skips tracks you marked as disliked. */
    fun shuffleAll(list: List<Track>) {
        val ok = list.filter { metas.value[it.id]?.disliked != true }
        if (ok.isNotEmpty()) play(ok, ok.indices.random(), shuffle = true)
    }

    fun playItem(i: Int) { ctrl?.seekToDefaultPosition(i); ctrl?.play() }
    fun togglePlay() { ctrl?.let { if (it.isPlaying) it.pause() else { if (it.playbackState == Player.STATE_IDLE) it.prepare(); it.play() } } }
    fun next() { ctrl?.seekToNextMediaItem() }
    fun prev() { ctrl?.let { if (it.currentPosition > 3000 || !it.hasPreviousMediaItem()) it.seekTo(0) else it.seekToPreviousMediaItem() } }
    fun seekTo(ms: Long) { ctrl?.seekTo(ms); _player.update { it.copy(positionMs = ms) } }
    fun skip(ms: Long) { ctrl?.let { seekTo((it.currentPosition + ms).coerceIn(0, if (it.duration > 0) it.duration else Long.MAX_VALUE)) } }
    fun setSpeed(s: Float) { ctrl?.setPlaybackSpeed(s) }
    fun toggleShuffle() { ctrl?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        ctrl?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }
    fun enqueue(t: Track) {
        val c = ctrl
        if (c == null || c.mediaItemCount == 0) play(listOf(t), 0) else { c.addMediaItem(t.toMediaItem()); message.tryEmit("Ajouté à la file") }
    }
    fun playNext(t: Track) {
        val c = ctrl
        if (c == null || c.mediaItemCount == 0) play(listOf(t), 0) else { c.addMediaItem(c.currentMediaItemIndex + 1, t.toMediaItem()); message.tryEmit("Lecture ensuite") }
    }
    fun removeFromQueue(i: Int) { ctrl?.removeMediaItem(i) }
    fun setSleep(minutes: Int) { PlaybackService.instance?.setSleep(minutes) }

    fun resumeLast() {
        val t = history.value.firstOrNull() ?: return
        play(listOf(t), 0)
    }

    // ---- Favorites / dislikes ----
    fun toggleFavorite(t: Track) = scope.launch {
        repo.ensureMeta(t)
        val fav = metas.value[t.id]?.favorite == true
        dao.setFav(t.id, !fav)
        if (!fav) dao.setDisliked(t.id, false)
    }
    fun toggleDislike(t: Track) = scope.launch {
        repo.ensureMeta(t)
        val d = metas.value[t.id]?.disliked == true
        dao.setDisliked(t.id, !d)
        if (!d) dao.setFav(t.id, false)
    }
    fun clearHistory() = scope.launch { dao.clearHistory() }

    // ---- Playlists ----
    fun createPlaylist(name: String, then: Track? = null) = scope.launch {
        val id = dao.insertPlaylist(Playlist(name = name.trim().ifBlank { "Playlist" }))
        if (then != null) addToPlaylist(id, then)
    }
    fun addToPlaylist(id: Long, t: Track) = scope.launch {
        repo.ensureMeta(t)
        dao.addEntry(PlaylistEntry(id, t.id, dao.nextPos(id)))
        message.tryEmit("Ajouté à la playlist")
    }
    fun removeFromPlaylist(id: Long, t: Track) = scope.launch { dao.removeEntry(id, t.id) }
    fun deletePlaylist(id: Long) = scope.launch { dao.clearPlaylist(id); dao.deletePlaylist(id) }
    fun playlistTracks(id: Long): Flow<List<Track>> = dao.playlistTracks(id).map { l -> l.map { it.toTrack() } }

    // ---- Podcasts ----
    fun search(q: String) = scope.launch {
        if (q.isBlank()) return@launch
        searching.value = true; searchError.value = null
        try {
            if (q.trim().startsWith("http")) {
                val ok = repo.refreshFeed(q.trim(), subscribe = true)
                if (!ok) searchError.value = "Flux RSS introuvable ou invalide" else message.tryEmit("Podcast ajouté")
            } else {
                searchResults.value = repo.searchPodcasts(q)
                if (searchResults.value.isEmpty()) searchError.value = "Aucun résultat"
            }
        } catch (e: Exception) { searchError.value = "Pas de connexion ou service indisponible" }
        searching.value = false
    }
    fun clearSearch() { searchResults.value = emptyList(); searchError.value = null }
    fun subscribe(p: Podcast) = scope.launch {
        dao.upsertPodcast(p.copy(subscribed = true))
        repo.refreshFeed(p.feedUrl, subscribe = true, hint = p)
        message.tryEmit("Abonné à ${p.title}")
    }
    fun unsubscribe(feedUrl: String) = scope.launch { repo.unsubscribe(feedUrl) }
    fun openPodcast(p: Podcast) = scope.launch {
        if (dao.podcast(p.feedUrl) == null) dao.upsertPodcast(p)
        refreshing.value = true
        val ok = repo.refreshFeed(p.feedUrl, hint = p)
        refreshing.value = false
        if (!ok) message.tryEmit("Impossible d'actualiser le flux")
    }
    fun podcast(feedUrl: String) = dao.podcastFlow(feedUrl)
    fun episodes(feedUrl: String) = dao.episodes(feedUrl)
    fun playEpisodes(list: List<Episode>, index: Int) = play(list.map { it.toTrack() }, index)
    fun download(ep: Episode) = scope.launch {
        downloading.update { it + ep.id }
        val ok = repo.download(ep)
        downloading.update { it - ep.id }
        message.tryEmit(if (ok) "Téléchargé" else "Échec du téléchargement")
    }
    fun deleteDownload(ep: Episode) = scope.launch { repo.deleteDownload(ep) }

    override fun onCleared() { ctrl?.release(); super.onCleared() }
}
