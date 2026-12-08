package sk.tvadovic.stvr.tv

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import sk.tvadovic.stvr.core.Episode

/**
 * Epizóda uložená v televízore (Pozrieť neskôr, Pokračovať v pozeraní).
 * Obsahuje všetko na zobrazenie karty bez sťahovania; stream sa získava až pri prehrávaní.
 */
data class SavedEpisode(
    val id: String,
    val showTitle: String = "",
    /** Podnázov epizódy (často prázdny). */
    val title: String = "",
    /** Dátum vysielania `YYYY-MM-DD`. */
    val date: String = "",
    val plot: String = "",
    val image: String = "",
    /** Dostupné do `YYYY-MM-DD`, prázdne = bez obmedzenia. */
    val availableUntil: String = "",
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    /** Kedy bola epizóda pridaná alebo naposledy pozeraná (ms od 1970). */
    val updated: Long = 0,
) {
    /** Pozretá časť 0–1, alebo null, ak dĺžka nie je známa. */
    val progress: Float?
        get() = if (durationMs > 0 && positionMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else null

    /** Zostávajúce minúty (aspoň 1), alebo null, ak dĺžka nie je známa. */
    val remainingMinutes: Int?
        get() = if (durationMs > 0) maxOf(1, ((durationMs - positionMs) / 60_000).toInt()) else null

    fun expired(today: String): Boolean = availableUntil.isNotEmpty() && availableUntil < today

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("show", showTitle)
        .put("title", title)
        .put("date", date)
        .put("plot", plot)
        .put("image", image)
        .put("until", availableUntil)
        .put("pos", positionMs)
        .put("dur", durationMs)
        .put("updated", updated)

    companion object {
        fun fromJson(o: JSONObject?): SavedEpisode? {
            val id = o?.optString("id").orEmpty()
            if (id.isEmpty()) return null
            return SavedEpisode(
                id = id,
                showTitle = o!!.optString("show"),
                title = o.optString("title"),
                date = o.optString("date"),
                plot = o.optString("plot"),
                image = o.optString("image"),
                availableUntil = o.optString("until"),
                positionMs = o.optLong("pos"),
                durationMs = o.optLong("dur"),
                updated = o.optLong("updated"),
            )
        }
    }
}

/** Epizóda zo zoznamu relácie ako uložená položka. */
fun Episode.toSaved(showTitle: String, fallbackImage: String = ""): SavedEpisode = SavedEpisode(
    id = id,
    showTitle = showTitle.ifEmpty { name },
    title = subtitle.takeIf { it != showTitle }.orEmpty(),
    date = date,
    plot = plot,
    image = image.ifEmpty { fallbackImage },
    availableUntil = availableUntil,
)

/**
 * Zoznam epizód v SharedPreferences (JSON), najnovšie prvé; [items] je stav pre Compose.
 * Pri prekročení [limit] sa zahodia najstaršie.
 */
open class EpisodeStore(private val name: String, private val limit: Int = 200) {
    private var prefs: SharedPreferences? = null
    private var owner = 0 // aplikácia, pre ktorú sa načítalo (Robolectric vytvára novú pre každý test)

    val items = mutableStateListOf<SavedEpisode>()

    fun init(context: Context) {
        val app = context.applicationContext
        if (prefs != null && owner == System.identityHashCode(app)) return
        owner = System.identityHashCode(app)
        val p = app.getSharedPreferences(name, Context.MODE_PRIVATE)
        prefs = p
        items.clear()
        items += decode(p.getString(KEY, null))
    }

    operator fun contains(episodeId: String): Boolean = items.any { it.id == episodeId }

    operator fun get(episodeId: String): SavedEpisode? = items.firstOrNull { it.id == episodeId }

    /** Pridá alebo nahradí epizódu na začiatku zoznamu. Vráti ID epizód zahodených pre limit. */
    fun put(episode: SavedEpisode): List<String> {
        items.removeAll { it.id == episode.id }
        items.add(0, episode)
        val evicted = mutableListOf<String>()
        while (items.size > limit) evicted += items.removeAt(items.lastIndex).id
        save()
        return evicted
    }

    fun remove(episodeId: String): Boolean {
        val removed = items.removeAll { it.id == episodeId }
        if (removed) save()
        return removed
    }

    /** Odstráni epizódy, ktoré už nie sú dostupné; vráti ich ID. */
    fun removeExpired(today: String): List<String> {
        val expired = items.filter { it.expired(today) }.map { it.id }
        if (expired.isNotEmpty()) {
            items.removeAll { it.id in expired }
            save()
        }
        return expired
    }

    private fun save() {
        prefs?.edit { putString(KEY, encode(items)) }
    }

    companion object {
        private const val KEY = "episodes"

        internal fun encode(list: List<SavedEpisode>): String =
            JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        internal fun decode(text: String?): List<SavedEpisode> {
            if (text.isNullOrEmpty()) return emptyList()
            return try {
                val array = JSONArray(text)
                (0 until array.length()).mapNotNull { SavedEpisode.fromJson(array.optJSONObject(it)) }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }
}

/** Epizódy odložené na neskôr (ako „Pozrieť neskôr“ v doplnku pre Kodi). */
object WatchLater : EpisodeStore("watch_later")

/** Rozpozerané epizódy s pozíciou, naposledy pozerané prvé. */
object ContinueWatching : EpisodeStore("continue_watching", limit = 40)
