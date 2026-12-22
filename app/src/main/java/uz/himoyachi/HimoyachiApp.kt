package uz.himoyachi

import android.app.Application
import uz.himoyachi.audit.WifiMonitor
import uz.himoyachi.data.ThreatIntel
import uz.himoyachi.guard.Alerts
import uz.himoyachi.work.FeedUpdateWorker
import uz.himoyachi.work.NewAppScanWorker

class HimoyachiApp : Application() {

    /** Har doim toʻliq tayyor obyekt; yangilanishda butunlay almashtiriladi. */
    @Volatile
    lateinit var intel: ThreatIntel
        private set

    override fun onCreate() {
        super.onCreate()
        uz.himoyachi.ui.ScriptPrefs.init(this)
        intel = ThreatIntel.load(this)
        Alerts.createChannels(this)
        NewAppScanWorker.schedule(this)
        FeedUpdateWorker.schedule(this)
        WifiMonitor.start(this)
    }

    fun reloadIntel() {
        uz.himoyachi.ui.ScriptPrefs.init(this)
        intel = ThreatIntel.load(this)
    }
}

val android.content.Context.intel: ThreatIntel
    get() = (applicationContext as HimoyachiApp).intel
