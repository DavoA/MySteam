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

    // ------------------------------------------------------- discount radar

    private val _radar = MutableStateFlow(sp.getBoolean("radar", false))
    val radar: StateFlow<Boolean> = _radar
    private val _radarMin = MutableStateFlow(sp.getInt("radar_min", 70))
    val radarMin: StateFlow<Int> = _radarMin
    private val _radarTags = MutableStateFlow(
        (sp.getStringSet("radar_tags", setOf("122", "19", "21")) ?: emptySet()).mapNotNull { it.toIntOrNull() }.toSet(),
    )
    val radarTags: StateFlow<Set<Int>> = _radarTags

    fun setRadar(on: Boolean) {
        _radar.value = on
        sp.edit().putBoolean("radar", on).apply()
    }

    fun setRadarMin(v: Int) {
        _radarMin.value = v
        sp.edit().putInt("radar_min", v).apply()
    }

    fun setRadarTags(v: Set<Int>) {
        _radarTags.value = v
        sp.edit().putStringSet("radar_tags", v.map { it.toString() }.toSet()).apply()
    }

    // ------------------------------------------------------------- reminders

    private val _idleReminder = MutableStateFlow(sp.getBoolean("idle_reminder", true))
    val idleReminder: StateFlow<Boolean> = _idleReminder

    fun setIdleReminder(on: Boolean) {
        _idleReminder.value = on
        sp.edit().putBoolean("idle_reminder", on).apply()
    }

    fun longValue(key: String): Long = sp.getLong(key, 0L)

    fun setLongValue(key: String, v: Long) {
        sp.edit().putLong(key, v).apply()
    }

    fun stringValue(key: String): String = sp.getString(key, "") ?: ""

    fun setStringValue(key: String, v: String) {
        sp.edit().putString(key, v).apply()
    }

    // ---------------------------------------------------------------- updates

    private val _githubToken = MutableStateFlow(sp.getString("gh_token", "") ?: "")
    val githubToken: StateFlow<String> = _githubToken

    fun setGithubToken(v: String) {
        _githubToken.value = v
        sp.edit().putString("gh_token", v).apply()
    }

    private val _onboarded = MutableStateFlow(sp.getBoolean("onboarded", false))
    val onboarded: StateFlow<Boolean> = _onboarded

    fun setOnboarded() {
        _onboarded.value = true
        sp.edit().putBoolean("onboarded", true).apply()
    }

    private val _notifyEpic = MutableStateFlow(sp.getBoolean("notify_epic", false))
    val notifyEpic: StateFlow<Boolean> = _notifyEpic

    fun setNotifyEpic(on: Boolean) {
        _notifyEpic.value = on
        sp.edit().putBoolean("notify_epic", on).apply()
    }

    private val _iconFollows = MutableStateFlow(sp.getBoolean("icon_follows", false))
    val iconFollows: StateFlow<Boolean> = _iconFollows

    fun setIconFollows(on: Boolean) {
        _iconFollows.value = on
        sp.edit().putBoolean("icon_follows", on).apply()
    }

    private val _sounds = MutableStateFlow(sp.getBoolean("sounds", true))
    val sounds: StateFlow<Boolean> = _sounds

    fun setSounds(on: Boolean) {
        _sounds.value = on
        sp.edit().putBoolean("sounds", on).apply()
    }

    // ---------------------------------------------------------------- haptics

    private val _haptics = MutableStateFlow(sp.getBoolean("haptics", true))
    val haptics: StateFlow<Boolean> = _haptics

    fun setHaptics(on: Boolean) {
        _haptics.value = on
        sp.edit().putBoolean("haptics", on).apply()
    }

    // ----------------------------------------------------------------- backup

    /** Settings worth keeping across reinstalls (no API key or login). */
    fun exportJson(): JSONObject = JSONObject().apply {
        put("theme", _theme.value.key)
        put("custom", JSONObject().put("dark", _custom.value.dark).put("bg", _custom.value.bg)
            .put("primary", _custom.value.primary).put("accent", _custom.value.accent))
        put("region", _region.value)
        put("lang", _language.value)
        put("watches", JSONArray(sp.getString("watches", "[]") ?: "[]"))
        put("pick_list", JSONArray(_pickList.value.toList()))
        put("pc", JSONObject().put("cpu", _pc.value.cpu).put("gpu", _pc.value.gpu).put("ram", _pc.value.ramGb))
        put("radar_tags", JSONArray(_radarTags.value.toList()))
        put("radar_min", _radarMin.value)
    }

    fun importJson(o: JSONObject) {
        o.optString("theme").takeIf { it.isNotBlank() }?.let { setTheme(AppThemeId.from(it)) }
        o.optJSONObject("custom")?.let {
            setCustom(CustomColors(it.optBoolean("dark", true), it.optLong("bg"), it.optLong("primary"), it.optLong("accent")))
        }
        o.optString("region").takeIf { it.isNotBlank() }?.let { setRegion(it) }
        o.optString("lang").takeIf { it.isNotBlank() }?.let { setLanguage(it) }
        o.optJSONArray("watches")?.let { arr ->
            sp.edit().putString("watches", arr.toString()).apply()
            _watches.value = loadWatches()
        }
        o.optJSONArray("pick_list")?.let { arr -> setPickList((0 until arr.length()).map { arr.optInt(it) }.toSet()) }
        o.optJSONObject("pc")?.let { setPc(PcSpec(it.optString("cpu"), it.optString("gpu"), it.optInt("ram"))) }
        o.optJSONArray("radar_tags")?.let { arr -> setRadarTags((0 until arr.length()).map { arr.optInt(it) }.toSet()) }
        if (o.has("radar_min")) setRadarMin(o.optInt("radar_min", 70))
    }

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
