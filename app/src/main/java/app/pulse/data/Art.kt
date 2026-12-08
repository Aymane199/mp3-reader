package app.pulse.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** Extracts cover art for local audio: MediaStore thumbnail first, then the picture embedded in the file. */
object ArtLoader {
    fun load(ctx: Context, uri: Uri, size: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29 && uri.authority == "media") {
            try { return ctx.contentResolver.loadThumbnail(uri, Size(size, size), null) } catch (_: Exception) {}
        }
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            r.embeddedPicture?.let { decode(it, size) }
        } catch (_: Exception) { null } finally { try { r.release() } catch (_: Exception) {} }
    }

    fun decode(b: ByteArray, size: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var s = 1
        while (o.outWidth / (s * 2) >= size && o.outHeight / (s * 2) >= size) s *= 2
        return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
    }

    /** Branded gradient used when a track has no artwork (notification / lock screen). */
    fun placeholder(size: Int, seed: String): Bitmap {
        val colors = listOf(0xFF7C3AED, 0xFF0891B2, 0xFFDB2777, 0xFF2563EB, 0xFFEA580C, 0xFF16A34A, 0xFF9333EA, 0xFF0D9488)
        val c = colors[(seed.hashCode() and 0x7fffffff) % colors.size].toInt()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), c, 0xFF0B0B14.toInt(), Shader.TileMode.CLAMP) }
        val cv = Canvas(bmp)
        cv.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        val w = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt() }
        val path = android.graphics.Path().apply {
            val s = size * 0.28f; val cx = size * 0.42f; val cy = size * 0.5f
            moveTo(cx, cy - s); lineTo(cx, cy + s); lineTo(cx + s * 1.5f, cy); close()
        }
        cv.drawPath(path, w)
        return bmp
    }
}

/** Coil fetcher so every `content://` / `file://` audio URI shows its real cover. */
class AudioArtFetcher(private val ctx: Context, private val uri: Uri) : Fetcher {
    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val bmp = ArtLoader.load(ctx, uri, 640) ?: return@withContext null
        DrawableResult(android.graphics.drawable.BitmapDrawable(ctx.resources, bmp), false, DataSource.DISK)
    }

    class Factory(private val ctx: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? =
            if (data.scheme == "content" || data.scheme == "file") AudioArtFetcher(ctx, data) else null
    }
}

/** Media3 bitmap loader: notification + lock screen artwork for local files (and a placeholder when none). */
@UnstableApi
class ArtBitmapLoader(private val ctx: Context) : BitmapLoader {
    private val exec = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private val fallback = DataSourceBitmapLoader(ctx)

    override fun supportsMimeType(mimeType: String) = true

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        exec.submit<Bitmap> { ArtLoader.decode(data, 512) ?: ArtLoader.placeholder(512, "x") }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        if (uri.scheme == "content" || uri.scheme == "file") {
            exec.submit<Bitmap> { ArtLoader.load(ctx, uri, 512) ?: ArtLoader.placeholder(512, uri.toString()) }
        } else fallback.loadBitmap(uri)
}
