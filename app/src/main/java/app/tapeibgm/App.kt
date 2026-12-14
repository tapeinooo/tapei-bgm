package app.tapeibgm

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Engine.attach(this)
    }
}
