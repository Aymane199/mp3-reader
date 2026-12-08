package app.pulse

import android.app.Application
import app.pulse.data.Repo

class PulseApp : Application() {
    lateinit var repo: Repo
        private set

    override fun onCreate() {
        super.onCreate()
        repo = Repo(this)
    }
}
