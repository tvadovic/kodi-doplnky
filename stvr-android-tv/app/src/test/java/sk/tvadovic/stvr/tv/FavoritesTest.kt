package sk.tvadovic.stvr.tv

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sk.tvadovic.stvr.core.Show

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35]) // SDK 36 v Robolectricu potrebuje Javu 21, CI beží na JDK 17
class FavoritesTest {

    private val duel = Show("14126", "630608", "Duel", "https://x/duel.jpg", "Vedomostná súťaž")
    private val kuchyna = Show("21943", "588773", "Tajomstvo mojej kuchyne", "")

    @Test
    fun encodeDecodeRoundTrip() {
        val list = listOf(duel, kuchyna)
        assertEquals(list, Favorites.decode(Favorites.encode(list)))
        assertEquals(emptyList<Show>(), Favorites.decode("nie je json"))
        assertEquals(emptyList<Show>(), Favorites.decode(null))
    }

    @Test
    fun toggleAddsNewestFirstAndPersists() {
        Favorites.init(ApplicationProvider.getApplicationContext())
        Favorites.shows.toList().forEach { Favorites.toggle(it) }   // čistý stav

        assertTrue(Favorites.toggle(duel))
        assertTrue(Favorites.toggle(kuchyna))
        assertEquals(listOf("21943", "14126"), Favorites.shows.map { it.id })
        assertTrue("14126" in Favorites)

        assertFalse(Favorites.toggle(duel))
        assertFalse("14126" in Favorites)
        val stored = ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("favorites", 0).getString("shows", null)
        assertEquals(listOf(kuchyna), Favorites.decode(stored))
    }
}
