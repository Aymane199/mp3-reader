package app.pulse

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.pulse.data.Kind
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
        player = ExoPlayer.Builder(this)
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
        session = MediaSession.Builder(this, player).setSessionActivity(open).build()
        player.addListener(listener)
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

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                player.pauseAtEndOfMediaItems = false
                if (sleepRemaining.value == -1L) sleepRemaining.value = 0
            }
        }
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
        scope.cancel()
        session?.run { player.release(); release() }
        session = null
        sleepRemaining.value = 0
        super.onDestroy()
    }
}
