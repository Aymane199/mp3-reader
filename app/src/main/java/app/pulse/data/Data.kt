package app.pulse.data

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

enum class Kind { MUSIC, PODCAST }

/** A playable thing, from the device library, an imported file, or a podcast episode. */
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val uri: String,
    val artUri: String?,
    val durationMs: Long,
    val kind: Kind,
    val addedAt: Long = 0,
    val folder: String = "",
)

/** Per-item state: favorite, dislike, resume position, play stats. Holds a snapshot of the track. */
@Entity(tableName = "meta")
data class Meta(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val uri: String,
    val artUri: String?,
    val durationMs: Long,
    val kind: String,
    val favorite: Boolean = false,
    val disliked: Boolean = false,
    val positionMs: Long = 0,
    val playCount: Int = 0,
    val lastPlayed: Long = 0,
    val completed: Boolean = false,
    val imported: Boolean = false,
    val addedAt: Long = 0,
)

fun Meta.toTrack() = Track(
    id, title, artist, album, uri,
    // legacy rows stored the broken "albumart" URI: use the file itself so the real cover is extracted
    if (artUri == null || artUri.contains("/albumart/")) (if (uri.startsWith("content") || uri.startsWith("file")) uri else null) else artUri,
    durationMs, Kind.valueOf(kind), addedAt,
)
fun Track.toMeta(imported: Boolean = false) =
    Meta(id, title, artist, album, uri, artUri, durationMs, kind.name, imported = imported, addedAt = addedAt)

@Entity(tableName = "listen_log")
data class LogRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaId: String,
    val ts: Long,
    val ms: Long,
    val kind: String,
    val title: String,
    val artist: String,
)

@Entity(tableName = "podcast")
data class Podcast(
    @PrimaryKey val feedUrl: String,
    val title: String,
    val author: String,
    val artUrl: String?,
    val description: String,
    val subscribed: Boolean = false,
)

@Entity(tableName = "episode", indices = [Index("feedUrl")])
data class Episode(
    @PrimaryKey val id: String,
    val feedUrl: String,
    val podcastTitle: String,
    val artUrl: String?,
    val title: String,
    val audioUrl: String,
    val pubDate: Long,
    val durationMs: Long,
    val description: String,
    val localPath: String? = null,
)

fun Episode.toTrack() = Track(
    id = id, title = title, artist = podcastTitle, album = podcastTitle,
    uri = localPath?.let { java.io.File(it).toUri().toString() } ?: audioUrl,
    artUri = artUrl, durationMs = durationMs, kind = Kind.PODCAST, addedAt = pubDate,
)

