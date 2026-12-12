package com.davoa.mysteam

import android.content.Context
import com.davoa.mysteam.data.Prefs
import com.davoa.mysteam.data.SteamApi

/** Tiny service locator: one Prefs and one SteamApi for the whole app. */
object Graph {
    lateinit var prefs: Prefs
        private set
    lateinit var api: SteamApi
        private set
    lateinit var local: com.davoa.mysteam.data.LocalStore
        private set
    lateinit var epic: com.davoa.mysteam.data.EpicApi
        private set

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        val app = context.applicationContext
        com.davoa.mysteam.data.AppLog.init(app)
        prefs = Prefs(app)
        local = com.davoa.mysteam.data.LocalStore(app)
        api = SteamApi(app, prefs)
        epic = com.davoa.mysteam.data.EpicApi(app, prefs)
    }
}
