package sk.tvadovic.stvr.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BrushPainter
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.requestFocus
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import sk.tvadovic.stvr.core.Page
import sk.tvadovic.stvr.core.StvrClient
import sk.tvadovic.stvr.core.StvrParsers
import sk.tvadovic.stvr.tv.ui.BrowseContent
import sk.tvadovic.stvr.tv.ui.CalendarContent
import sk.tvadovic.stvr.tv.ui.GenreContent
import sk.tvadovic.stvr.tv.ui.HomeContent
import sk.tvadovic.stvr.tv.ui.LiveChannel
import sk.tvadovic.stvr.tv.ui.Load
import sk.tvadovic.stvr.tv.ui.LocalFakeImages
import sk.tvadovic.stvr.tv.ui.PagedList
import sk.tvadovic.stvr.tv.ui.SearchContent
import sk.tvadovic.stvr.tv.ui.ShowContent
import sk.tvadovic.stvr.tv.ui.StvrTheme
import java.io.File

/**
 * Snímky obrazoviek na televízore 1080p (xhdpi = 960×540 dp) s uloženými odpoveďami STVR.
 * Obrázky z internetu nahrádzajú farebné prechody (testy nemajú sieť).
 * Spustenie: `./gradlew :app:recordRoborazziDebug`, výsledok v `app/build/outputs/roborazzi/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-land-television-xhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val fixtures = File(System.getProperty("stvr.fixtures") ?: "../../tests/fixtures")
    private fun fixture(name: String) = File(fixtures, name).readText()
    private fun json(name: String) = Json.parseToJsonElement(fixture(name))

    private val palette = listOf(
        Color(0xFF6D597A), Color(0xFF355070), Color(0xFFB56576), Color(0xFFE56B6F),
        Color(0xFF2A9D8F), Color(0xFF264653), Color(0xFFE9C46A), Color(0xFF457B9D),
    )

    private fun fakeImage(url: String): BrushPainter {
        val h = url.hashCode()
        val a = palette[Math.floorMod(h, palette.size)]
        val b = palette[Math.floorMod(h / 7, palette.size)]
        return BrushPainter(Brush.linearGradient(listOf(a, b, Color(0xFF1B1E26))))
    }

    /** Vykreslí obrazovku, vyberie [focus]-tú klikateľnú položku (ako ovládač) a uloží PNG. */
    private fun snap(
        name: String,
        focus: Int? = null,
        content: @Composable () -> Unit,
    ) = snap(name, focus?.let { hasClickAction() to it }, content)

    private fun snap(
        name: String,
        focus: Pair<SemanticsMatcher, Int>?,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            CompositionLocalProvider(LocalFakeImages provides ::fakeImage) {
                StvrTheme(content)
            }
        }
        compose.waitForIdle()
        if (focus != null) compose.onAllNodes(focus.first)[focus.second].requestFocus()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun <T> paged(items: List<T>, hasMore: Boolean, key: (T) -> String) =
        PagedList(key) { Page(emptyList<T>(), false) }.apply {
            this.items += items
            this.hasMore.value = hasMore
        }

    @Test
    fun home() = homeSnapshot("home", focus = null)

    /** Domov s riadkom Pokračovať v pozeraní (prvý riadok), vybraná prvá rozpozeraná epizóda. */
    @Test
    fun homeContinue() = homeSnapshot("home_continue", focus = hasClickAction() to 1, withEpisodes = true)

    /**
     * Riadok Pozrieť neskôr (bez Pokračovať v pozeraní, aby bol hneď pod Naživo);
     * vybraná epizóda bez obrázka (zástupná plocha s názvom).
     */
    @Test
    fun homeWatchLater() = homeSnapshot(
        "home_later",
        focus = (hasClickAction() and hasText("Kapitán Kosmos", substring = true)) to 0,
        withEpisodes = true,
        withContinue = false,
    )

    /** Domov s vybranou prvou obľúbenou reláciou (riadok pod Naživo). */
    @Test
    fun homeFavorites() = homeSnapshot(
        "home_favorites",
        focus = (hasClickAction() and hasText("★", substring = true)) to 1,
    )

    private fun savedEpisodes(): List<SavedEpisode> {
        val episodes = StvrParsers.parseEpisodes(json("episodes_month.json")).first
        return episodes.mapIndexed { i, ep ->
            ep.toSaved(ep.name).copy(
                showTitle = listOf("Duel", "Poirot", "Reportéri", "Kuchyňa", "Hurá do záhrady")[i % 5],
                image = "https://x/ep$i.jpg",
                positionMs = (i + 1) * 4 * 60_000L,
                durationMs = 30 * 60_000L,
            )
        }
    }

    private fun homeSnapshot(
        name: String,
        focus: Pair<SemanticsMatcher, Int>?,
        withEpisodes: Boolean = false,
        withContinue: Boolean = withEpisodes,
    ) {
        val onAir = StvrParsers.parseLive(json("live5f.json"))
        val offAir = StvrParsers.parseLive(json("live5f_offline.json"))
        val programs = mapOf(
            "1" to onAir,
            "2" to onAir.copy(title = "Poirot", start = "12:10", stop = "13:50", image = "https://x/2.jpg"),
            "3" to onAir.copy(title = "Správy STVR", start = "13:00", stop = "13:30", image = "https://x/3.jpg"),
            "15" to onAir.copy(title = "Góly – body – sekundy", start = "12:45", stop = "13:15", image = "https://x/15.jpg"),
        )
        val live = StvrClient.LIVE_CHANNELS.map { (c, name) -> LiveChannel(c, name, programs[c] ?: offAir) }
        val root = fixture("archive_root.html")
        val genres = StvrParsers.parseSection(root, "").children
        val byTitle = genres.associate { it.title to it.path }
        val groups = StvrParsers.parseGroups(root).filter { it.shows.isNotEmpty() }
            .map { if (it.path == null) it.copy(path = byTitle[it.title]) else it }
        val favorites = groups.drop(2).map { it.shows.first() }.take(5)
        val saved = if (withEpisodes) savedEpisodes() else emptyList()
        snap(name, focus) {
            HomeContent(
                live, Load.Ok(groups), genres, { _, _ -> }, {}, { _, _ -> }, {}, {},
                favorites = favorites,
                continueWatching = if (withContinue) saved.take(5) else emptyList(),
                watchLater = saved.drop(5).take(6).mapIndexed { i, ep ->
                    if (i == 1) ep.copy(showTitle = "Kapitán Kosmos", image = "", positionMs = 0) else ep.copy(positionMs = 0)
                },
            )
        }
    }

    @Test
    fun genre() {
        val page = fixture("genre_zabava.html")
        val shows = paged(StvrParsers.parseShowItems(page), hasMore = true) { it.id }
        val subgenres = StvrParsers.parseSection(page, "zabava").children
        val favoriteIds = shows.items.filterIndexed { i, _ -> i % 3 == 1 }.mapTo(HashSet()) { it.id }
        snap("genre", focus = 10) {
            GenreContent("Zábava", subgenres, shows, { _, _ -> }, {}, {}, favoriteIds = favoriteIds)
        }
    }

    @Test
    fun show() {
        val episodes = StvrParsers.parseEpisodes(json("episodes_month.json")).first
        snap("show", focus = 2) {
            ShowContent(
                "Duel", "", paged(episodes, hasMore = true) { it.id }, {}, {}, favorite = true,
                watchLaterIds = setOf(episodes[1].id, episodes[4].id),
                progress = mapOf(episodes[0].id to 0.35f, episodes[2].id to 0.8f),
            )
        }
    }

    /** A–Z s vybraným písmenom A (skupiny po žánroch z uloženej odpovede webu). */
    @Test
    fun letters() {
        val root = fixture("archive_root.html")
        val byTitle = StvrParsers.parseSection(root, "").children.associate { it.title to it.path }
        val groups = StvrParsers.parseGroups(fixture("chunk_root_letter_a.html"))
            .map { if (it.path == null) it.copy(path = byTitle[it.title]) else it }
        snap("letters", focus = 0) {
            BrowseContent("A–Z", StvrClient.LETTERS, "a", {}, Load.Ok(groups), {}, { _, _ -> }, {})
        }
    }

    /** Kalendár: dni novembra 2026, vybraný 17. 11. a jeho epizódy. */
    @Test
    fun calendar() {
        val days = StvrParsers.parseCalendar(json("calendar.json"))
        // Epizóda bez obrázka (zástupná plocha s názvom) sa dá vybrať podľa textu.
        val episodes = StvrParsers.parseEpisodes(json("episodes_day.json")).first
            .mapIndexed { i, ep -> if (i == 2) ep.copy(image = "") else ep }
        snap("calendar", focus = (hasClickAction() and hasText("Rýchlikom", substring = true)) to 0) {
            CalendarContent(
                month = "2026-11", days = Load.Ok(days), selected = "2026-11-17", episodes = Load.Ok(episodes),
                onMonth = {}, onDay = {}, onRetry = {}, onEpisode = {},
                watchLaterIds = setOf(episodes[3].id), progress = mapOf(episodes[1].id to 0.5f),
                today = "2026-11-18",
            )
        }
    }

    @Test
    fun search() {
        val shows = StvrParsers.parseSearch(json("search_full.json")).shows
        snap("search", focus = 3) { SearchContent("duel", {}, {}, paged(shows, hasMore = true) { it.id }, {}, {}) }
    }
}
