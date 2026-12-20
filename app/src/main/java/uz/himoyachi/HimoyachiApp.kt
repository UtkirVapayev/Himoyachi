package uz.himoyachi

import android.app.Application
import uz.himoyachi.data.ThreatIntel
import uz.himoyachi.guard.Alerts
import uz.himoyachi.work.NewAppScanWorker

class HimoyachiApp : Application() {

    lateinit var intel: ThreatIntel
        private set

    override fun onCreate() {
        super.onCreate()
        intel = ThreatIntel.load(this)
        Alerts.createChannels(this)
        NewAppScanWorker.schedule(this)
    }
}

val android.content.Context.intel: ThreatIntel
    get() = (applicationContext as HimoyachiApp).intel
