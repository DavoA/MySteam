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

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        val app = context.applicationContext
        prefs = Prefs(app)
        api = SteamApi(app, prefs)
    }
}
