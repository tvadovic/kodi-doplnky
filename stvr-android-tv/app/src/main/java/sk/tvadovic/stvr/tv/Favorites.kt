package sk.tvadovic.stvr.tv

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import sk.tvadovic.stvr.core.Show

/**
 * Obľúbené relácie (ako „Pozrieť neskôr“ v doplnku pre Kodi), najnovšie pridané prvé.
 * Ukladajú sa v SharedPreferences ako JSON; [shows] je stav pre Compose.
 */
object Favorites {
    private const val KEY = "shows"
    private var prefs: SharedPreferences? = null
    private var owner = 0 // aplikácia, pre ktorú sa načítalo (Robolectric vytvára novú pre každý test)

    val shows = mutableStateListOf<Show>()

    fun init(context: Context) {
        val app = context.applicationContext
        if (prefs != null && owner == System.identityHashCode(app)) return
        owner = System.identityHashCode(app)
        val p = app.getSharedPreferences("favorites", Context.MODE_PRIVATE)
        prefs = p
        shows.clear()
        shows += decode(p.getString(KEY, null))
    }

    operator fun contains(showId: String): Boolean = shows.any { it.id == showId }

    /** Pridá alebo odoberie reláciu. Vráti true, ak je po zmene medzi obľúbenými. */
    fun toggle(show: Show): Boolean {
        val added = show.id !in this
        if (added) shows.add(0, show) else shows.removeAll { it.id == show.id }
        prefs?.edit { putString(KEY, encode(shows)) }
        return added
    }

    internal fun encode(list: List<Show>): String = JSONArray().apply {
        list.forEach { s ->
            put(
                JSONObject()
                    .put("id", s.id)
                    .put("title", s.title)
                    .put("image", s.image)
                    .put("latest", s.latestEpisode)
                    .put("plot", s.plot),
            )
        }
    }.toString()

    internal fun decode(text: String?): List<Show> {
        if (text.isNullOrEmpty()) return emptyList()
        return try {
            val array = JSONArray(text)
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id")
                if (id.isEmpty()) null else Show(
                    id = id,
                    latestEpisode = o.optString("latest"),
                    title = o.optString("title"),
                    image = o.optString("image"),
                    plot = o.optString("plot"),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