@Entity(tableName = "playlist")
data class Playlist(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(tableName = "playlist_entry", primaryKeys = ["playlistId", "mediaId"])
data class PlaylistEntry(val playlistId: Long, val mediaId: String, val position: Int)

data class PlCount(val playlistId: Long, val c: Int)

@Dao
interface PulseDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertMeta(m: Meta)
    @Query("SELECT * FROM meta") fun allMeta(): Flow<List<Meta>>
    @Query("SELECT * FROM meta WHERE id = :id") suspend fun meta(id: String): Meta?
    @Query("UPDATE meta SET favorite = :v WHERE id = :id") suspend fun setFav(id: String, v: Boolean)
    @Query("UPDATE meta SET disliked = :v WHERE id = :id") suspend fun setDisliked(id: String, v: Boolean)
    @Query("UPDATE meta SET positionMs = :p WHERE id = :id") suspend fun setPos(id: String, p: Long)
    @Query("UPDATE meta SET playCount = playCount + 1, lastPlayed = :t, completed = 0 WHERE id = :id")
    suspend fun markPlayed(id: String, t: Long)
    @Query("UPDATE meta SET completed = :c WHERE id = :id") suspend fun setCompleted(id: String, c: Boolean)
    @Query("UPDATE meta SET uri = :uri WHERE id = :id") suspend fun setUri(id: String, uri: String)
    @Query("UPDATE meta SET lastPlayed = 0") suspend fun clearHistory()

    @Insert suspend fun insertLog(l: LogRow): Long
    @Query("UPDATE listen_log SET ms = ms + :d WHERE id = :id") suspend fun addLog(id: Long, d: Long)
    @Query("SELECT * FROM listen_log WHERE ts >= :since AND ms > 0") fun logs(since: Long): Flow<List<LogRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertPodcast(p: Podcast)
    @Query("SELECT * FROM podcast WHERE subscribed = 1 ORDER BY title COLLATE NOCASE") fun subscriptions(): Flow<List<Podcast>>
    @Query("SELECT * FROM podcast WHERE subscribed = 1") suspend fun subscriptionsOnce(): List<Podcast>
    @Query("SELECT * FROM podcast WHERE feedUrl = :u") suspend fun podcast(u: String): Podcast?
    @Query("SELECT * FROM podcast WHERE feedUrl = :u") fun podcastFlow(u: String): Flow<Podcast?>
    @Query("UPDATE podcast SET subscribed = :s WHERE feedUrl = :u") suspend fun setSubscribed(u: String, s: Boolean)

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertEpisodes(e: List<Episode>)
    @Query("SELECT * FROM episode WHERE feedUrl = :u ORDER BY pubDate DESC") fun episodes(u: String): Flow<List<Episode>>
    @Query(
        "SELECT * FROM episode WHERE feedUrl IN (SELECT feedUrl FROM podcast WHERE subscribed = 1) " +
            "ORDER BY pubDate DESC LIMIT 30"
    )
    fun latestEpisodes(): Flow<List<Episode>>
    @Query("UPDATE episode SET localPath = :p WHERE id = :id") suspend fun setLocal(id: String, p: String?)
    @Query("SELECT * FROM episode WHERE id = :id") suspend fun episode(id: String): Episode?

    @Insert suspend fun insertPlaylist(p: Playlist): Long
    @Query("SELECT * FROM playlist ORDER BY name COLLATE NOCASE") fun playlists(): Flow<List<Playlist>>
    @Query("DELETE FROM playlist WHERE id = :id") suspend fun deletePlaylist(id: Long)
    @Query("DELETE FROM playlist_entry WHERE playlistId = :id") suspend fun clearPlaylist(id: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addEntry(e: PlaylistEntry)
    @Query("DELETE FROM playlist_entry WHERE playlistId = :p AND mediaId = :m") suspend fun removeEntry(p: Long, m: String)
    @Query("SELECT COALESCE(MAX(position), 0) + 1 FROM playlist_entry WHERE playlistId = :p") suspend fun nextPos(p: Long): Int
    @Query(
        "SELECT m.* FROM meta m JOIN playlist_entry e ON m.id = e.mediaId " +
            "WHERE e.playlistId = :p ORDER BY e.position"
    )
    fun playlistTracks(p: Long): Flow<List<Meta>>
    @Query("SELECT playlistId, COUNT(*) AS c FROM playlist_entry GROUP BY playlistId") fun playlistCounts(): Flow<List<PlCount>>
}

@Database(
    entities = [Meta::class, LogRow::class, Podcast::class, Episode::class, Playlist::class, PlaylistEntry::class],
    version = 1, exportSchema = false,
)
abstract class AppDb : RoomDatabase() { abstract fun dao(): PulseDao }

// ---- MediaItem <-> Track ----

fun Track.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putString("kind", kind.name)
        putLong("dur", durationMs)
        putString("uri", uri)
    }
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(artUri?.toUri())
                .setExtras(extras)
                .build()
        )
        .build()
}

fun MediaItem.toTrack(): Track {
    val md = mediaMetadata
    val ex = md.extras
    return Track(
        id = mediaId,
        title = md.title?.toString() ?: "",
        artist = md.artist?.toString() ?: "",
        album = md.albumTitle?.toString() ?: "",
        uri = ex?.getString("uri") ?: localConfiguration?.uri?.toString() ?: "",
        artUri = md.artworkUri?.toString(),
        durationMs = ex?.getLong("dur") ?: 0L,
        kind = ex?.getString("kind")?.let { runCatching { Kind.valueOf(it) }.getOrNull() } ?: Kind.MUSIC,
    )
}
