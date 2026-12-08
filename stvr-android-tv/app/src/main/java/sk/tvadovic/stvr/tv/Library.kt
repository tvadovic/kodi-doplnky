package sk.tvadovic.stvr.tv

import android.content.Context
import androidx.core.content.edit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Zmeny zoznamov Pozrieť neskôr a Pokračovať v pozeraní. Po každej zmene sa epizóda
 * prenesie aj na domovskú obrazovku televízora ([WatchNext]).
 */
object Library {
    /** Začiatok, ktorý sa ešte neukladá ako rozpozeraný. */
    const val MIN_POSITION_MS = 30_000L
    /** Koniec (titulky), od ktorého je epizóda pozretá. */
    const val END_MARGIN_MS = 120_000L

    private const val LEGACY_POSITIONS = "positions"

    fun init(context: Context) {
        Favorites.init(context)
        WatchLater.init(context)
        ContinueWatching.init(context)
    }

    /** Pridá alebo odoberie epizódu z Pozrieť neskôr. Vráti true, ak je po zmene v zozname. */
    fun toggleWatchLater(context: Context, episode: SavedEpisode): Boolean {
        val added = episode.id !in WatchLater
        val evicted = if (added) {
            WatchLater.put(episode.copy(positionMs = 0, durationMs = 0, updated = System.currentTimeMillis()))
        } else {
            WatchLater.remove(episode.id)
            emptyList()
        }
        sync(context, listOf(episode.id) + evicted)
        return added
    }

    fun removeFromContinue(context: Context, episodeId: String) {
        ContinueWatching.remove(episodeId)
        clearLegacyPosition(context, episodeId)
        sync(context, listOf(episodeId))
    }

    /** Pozícia, od ktorej má prehrávanie pokračovať, alebo null (od začiatku). */
    fun resumePosition(context: Context, episodeId: String): Long? =
        ContinueWatching[episodeId]?.positionMs?.takeIf { it > 0 }
            ?: legacyPositions(context).getLong(episodeId, 0).takeIf { it > 0 }

    /**
     * Uloží, kde sa prehrávanie skončilo. Rozpozeraná epizóda ide na začiatok
     * Pokračovať v pozeraní; pozretá (koniec) sa odstráni aj z Pozrieť neskôr.
     */
    fun recordPlayback(context: Context, episode: SavedEpisode, positionMs: Long, durationMs: Long) {
        val duration = durationMs.coerceAtLeast(0)
        val finished = duration > 0 && positionMs > duration - END_MARGIN_MS
        val evicted = when {
            finished -> {
                ContinueWatching.remove(episode.id)
                WatchLater.remove(episode.id)
                emptyList()
            }
            positionMs >= MIN_POSITION_MS -> ContinueWatching.put(
                episode.copy(positionMs = positionMs, durationMs = duration, updated = System.currentTimeMillis()),
            )
            else -> {
                ContinueWatching.remove(episode.id)
                emptyList()
            }
        }
        clearLegacyPosition(context, episode.id)
        sync(context, listOf(episode.id) + evicted)
    }

    /** Odstráni epizódy, ktorým vypršala dostupnosť v archíve. */
    fun removeExpired(context: Context, today: String = today()) {
        val removed = WatchLater.removeExpired(today) + ContinueWatching.removeExpired(today)
        sync(context, removed.distinct())
    }

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun sync(context: Context, episodeIds: List<String>) {
        episodeIds.distinct().forEach { WatchNext.sync(context, it) }
    }

    // Pozície z verzií do 0.3.0 (len ID → ms, bez údajov o epizóde).
    private fun legacyPositions(context: Context) =
        context.applicationContext.getSharedPreferences(LEGACY_POSITIONS, Context.MODE_PRIVATE)

    private fun clearLegacyPosition(context: Context, episodeId: String) {
        val prefs = legacyPositions(context)
        if (prefs.contains(episodeId)) prefs.edit { remove(episodeId) }
    }
}
