package app.pulse

import android.app.Application
import app.pulse.data.Repo

class PulseApp : Application(), coil.ImageLoaderFactory {
    override fun newImageLoader() = coil.ImageLoader.Builder(this)
        .components { add(app.pulse.data.AudioArtFetcher.Factory(this@PulseApp)) }
        .crossfade(true).build()

    lateinit var repo: Repo
        private set

    override fun onCreate() {
        super.onCreate()
        repo = Repo(this)
    }
}
