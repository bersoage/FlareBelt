package app.flarebelt

import android.app.Application
import android.content.res.Configuration

/** Beta 124: el idioma tiene que estar listo antes que cualquier pantalla, widget o servicio. */
class FlareApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Lang.init(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Lang.reset()
    }
}
