package com.davoa.mysteam.data

import android.content.Context
import com.davoa.mysteam.ui.theme.AppThemeId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("mysteam", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(AppThemeId.from(sp.getString("theme", null)))
    val theme: StateFlow<AppThemeId> = _theme

    private val _region = MutableStateFlow(sp.getString("region", "am") ?: "am")
    val region: StateFlow<String> = _region

    private val _language = MutableStateFlow(sp.getString("lang", "russian") ?: "russian")
    val language: StateFlow<String> = _language

    private val _steamId = MutableStateFlow(sp.getString("steamId", null))
    val steamId: StateFlow<String?> = _steamId

    private val _apiKey = MutableStateFlow(sp.getString("apiKey", "") ?: "")
    val apiKey: StateFlow<String> = _apiKey

    fun setTheme(value: AppThemeId) {
        _theme.value = value
        sp.edit().putString("theme", value.key).apply()
    }

    fun setRegion(value: String) {
        _region.value = value
        sp.edit().putString("region", value).apply()
    }

    fun setLanguage(value: String) {
        _language.value = value
        sp.edit().putString("lang", value).apply()
    }

    fun setSteamId(value: String?) {
        _steamId.value = value
        sp.edit().putString("steamId", value).apply()
    }

    fun setApiKey(value: String) {
        _apiKey.value = value
        sp.edit().putString("apiKey", value).apply()
    }
}
