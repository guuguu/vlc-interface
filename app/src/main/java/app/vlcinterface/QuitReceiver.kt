package app.vlcinterface

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 2026-12-06 22:42: prj007 (the new app, its own engine, installed beside this one) asks this app to close completely
 * when it starts, so the two never play at once. Only an app signed with the same key may send it (signature
 * permission "app.vlcinterface.permission.QUIT"). Running: closes like Exit; not running (the broadcast started the
 * process just for this): ends at once.
 */
class QuitReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION) return
        App.entered("a quit request from prj007")
        val from = intent.getStringExtra("from") ?: "prj007"
        try { app.vlcinterface.data.ServerLog.log("player", "start", "", "", true, "Closed at the request of $from") } catch (_: Exception) {}
        if (!App.uiStarted && !App.everPlayed && MainActivity.instance == null) { BgStartNote.killSelf(); return }
        android.os.Handler(android.os.Looper.getMainLooper()).post { try { app.vlcinterface.ui.exitApp() } catch (_: Exception) { BgStartNote.killSelf() } }
    }
    companion object { const val ACTION = "app.vlcinterface.QUIT" }
}
