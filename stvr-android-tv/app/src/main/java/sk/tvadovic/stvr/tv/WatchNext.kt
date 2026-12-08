package sk.tvadovic.stvr.tv

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.TvContractCompat.PreviewProgramColumns
import androidx.tvprovider.media.tv.TvContractCompat.WatchNextPrograms
import androidx.tvprovider.media.tv.WatchNextProgram
import sk.tvadovic.stvr.tv.ui.formatDate
import java.util.concurrent.Executors

/**
 * Riadok „Play Next“ / „Pokračovať v pozeraní“ na domovskej obrazovke televízora (Watch Next API).
 *
 * Rozpozerané epizódy sa zobrazia s priebehom (typ CONTINUE), odložené na neskôr ako WATCHLIST.
 * Kliknutie otvorí `stvr://archive/<id>` priamo v prehrávači. Funguje od Androidu 8;
 * na zariadeniach bez TV providera (telefón) sa nič nestane.
 */
object WatchNext {
    private const val TAG = "WatchNext"
    private val executor = Executors.newSingleThreadExecutor()

    fun intentUri(episodeId: String): Uri = "stvr://archive/$episodeId".toUri()

    /** Zosúladí program epizódy s Pokračovať v pozeraní a Pozrieť neskôr (pridá, zmení alebo odstráni). */
    fun sync(context: Context, episodeId: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val app = context.applicationContext
        val continuing = ContinueWatching[episodeId]
        val later = WatchLater[episodeId]
        executor.execute {
            try {
                syncNow(app.contentResolver, episodeId, continuing, later)
            } catch (e: Exception) {
                Log.w(TAG, "Watch Next: $episodeId", e)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun syncNow(resolver: ContentResolver, episodeId: String, continuing: SavedEpisode?, later: SavedEpisode?) {
        val existing = find(resolver, episodeId)
        val episode = continuing ?: later
        if (episode == null) {
            existing?.let { resolver.delete(TvContractCompat.buildWatchNextProgramUri(it.rowId), null, null) }
            return
        }
        val values = program(episode, continuing != null).toContentValues()
        if (existing != null && existing.browsable) {
            resolver.update(TvContractCompat.buildWatchNextProgramUri(existing.rowId), values, null, null)
        } else {
            // Program, ktorý používateľ z riadku odstránil, sa po novom pozeraní pridá znova.
            existing?.let { resolver.delete(TvContractCompat.buildWatchNextProgramUri(it.rowId), null, null) }
            resolver.insert(WatchNextPrograms.CONTENT_URI, values)
        }
    }

    private class Existing(val rowId: Long, val browsable: Boolean)

    /** Program tejto aplikácie pre epizódu (provider vracia len programy volajúcej aplikácie). */
    @SuppressLint("RestrictedApi")
    @RequiresApi(Build.VERSION_CODES.O)
    private fun find(resolver: ContentResolver, episodeId: String): Existing? {
        val cursor = resolver.query(WatchNextPrograms.CONTENT_URI, WatchNextProgram.PROJECTION, null, null, null)
            ?: return null
        cursor.use {
            while (it.moveToNext()) {
                val program = WatchNextProgram.fromCursor(it)
                if (program.internalProviderId == episodeId) return Existing(program.id, program.isBrowsable)
            }
        }
        return null
    }

    // Setter-y sú verejné API, ale zdedené zo skrytej triedy BasePreviewProgram.Builder,
    // preto ich lint hlási ako RestrictedApi (rovnako v ukážkach Googlu).
    @SuppressLint("RestrictedApi")
    private fun program(ep: SavedEpisode, continuing: Boolean): WatchNextProgram {
        val builder = WatchNextProgram.Builder()
            .setType(PreviewProgramColumns.TYPE_TV_EPISODE)
            .setWatchNextType(
                if (continuing) WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE else WatchNextPrograms.WATCH_NEXT_TYPE_WATCHLIST,
            )
            .setLastEngagementTimeUtcMillis(ep.updated.takeIf { it > 0 } ?: System.currentTimeMillis())
            .setTitle(ep.showTitle.ifEmpty { ep.title })
            .setEpisodeTitle(listOf(ep.title, formatDate(ep.date)).filter { it.isNotEmpty() }.joinToString(" · "))
            .setDescription(ep.plot)
            .setInternalProviderId(ep.id)
            .setIntentUri(intentUri(ep.id))
        if (ep.image.isNotEmpty()) {
            builder.setPosterArtUri(ep.image.toUri()).setPosterArtAspectRatio(PreviewProgramColumns.ASPECT_RATIO_16_9)
        }
        if (continuing && ep.durationMs > 0) {
            builder.setDurationMillis(ep.durationMs.toInt()).setLastPlaybackPositionMillis(ep.positionMs.toInt())
        }
        return builder.build()
    }
}
