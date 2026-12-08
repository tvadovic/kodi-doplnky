package sk.tvadovic.stvr.tv.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import android.app.Activity
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sk.tvadovic.stvr.core.NotAvailableException
import org.json.JSONObject
import sk.tvadovic.stvr.core.Stream
import sk.tvadovic.stvr.tv.ContinueWatching
import sk.tvadovic.stvr.tv.Library
import sk.tvadovic.stvr.tv.SavedEpisode
import sk.tvadovic.stvr.tv.Stvr
import sk.tvadovic.stvr.tv.WatchLater

/**
 * Prehrávač epizódy archívu alebo živého kanála.
 *
 * Stream sa získava pri každom spustení (token v URL platí asi 2 hodiny).
 * Pri epizódach si pamätá pozíciu (Pokračovať v pozeraní), pri živom vysielaní skúša najprv 1080p master.
 * Epizódu otvorí aj odkaz `stvr://archive/<id>` z domovskej obrazovky televízora.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : Activity() {

    companion object {
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ID = "id"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_EPISODE = "episode"
        private const val KIND_ARCHIVE = "archive"
        private const val KIND_LIVE = "live"

        fun archive(context: Context, episode: SavedEpisode): Intent =
            Intent(context, PlayerActivity::class.java)
                .putExtra(EXTRA_KIND, KIND_ARCHIVE).putExtra(EXTRA_ID, episode.id)
                .putExtra(EXTRA_TITLE, episode.showTitle).putExtra(EXTRA_EPISODE, episode.toJson().toString())

        /** ID epizódy z odkazu `stvr://archive/<id>`, alebo null. */
        fun deepLinkId(intent: Intent): String? {
            val uri = intent.data ?: return null
            if (uri.scheme != "stvr" || uri.host != "archive") return null
            return uri.lastPathSegment?.takeIf { id -> id.isNotEmpty() && id.all { it.isDigit() } }
        }

        fun live(context: Context, channel: String, title: String): Intent =
            Intent(context, PlayerActivity::class.java)
                .putExtra(EXTRA_KIND, KIND_LIVE).putExtra(EXTRA_ID, channel).putExtra(EXTRA_TITLE, title)
    }

    private lateinit var playerView: PlayerView
    private var episode: SavedEpisode? = null
    private var streamDurationMs = 0L
    private var player: ExoPlayer? = null
    private var loadJob: Job? = null
    private val scope = MainScope()

    private val isLive get() = intent.getStringExtra(EXTRA_KIND) == KIND_LIVE
    private val itemId get() = deepLinkId(intent) ?: intent.getStringExtra(EXTRA_ID).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!isLive && itemId.isEmpty()) {
            finish()
            return
        }
        if (!isLive) episode = resolveEpisode()
        playerView = PlayerView(this).apply {
            keepScreenOn = true
            setShowSubtitleButton(true)
            setShowNextButton(false)
            setShowPreviousButton(false)
        }
        setContentView(playerView)
    }

    override fun onStart() {
        super.onStart()
        if (!isFinishing) startPlayback()
    }

    override fun onStop() {
        super.onStop()
        releasePlayer()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    // D-pad najprv dostane prehrávač (zobrazí ovládanie), Späť zatvorí obrazovku.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        playerView.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)

    private fun startPlayback() {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Stvr.client.userAgent)
            .setAllowCrossProtocolRedirects(true)
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = fail(error)
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) finish()
            }
        })
        player = exo
        playerView.player = exo
        playerView.requestFocus()

        loadJob = scope.launch {
            val stream = try {
                withContext(Dispatchers.IO) {
                    if (isLive) Stvr.client.livePlayable(itemId) else Stvr.client.stream(itemId)
                }
            } catch (e: Exception) {
                fail(e)
                return@launch
            }
            if (stream.hls.isEmpty()) {
                fail(NotAvailableException("Chýba HLS stream"))
                return@launch
            }
            if (!isLive) {
                streamDurationMs = stream.durationSeconds * 1000L
                episode = episode?.let { ep ->
                    ep.copy(
                        showTitle = ep.showTitle.ifEmpty { stream.title },
                        plot = ep.plot.ifEmpty { stream.plot },
                        image = ep.image.ifEmpty { stream.image },
                    )
                }
            }
            exo.setMediaItem(mediaItem(stream))
            if (!isLive) Library.resumePosition(this@PlayerActivity, itemId)?.let { exo.seekTo(it) }
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    private fun mediaItem(stream: Stream): MediaItem {
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val subtitles = stream.subtitles.map { sub ->
            MediaItem.SubtitleConfiguration.Builder(sub.src.toUri())
                .setMimeType(MimeTypes.TEXT_VTT)
                .setLanguage(sub.lang.ifEmpty { "sk" })
                .setLabel(sub.label.ifEmpty { null })
                .build()
        }
        return MediaItem.Builder()
            .setUri(stream.hls)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .setSubtitleConfigurations(subtitles)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(stream.title.ifEmpty { title })
                    .setDescription(stream.plot)
                    .build(),
            )
            .build()
    }

    private fun releasePlayer() {
        loadJob?.cancel()
        player?.let { exo ->
            val ep = episode
            if (ep != null && exo.playbackState != Player.STATE_IDLE) {
                val duration = exo.duration.takeIf { it > 0 } ?: streamDurationMs
                Library.recordPlayback(this, ep, exo.currentPosition, duration)
            }
            exo.release()
        }
        player = null
        playerView.player = null
    }

    /** Údaje epizódy: z odkazu v aplikácii, inak z uložených zoznamov (otvorené z domovskej obrazovky TV). */
    private fun resolveEpisode(): SavedEpisode {
        val fromIntent = intent.getStringExtra(EXTRA_EPISODE)
            ?.let { runCatching { SavedEpisode.fromJson(JSONObject(it)) }.getOrNull() }
            ?.takeIf { it.id == itemId }
        return fromIntent ?: ContinueWatching[itemId] ?: WatchLater[itemId] ?: SavedEpisode(itemId)
    }

    private fun fail(error: Throwable) {
        Toast.makeText(this, Stvr.errorText(this, error), Toast.LENGTH_LONG).show()
        finish()
    }
}
