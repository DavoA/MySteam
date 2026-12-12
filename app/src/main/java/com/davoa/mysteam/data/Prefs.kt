package com.davoa.mysteam.data

import android.content.Context
import com.davoa.mysteam.ui.theme.AppThemeId
import com.davoa.mysteam.ui.theme.CustomColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A price alert: notify when the game costs [maxCents] or less. */
data class Watch(val appId: Int, val name: String, val maxCents: Int, val label: String)

/** The user's PC, used for the "will it run" check. */
data class PcSpec(val cpu: String, val gpu: String, val ramGb: Int)

/** One line in the home-screen widget. */
data class WidgetDeal(val name: String, val discount: Int, val price: String)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("mysteam", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(AppThemeId.from(sp.getString("theme", null)))
    val theme: StateFlow<AppThemeId> = _theme

    private val _custom = MutableStateFlow(
        CustomColors(
            dark = sp.getBoolean("c_dark", CustomColors.DEFAULT.dark),
            bg = sp.getLong("c_bg", CustomColors.DEFAULT.bg),
            primary = sp.getLong("c_primary", CustomColors.DEFAULT.primary),
            accent = sp.getLong("c_accent", CustomColors.DEFAULT.accent),
        ),
    )
    val custom: StateFlow<CustomColors> = _custom

    private val _region = MutableStateFlow(sp.getString("region", "am") ?: "am")
    val region: StateFlow<String> = _region

    private val _language = MutableStateFlow(sp.getString("lang", "russian") ?: "russian")
    val language: StateFlow<String> = _language

    private val _steamId = MutableStateFlow(sp.getString("steamId", null))
    val steamId: StateFlow<String?> = _steamId

    private val _apiKey = MutableStateFlow(sp.getString("apiKey", "") ?: "")
    val apiKey: StateFlow<String> = _apiKey

    private val _notify = MutableStateFlow(sp.getBoolean("notify", false))
    val notify: StateFlow<Boolean> = _notify

    private val _watches = MutableStateFlow(loadWatches())
    val watches: StateFlow<List<Watch>> = _watches

    private val _pc = MutableStateFlow(
        PcSpec(
            cpu = sp.getString("pc_cpu", "Ryzen 7 9800X3D") ?: "",
            gpu = sp.getString("pc_gpu", "RTX 5070") ?: "",
            ramGb = sp.getInt("pc_ram", 32),
        ),
    )
    val pc: StateFlow<PcSpec> = _pc

    private val _pickList = MutableStateFlow(
        (sp.getStringSet("pick_list", emptySet()) ?: emptySet()).mapNotNull { it.toIntOrNull() }.toSet(),
    )
    /** Games the user put into the "what to play" roulette by hand. */
    val pickList: StateFlow<Set<Int>> = _pickList

    fun setPickList(value: Set<Int>) {
        _pickList.value = value
        sp.edit().putStringSet("pick_list", value.map { it.toString() }.toSet()).apply()
    }

    fun setTheme(value: AppThemeId) {
        _theme.value = value
        sp.edit().putString("theme", value.key).apply()
    }

    fun setCustom(value: CustomColors) {
        _custom.value = value
        sp.edit()
            .putBoolean("c_dark", value.dark)
            .putLong("c_bg", value.bg)
            .putLong("c_primary", value.primary)
            .putLong("c_accent", value.accent)
            .apply()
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

    fun setNotify(value: Boolean) {
        _notify.value = value
        sp.edit().putBoolean("notify", value).apply()
    }

    fun setPc(value: PcSpec) {
        _pc.value = value
        sp.edit()
            .putString("pc_cpu", value.cpu)
            .putString("pc_gpu", value.gpu)
            .putInt("pc_ram", value.ramGb)
            .apply()
    }

    // ------------------------------------------------------------ price alerts

    fun setWatch(w: Watch) {
        saveWatches(_watches.value.filter { it.appId != w.appId } + w)
    }

    fun removeWatch(appId: Int) {
        saveWatches(_watches.value.filter { it.appId != appId })
    }

    fun watchFor(appId: Int): Watch? = _watches.value.firstOrNull { it.appId == appId }

    private fun saveWatches(list: List<Watch>) {
        _watches.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("appId", it.appId)
                    .put("name", it.name)
                    .put("maxCents", it.maxCents)
                    .put("label", it.label),
            )
        }
        sp.edit().putString("watches", arr.toString()).apply()
    }

    private fun loadWatches(): List<Watch> = runCatching {
        JSONArray(sp.getString("watches", "[]") ?: "[]").objects().map {
            Watch(it.optInt("appId"), it.optString("name"), it.optInt("maxCents"), it.optString("label"))
        }
    }.getOrDefault(emptyList())

    // ---------------------------------------------- what we already notified

    fun intMap(key: String): Map<Int, Int> = runCatching {
        val o = JSONObject(sp.getString(key, "{}") ?: "{}")
        o.keys().asSequence().associate { it.toInt() to o.optInt(it) }
    }.getOrDefault(emptyMap())

    fun setIntMap(key: String, map: Map<Int, Int>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k.toString(), v) }
        sp.edit().putString(key, o.toString()).apply()
    }

    // ------------------------------------------------------------- widget data

    fun widgetDeals(): List<WidgetDeal> = runCatching {
        JSONArray(sp.getString("widget_deals", "[]") ?: "[]").objects().map {
            WidgetDeal(it.optString("name"), it.optInt("discount"), it.optString("price"))
        }
    }.getOrDefault(emptyList())

    fun setWidgetDeals(list: List<WidgetDeal>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("name", it.name).put("discount", it.discount).put("price", it.price)) }
        sp.edit().putString("widget_deals", arr.toString()).putLong("widget_time", System.currentTimeMillis()).apply()
    }

    fun widgetTime(): Long = sp.getLong("widget_time", 0L)

    fun widgetText(key: String): String = sp.getString("wt_$key", "") ?: ""

    fun setWidgetText(key: String, value: String) {
        sp.edit().putString("wt_$key", value).apply()
    }

    private val _notifyNews = MutableStateFlow(sp.getBoolean("notify_news", false))
    val notifyNews: StateFlow<Boolean> = _notifyNews

    fun setNotifyNews(value: Boolean) {
        _notifyNews.value = value
        sp.edit().putBoolean("notify_news", value).apply()
    }
}
