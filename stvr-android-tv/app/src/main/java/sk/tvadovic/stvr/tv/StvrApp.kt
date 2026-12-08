package sk.tvadovic.stvr.tv

import android.app.Application

/** Načíta uložené zoznamy hneď pri štarte (aj keď sa prehrávač otvorí priamo z domovskej obrazovky TV). */
class StvrApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Library.init(this)
        Library.removeExpired(this)
    }
}
