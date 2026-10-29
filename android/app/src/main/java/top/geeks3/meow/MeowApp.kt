package top.geeks3.meow

import android.app.Application
import top.geeks3.meow.data.Store
import top.geeks3.meow.push.Notifier

class MeowApp : Application() {
    companion object {
        lateinit var store: Store
            private set
    }

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        Notifier.createChannels(this)
    }
}
