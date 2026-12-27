package fr.gos.companion

import android.app.Application
import android.content.Context
import androidx.core.content.edit

class CompanionApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Link.start(this)
        Backdrop.start(this)
    }
}

/** Keeps the paired computer, in the private folder of the application, which is left out of the backups. */
class PcStore(context: Context) {
    private val values = context.getSharedPreferences("pc", Context.MODE_PRIVATE)

    fun read(): Pc? {
        val token = values.getString("token", null) ?: return null
        return Pc(values.getString("host", "")!!, values.getInt("port", 0), values.getString("fingerprint", "")!!, values.getString("name", "PC")!!, token)
    }

    fun write(pc: Pc?) = values.edit {
        clear()
        if (pc != null) {
            putString("host", pc.host).putInt("port", pc.port).putString("fingerprint", pc.fingerprint).putString("name", pc.name).putString("token", pc.token)
        }
    }
}
