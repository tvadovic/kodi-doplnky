package sk.tvadovic.stvr.tv.player

import android.content.Context
import androidx.core.content.edit

/** Pozícia prehrávania epizód (ako „pokračovať“ v Kodi). */
class PositionStore(context: Context) {
    private val prefs = context.getSharedPreferences("positions", Context.MODE_PRIVATE)

    /** Uložená pozícia v ms, alebo null, ak sa má hrať od začiatku. */
    fun get(episodeId: String): Long? = prefs.getLong(episodeId, 0).takeIf { it > 0 }

    /** Uloží pozíciu; začiatok (< 30 s) a koniec (posledné 2 min.) sa neukladajú. */
    fun save(episodeId: String, positionMs: Long, durationMs: Long) {
        val nearEnd = durationMs > 0 && positionMs > durationMs - 120_000
        if (positionMs < 30_000 || nearEnd) clear(episodeId)
        else prefs.edit { putLong(episodeId, positionMs) }
    }

    fun clear(episodeId: String) = prefs.edit { remove(episodeId) }
}
