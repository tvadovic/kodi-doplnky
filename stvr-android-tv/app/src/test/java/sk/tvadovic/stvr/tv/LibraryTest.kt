package sk.tvadovic.stvr.tv

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35]) // SDK 36 v Robolectricu potrebuje Javu 21, CI beží na JDK 17
class LibraryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val duel = SavedEpisode(
        id = "630608", showTitle = "Duel", date = "2026-11-17",
        plot = "Vedomostná súťaž", image = "https://x/duel.jpg", availableUntil = "2026-12-17",
    )
    private val kuchyna = SavedEpisode(id = "588773", showTitle = "Tajomstvo mojej kuchyne", title = "Bryndzové halušky")
    private val minutes = 60_000L

    @Before
    fun clean() {
        Library.init(context)
        WatchLater.items.toList().forEach { WatchLater.remove(it.id) }
        ContinueWatching.items.toList().forEach { ContinueWatching.remove(it.id) }
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val list = listOf(duel.copy(positionMs = 5 * minutes, durationMs = 30 * minutes, updated = 42), kuchyna)
        assertEquals(list, EpisodeStore.decode(EpisodeStore.encode(list)))
        assertEquals(emptyList<SavedEpisode>(), EpisodeStore.decode("nie je json"))
        assertEquals(emptyList<SavedEpisode>(), EpisodeStore.decode(null))
    }

    @Test
    fun watchLaterToggleNewestFirstAndPersists() {
        assertTrue(Library.toggleWatchLater(context, duel))
        assertTrue(Library.toggleWatchLater(context, kuchyna))
        assertEquals(listOf("588773", "630608"), WatchLater.items.map { it.id })

        assertFalse(Library.toggleWatchLater(context, duel))
        assertFalse("630608" in WatchLater)
        val stored = context.getSharedPreferences("watch_later", 0).getString("episodes", null)
        assertEquals(listOf("588773"), EpisodeStore.decode(stored).map { it.id })
    }

    @Test
    fun playbackInMiddleGoesToContinueWatching() {
        Library.recordPlayback(context, duel, 12 * minutes, 30 * minutes)
        Library.recordPlayback(context, kuchyna, 3 * minutes, 50 * minutes)

        assertEquals(listOf("588773", "630608"), ContinueWatching.items.map { it.id })
        val saved = ContinueWatching["630608"]!!
        assertEquals(0.4f, saved.progress!!, 0.001f)
        assertEquals(18, saved.remainingMinutes)
        assertEquals(12 * minutes, Library.resumePosition(context, "630608"))
    }

    @Test
    fun finishedEpisodeLeavesBothLists() {
        Library.toggleWatchLater(context, duel)
        Library.recordPlayback(context, duel, 12 * minutes, 30 * minutes)
        assertTrue("630608" in ContinueWatching)

        Library.recordPlayback(context, duel, 29 * minutes, 30 * minutes)
        assertFalse("630608" in ContinueWatching)
        assertFalse("630608" in WatchLater)
        assertNull(Library.resumePosition(context, "630608"))
    }

    @Test
    fun shortPlaybackIsNotSaved() {
        Library.recordPlayback(context, duel, 10_000, 30 * minutes)
        assertFalse("630608" in ContinueWatching)
    }

    @Test
    fun legacyPositionIsUsedOnce() {
        context.getSharedPreferences("positions", 0).edit().putLong("630608", 7 * minutes).commit()
        assertEquals(7 * minutes, Library.resumePosition(context, "630608"))

        Library.recordPlayback(context, duel, 9 * minutes, 30 * minutes)
        assertFalse(context.getSharedPreferences("positions", 0).contains("630608"))
        assertEquals(9 * minutes, Library.resumePosition(context, "630608"))
    }

    @Test
    fun expiredEpisodesAreRemoved() {
        Library.toggleWatchLater(context, duel)
        Library.toggleWatchLater(context, kuchyna)
        Library.removeExpired(context, today = "2026-12-18")
        assertEquals(listOf("588773"), WatchLater.items.map { it.id })
    }

    @Test
    fun continueWatchingKeepsLimit() {
        repeat(45) { i -> Library.recordPlayback(context, SavedEpisode(id = "$i"), 5 * minutes, 30 * minutes) }
        assertEquals(40, ContinueWatching.items.size)
        assertEquals("44", ContinueWatching.items.first().id)
        assertFalse("0" in ContinueWatching)
    }
}
