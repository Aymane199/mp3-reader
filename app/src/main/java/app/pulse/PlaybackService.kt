package app.pulse

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.pulse.data.ArtBitmapLoader
import app.pulse.data.EqInfo
import app.pulse.data.Kind
import app.pulse.data.Presets
import app.pulse.data.SoundState
import app.pulse.data.LogRow
import app.pulse.data.toTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.collect

/**
 * Foreground media service: owns the ExoPlayer, exposes a MediaSession (which gives us the
 * system notification, lock-screen controls and Bluetooth/headset buttons), and records
 * listening history, resume positions and per-kind playback speed.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    companion object {
        /** Remaining sleep-timer time in ms. 0 = off, -1 = stop at end of current item. */
        val sleepRemaining = MutableStateFlow(0L)
        @Volatile var instance: PlaybackService? = null
    }

    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repo by lazy { (application as PulseApp).repo }
    private var currentId: String? = null
    private var currentKind = Kind.MUSIC
    private var logId = 0L
    private var lastTick = 0L
    private var sleepJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Float output keeps 24-bit/FLAC sources at full precision; decoder fallback avoids silent failures.
        val renderers = DefaultRenderersFactory(this)
            .setEnableAudioFloatOutput(true)
            .setEnableDecoderFallback(true)
        player = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .build()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).setBitmapLoader(ArtBitmapLoader(this)).build()
        player.addListener(listener)
        attachEffects(player.audioSessionId)
        scope.launch { repo.sound.collect { applySound(it) } }
        scope.launch { while (true) { delay(5000); flush() } }
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val prev = currentId
            scope.launch {
                if (prev != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    repo.dao.setCompleted(prev, true); repo.dao.setPos(prev, 0)
                }
                if (mediaItem == null) { currentId = null; return@launch }
                val t = mediaItem.toTrack()
                currentId = t.id; currentKind = t.kind
                repo.ensureMeta(t)
                repo.dao.markPlayed(t.id, System.currentTimeMillis())
                logId = repo.dao.insertLog(LogRow(mediaId = t.id, ts = System.currentTimeMillis(), ms = 0, kind = t.kind.name, title = t.title, artist = t.artist))
                lastTick = SystemClock.elapsedRealtime()
                val speed = repo.prefs.getFloat("speed_" + t.kind.name, 1f)
                if (player.playbackParameters.speed != speed) player.playbackParameters = PlaybackParameters(speed)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) lastTick = SystemClock.elapsedRealtime() else scope.launch { flush(playing = true) }
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED) currentId?.let { id -> scope.launch { repo.dao.setCompleted(id, true); repo.dao.setPos(id, 0) } }
        }

        override fun onPlaybackParametersChanged(p: PlaybackParameters) {
            repo.prefs.edit().putFloat("speed_" + currentKind.name, p.speed).apply()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) = attachEffects(audioSessionId)

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                player.pauseAtEndOfMediaItems = false
                if (sleepRemaining.value == -1L) sleepRemaining.value = 0
            }
        }
    }

    // ---- Sound engine (equalizer, bass, surround, loudness) ----
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var loud: LoudnessEnhancer? = null

    private fun releaseEffects() {
        listOf<android.media.audiofx.AudioEffect?>(eq, bass, virt, loud).forEach { runCatching { it?.release() } }
        eq = null; bass = null; virt = null; loud = null
    }

    private fun attachEffects(session: Int) {
        releaseEffects()
        if (session == C.AUDIO_SESSION_ID_UNSET || session == 0) return
        eq = runCatching { Equalizer(0, session) }.getOrNull()
        bass = runCatching { BassBoost(0, session) }.getOrNull()
        virt = runCatching { Virtualizer(0, session) }.getOrNull()
        loud = runCatching { LoudnessEnhancer(session) }.getOrNull()
        eq?.let { e ->
            val n = e.numberOfBands.toInt(); val r = e.bandLevelRange
            repo.eqInfo.value = EqInfo(true, n, (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 }, r[0] / 100f, r[1] / 100f)
        }
        applySound(repo.sound.value)
    }

    private fun applySound(s: SoundState) {
        eq?.let { e ->
            runCatching {
                val n = e.numberOfBands.toInt(); val r = e.bandLevelRange
                val bands = Presets.resample(s.bands, n)
                for (b in 0 until n) e.setBandLevel(b.toShort(), (bands[b] * 100).toInt().coerceIn(r[0].toInt(), r[1].toInt()).toShort())
                e.enabled = s.enabled
            }
        }
        bass?.let { b -> runCatching { b.enabled = s.enabled && s.bass > 0; if (b.strengthSupported) b.setStrength((s.bass * 10).toShort()) } }
        virt?.let { v -> runCatching { v.enabled = s.enabled && s.surround > 0; if (v.strengthSupported) v.setStrength((s.surround * 10).toShort()) } }
        loud?.let { l -> runCatching { l.setTargetGain(s.boost * 8); l.enabled = s.enabled && s.boost > 0 } }
    }

    /** Persist position and accumulate listened time. */
    private suspend fun flush(playing: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        val id = currentId
        if (id != null && player.mediaItemCount > 0) {
            if (player.isPlaying || playing) {
                val delta = (now - lastTick).coerceIn(0, 20_000)
                if (delta > 0 && logId != 0L) repo.dao.addLog(logId, delta)
            }
            if (player.playbackState != Player.STATE_ENDED) repo.dao.setPos(id, player.currentPosition)
        }
        lastTick = now
    }

    /** minutes > 0 = timer, -1 = end of current item, 0 = cancel. */
    fun setSleep(minutes: Int) {
        sleepJob?.cancel()
        player.volume = 1f
        player.pauseAtEndOfMediaItems = false
        when {
            minutes == 0 -> sleepRemaining.value = 0
            minutes < 0 -> { player.pauseAtEndOfMediaItems = true; sleepRemaining.value = -1 }
            else -> sleepJob = scope.launch {
                var left = minutes * 60_000L
                while (left > 0) {
                    sleepRemaining.value = left
                    if (left < 10_000) player.volume = left / 10_000f
                    delay(1000); left -= 1000
                }
                player.pause(); player.volume = 1f; sleepRemaining.value = 0
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        instance = null
        currentId?.let { id -> runBlocking(Dispatchers.IO) { repo.dao.setPos(id, player.currentPosition) } }
        releaseEffects()
        scope.cancel()
        session?.run { player.release(); release() }
        session = null
        sleepRemaining.value = 0
        super.onDestroy()
    }
}
