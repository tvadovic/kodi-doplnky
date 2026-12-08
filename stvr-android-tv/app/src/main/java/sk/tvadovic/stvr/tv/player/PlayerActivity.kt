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
import sk.tvadovic.stvr.core.Stream
import sk.tvadovic.stvr.tv.Stvr

/**
 * Prehrávač epizódy archívu alebo živého kanála.
 *
 * Stream sa získava pri každom spustení (token v URL platí asi 2 hodiny).
 * Pri epizódach si pamätá pozíciu, pri živom vysielaní skúša najprv 1080p master.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : Activity() {

    companion object {
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ID = "id"
        private const val EXTRA_TITLE = "title"
        private const val KIND_ARCHIVE = "archive"
        private const val KIND_LIVE = "live"

        fun archive(context: Context, episodeId: String, title: String): Intent =
            Intent(context, PlayerActivity::class.java)
                .putExtra(EXTRA_KIND, KIND_ARCHIVE).putExtra(EXTRA_ID, episodeId).putExtra(EXTRA_TITLE, title)

        fun live(context: Context, channel: String, title: String): Intent =
            Intent(context, PlayerActivity::class.java)
                .putExtra(EXTRA_KIND, KIND_LIVE).putExtra(EXTRA_ID, channel).putExtra(EXTRA_TITLE, title)
    }

    private lateinit var playerView: PlayerView
    private lateinit var positions: PositionStore
    private var player: ExoPlayer? = null
    private var loadJob: Job? = null
    private val scope = MainScope()

    private val isLive get() = intent.getStringExtra(EXTRA_KIND) == KIND_LIVE
    private val itemId get() = intent.getStringExtra(EXTRA_ID).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        positions = PositionStore(this)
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
        startPlayback()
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
                if (state == Player.STATE_ENDED) {
                    if (!isLive) positions.clear(itemId)
                    finish()
                }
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
            exo.setMediaItem(mediaItem(stream))
            if (!isLive) positions.get(itemId)?.let { exo.seekTo(it) }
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
            if (!isLive && exo.playbackState != Player.STATE_IDLE) {
                positions.save(itemId, exo.currentPosition, exo.duration)
            }
            exo.release()
        }
        player = null
        playerView.player = null
    }

    private fun fail(error: Throwable) {
        Toast.makeText(this, Stvr.errorText(this, error), Toast.LENGTH_LONG).show()
        finish()
    }
}
