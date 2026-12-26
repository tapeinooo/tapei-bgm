package app.tapeibgm

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        val app = applicationContext
        RefPresets.loader = { app.assets.open("ref_presets.json").bufferedReader().use { it.readText() } }
        Engine.attach(this)
    }
}
