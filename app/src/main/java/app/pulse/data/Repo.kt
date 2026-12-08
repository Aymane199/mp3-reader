package app.pulse.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.room.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class Repo(private val ctx: Context) {
    val db: AppDb = Room.databaseBuilder(ctx, AppDb::class.java, "pulse.db").fallbackToDestructiveMigration().build()
    val dao: PulseDao = db.dao()
    val prefs = ctx.getSharedPreferences("pulse", Context.MODE_PRIVATE)
    val sound = kotlinx.coroutines.flow.MutableStateFlow(prefs.loadSound())
    val eqInfo = kotlinx.coroutines.flow.MutableStateFlow(EqInfo())
    fun updateSound(s: SoundState) { sound.value = s; prefs.saveSound(s) }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).followRedirects(true).build()

    private fun req(url: String) = Request.Builder().url(url).header("User-Agent", "Pulse/1.0").build()

    // ---- Local library ----
    suspend fun scan(): List<Track> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Track>()
        val proj = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.IS_PODCAST,
        )
        val sel = "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND ${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 " +
            "AND ${MediaStore.Audio.Media.IS_ALARM} = 0 AND ${MediaStore.Audio.Media.DURATION} >= 10000"
        try {
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, sel, null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE"
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iT = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iA = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAl = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iAlId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val iD = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iAdd = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val iPod = c.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_PODCAST)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val artist = c.getString(iA)?.takeIf { it != "<unknown>" } ?: "Artiste inconnu"
                    val album = c.getString(iAl) ?: "Album inconnu"
                    val path = c.getString(iData) ?: ""
                    out.add(
                        Track(
                            id = "l:$id", title = c.getString(iT) ?: "Sans titre", artist = artist, album = album,
                            uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                            artUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                            durationMs = c.getLong(iD),
                            kind = if (c.getInt(iPod) != 0) Kind.PODCAST else Kind.MUSIC,
                            addedAt = c.getLong(iAdd) * 1000,
                            folder = path.substringBeforeLast('/', "").substringAfterLast('/'),
                        )
                    )
                }
            }
        } catch (_: SecurityException) { }
        out
    }

    suspend fun ensureMeta(t: Track) = dao.insertMeta(t.toMeta())

    suspend fun importFiles(uris: List<Uri>) = withContext(Dispatchers.IO) {
        for (u in uris) {
            try { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(ctx, u)
                val name = u.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Fichier"
                val t = Track(
                    id = "f:" + Feed.md5(u.toString()),
                    title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.ifBlank { null } ?: name,
                    artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Artiste inconnu",
                    album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: "Importés",
                    uri = u.toString(), artUri = u.toString(),
                    durationMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
                    kind = Kind.MUSIC, addedAt = System.currentTimeMillis(), folder = "Importés",
                )
                dao.insertMeta(t.toMeta(imported = true))
            } catch (_: Exception) {
            } finally { try { r.release() } catch (_: Exception) {} }
        }
    }

    // ---- Podcasts ----
    suspend fun searchPodcasts(q: String): List<Podcast> = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/search?media=podcast&limit=25&term=" + URLEncoder.encode(q, "UTF-8")
        http.newCall(req(url)).execute().use { r -> if (!r.isSuccessful) error("HTTP ${r.code}"); Feed.parseSearch(r.body!!.string()) }
    }

    /** Fetches a feed and stores podcast + new episodes. Returns false on network/parse failure. */
    suspend fun refreshFeed(feedUrl: String, subscribe: Boolean? = null, hint: Podcast? = null): Boolean = withContext(Dispatchers.IO) {
        try {
            val (pod, eps) = http.newCall(req(feedUrl)).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                Feed.parse(feedUrl, r.body!!.byteStream())
            }
            val old = dao.podcast(feedUrl)
            val sub = subscribe ?: old?.subscribed ?: false
            dao.upsertPodcast(
                pod.copy(
                    subscribed = sub,
                    title = if (pod.title == feedUrl) hint?.title ?: pod.title else pod.title,
                    author = pod.author.ifBlank { hint?.author ?: "" },
                    artUrl = pod.artUrl ?: hint?.artUrl,
                )
            )
            dao.insertEpisodes(eps.map { it.copy(artUrl = it.artUrl ?: hint?.artUrl) })
            true
        } catch (_: Exception) { false }
    }

    suspend fun refreshAll() {
        val subs = dao.subscriptionsOnce()
        for (p in subs) refreshFeed(p.feedUrl)
    }

    suspend fun unsubscribe(feedUrl: String) = dao.setSubscribed(feedUrl, false)

    fun episodeFile(id: String) = File(ctx.filesDir, "episodes/${id.removePrefix("e:")}.audio")

    suspend fun download(ep: Episode): Boolean = withContext(Dispatchers.IO) {
        try {
            val f = episodeFile(ep.id); f.parentFile?.mkdirs()
            val tmp = File(f.path + ".part")
            http.newCall(req(ep.audioUrl)).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                r.body!!.byteStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            }
            tmp.renameTo(f)
            dao.setLocal(ep.id, f.absolutePath)
            dao.setUri(ep.id, f.toUri().toString())
            true
        } catch (_: Exception) { false }
    }

    suspend fun deleteDownload(ep: Episode) = withContext(Dispatchers.IO) {
        episodeFile(ep.id).delete(); dao.setLocal(ep.id, null); dao.setUri(ep.id, ep.audioUrl)
    }
}
