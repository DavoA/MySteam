package com.davoa.mysteam.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

enum class Backlog(val key: String, val title: String) {
    WANT("want", "Хочу пройти"),
    PLAYING("playing", "Играю"),
    DONE("done", "Прошёл"),
    DROPPED("dropped", "Бросил");

    companion object {
        fun from(key: String?): Backlog? = entries.firstOrNull { it.key == key }
    }
}

data class Shelf(val id: Long, val name: String, val appIds: List<Int>)

data class PricePoint(val day: LocalDate, val cents: Int)

/** Things the app keeps only on the phone: backlog, shelves, purchase plan, price history. */
class LocalStore(context: Context) {
    private val file = File(context.filesDir, "local.json")
    private val root: JSONObject = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())

    private val _backlog = MutableStateFlow(readBacklog())
    val backlog: StateFlow<Map<Int, Backlog>> = _backlog

    private val _shelves = MutableStateFlow(readShelves())
    val shelves: StateFlow<List<Shelf>> = _shelves

    private val _plan = MutableStateFlow(readIntSet("plan"))
    /** Wishlist games the user plans to buy in the sale. */
    val plan: StateFlow<Set<Int>> = _plan

    @Synchronized
    private fun save() {
        runCatching { file.writeText(root.toString()) }
    }

    // ---------------------------------------------------------------- backlog

    private fun readBacklog(): Map<Int, Backlog> {
        val o = root.optJSONObject("backlog") ?: return emptyMap()
        return o.keys().asSequence().mapNotNull { k -> Backlog.from(o.optString(k))?.let { k.toInt() to it } }.toMap()
    }

    fun setBacklog(appId: Int, status: Backlog?) {
        val map = _backlog.value.toMutableMap()
        if (status == null) map.remove(appId) else map[appId] = status
        _backlog.value = map
        root.put("backlog", JSONObject().apply { map.forEach { (k, v) -> put(k.toString(), v.key) } })
        save()
    }

    // ---------------------------------------------------------------- shelves

    private fun readShelves(): List<Shelf> {
        val arr = root.optJSONArray("shelves") ?: return emptyList()
        return arr.objects().map { o ->
            val ids = o.optJSONArray("apps")
            Shelf(o.optLong("id"), o.optString("name"), (0 until (ids?.length() ?: 0)).map { ids!!.optInt(it) })
        }
    }

    private fun writeShelves(list: List<Shelf>) {
        _shelves.value = list
        root.put(
            "shelves",
            JSONArray().apply {
                list.forEach { s ->
                    put(JSONObject().put("id", s.id).put("name", s.name).put("apps", JSONArray(s.appIds)))
                }
            },
        )
        save()
    }

    fun addShelf(name: String): Shelf {
        val shelf = Shelf(System.currentTimeMillis(), name, emptyList())
        writeShelves(_shelves.value + shelf)
        return shelf
    }

    fun renameShelf(id: Long, name: String) = writeShelves(_shelves.value.map { if (it.id == id) it.copy(name = name) else it })

    fun deleteShelf(id: Long) = writeShelves(_shelves.value.filter { it.id != id })

    fun toggleOnShelf(id: Long, appId: Int) = writeShelves(
        _shelves.value.map { s ->
            if (s.id != id) s else if (appId in s.appIds) s.copy(appIds = s.appIds - appId) else s.copy(appIds = s.appIds + appId)
        },
    )

    // ------------------------------------------------------------------- plan

    private fun readIntSet(key: String): Set<Int> {
        val arr = root.optJSONArray(key) ?: return emptySet()
        return (0 until arr.length()).map { arr.optInt(it) }.toSet()
    }

    fun togglePlan(appId: Int) {
        val set = if (appId in _plan.value) _plan.value - appId else _plan.value + appId
        _plan.value = set
        root.put("plan", JSONArray(set.toList()))
        save()
    }

    // ---------------------------------------------------------- price history

    /** Records today's price; one point per day, at most a year per game. */
    fun recordPrice(appId: Int, cents: Int?, currency: String?) {
        if (cents == null || currency == null) return
        val all = root.optJSONObject("prices") ?: JSONObject().also { root.put("prices", it) }
        val entry = all.optJSONObject(appId.toString()) ?: JSONObject()
        if (entry.optString("cur") != currency) {
            entry.put("cur", currency)
            entry.put("pts", JSONArray())
        }
        val pts = entry.optJSONArray("pts") ?: JSONArray()
        val today = LocalDate.now().toString()
        val last = if (pts.length() > 0) pts.optJSONArray(pts.length() - 1) else null
        if (last != null && last.optString(0) == today) {
            last.put(1, cents)
        } else {
            pts.put(JSONArray().put(today).put(cents))
        }
        while (pts.length() > 365) pts.remove(0)
        entry.put("pts", pts)
        all.put(appId.toString(), entry)
        save()
    }

    fun priceHistory(appId: Int): Pair<String, List<PricePoint>>? {
        val entry = root.optJSONObject("prices")?.optJSONObject(appId.toString()) ?: return null
        val pts = entry.optJSONArray("pts") ?: return null
        val list = (0 until pts.length()).mapNotNull { i ->
            val p = pts.optJSONArray(i) ?: return@mapNotNull null
            runCatching { PricePoint(LocalDate.parse(p.optString(0)), p.optInt(1)) }.getOrNull()
        }
        return entry.optString("cur") to list
    }

    // ------------------------------------------------------------------ notes

    fun note(appId: Int): String = root.optJSONObject("notes")?.optString(appId.toString()).orEmpty()

    fun setNote(appId: Int, text: String) {
        val o = root.optJSONObject("notes") ?: JSONObject().also { root.put("notes", it) }
        if (text.isBlank()) o.remove(appId.toString()) else o.put(appId.toString(), text)
        save()
    }

    // ----------------------------------------------------------------- backup

    fun exportJson(): JSONObject = JSONObject(root.toString())

    fun importJson(o: JSONObject) {
        o.keys().forEach { k -> root.put(k, o.get(k)) }
        save()
        _backlog.value = readBacklog()
        _shelves.value = readShelves()
        _plan.value = readIntSet("plan")
    }

    // ------------------------------------------------------ epic giveaways

    /** Remembers every Epic giveaway the app has seen, as a backup for the history. */
    fun recordEpic(games: List<EpicGame>) {
        val o = root.optJSONObject("epic") ?: JSONObject().also { root.put("epic", it) }
        var changed = false
        games.filter { !it.mystery && it.title.isNotBlank() && it.start != null }.forEach { g ->
            if (!o.has(g.id)) {
                o.put(
                    g.id,
                    JSONObject()
                        .put("title", g.title)
                        .put("image", g.image ?: "")
                        .put("link", g.link ?: "")
                        .put("start", g.start.toString())
                        .put("end", g.end?.toString() ?: ""),
                )
                changed = true
            }
        }
        if (changed) save()
    }

    fun epicSeen(): List<EpicHistoryItem> {
        val o = root.optJSONObject("epic") ?: return emptyList()
        return o.keys().asSequence().mapNotNull { id ->
            val g = o.optJSONObject(id) ?: return@mapNotNull null
            EpicHistoryItem(
                id = id,
                title = g.optString("title"),
                image = g.optString("image").ifBlank { null },
                link = g.optString("link").ifBlank { null },
                firstFree = runCatching { java.time.Instant.parse(g.optString("start")) }.getOrNull(),
                lastFree = runCatching { java.time.Instant.parse(g.optString("end")) }.getOrNull(),
                price = null,
                currency = null,
                seller = null,
                description = "",
                times = 1,
            )
        }.toList()
    }

    // ----------------------------------------------------------- news seen

    fun newsSeen(appId: Int): Long = root.optJSONObject("news")?.optLong(appId.toString()) ?: 0L

    fun setNewsSeen(appId: Int, date: Long) {
        val o = root.optJSONObject("news") ?: JSONObject().also { root.put("news", it) }
        o.put(appId.toString(), date)
        save()
    }
}
