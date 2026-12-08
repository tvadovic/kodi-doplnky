package sk.tvadovic.stvr.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Rovnaké prípady ako `tests/test_api.py`, nad tými istými uloženými odpoveďami. */
class StvrParsersTest {

    private val fixtures = File(System.getProperty("stvr.fixtures") ?: "../../tests/fixtures")

    private fun fixture(name: String) = File(fixtures, name).readText(Charsets.UTF_8)
    private fun fixtureJson(name: String): JsonElement = Json.parseToJsonElement(fixture(name))
    private fun json(text: String): JsonElement = Json.parseToJsonElement(text)

    // --- zoznamy relácií

    @Test fun showItemsFromGenrePage() {
        val shows = StvrParsers.parseShowItems(fixture("genre_zabava.html"))
        assertEquals(20, shows.size)
        val first = shows[0]
        assertTrue(first.id.all(Char::isDigit) && first.latestEpisode.all(Char::isDigit))
        assertTrue(first.title.isNotEmpty())
        assertTrue(first.image.startsWith("https://"))
    }

    @Test fun showItemsFromChunkPage() {
        val shows = StvrParsers.parseShowItems(fixture("chunk_zabava_page2.html"))
        assertEquals(20, shows.size)
        assertEquals(
            Show(
                id = "21943",
                latestEpisode = "588773",
                title = "Cena regiónov",
                image = "https://www.stvr.sk/media/a501/image/file/2/1507/cenaregionov-1920x1080.jpg",
            ),
            shows[0],
        )
    }

    @Test fun paging() {
        assertEquals(Paging(121, 2, 20), StvrParsers.parsePaging(fixture("chunk_zabava_page2.html")))
        assertEquals(Paging(121, 1, 20), StvrParsers.parsePaging(fixture("genre_zabava.html")))
        assertEquals(Paging(null, null, null), StvrParsers.parsePaging("<div>nič</div>"))
    }

    @Test fun sectionRootListsGenres() {
        val info = StvrParsers.parseSection(fixture("archive_root.html"), "")
        assertEquals("charindex=001:008&path_url=televizia/archiv", info.baseParams)
        assertEquals("276", info.node)
        val paths = info.children.map { it.path }
        assertEquals(listOf("filmy", "serialy", "zabava"), paths.take(3))
        assertTrue("umenie" in paths)
        assertTrue(SectionLink("sport", "Šport") in info.children)
    }

    @Test fun sectionGenreListsSubgenres() {
        val info = StvrParsers.parseSection(fixture("genre_zabava.html"), "zabava")
        assertEquals("t=08&node=2806", info.baseParams)
        assertTrue(SectionLink("zabava/varenie", "Varenie") in info.children)
        assertTrue(info.children.all { it.path.startsWith("zabava/") })
    }

    @Test fun groupsFromFilteredRoot() {
        val groups = StvrParsers.parseGroups(fixture("chunk_root_letter_a.html"))
        assertEquals("Filmy", groups[0].title)
        assertTrue(groups.all { it.shows.isNotEmpty() })
        val publicistika = groups.first { it.title == "Publicistika" }
        assertTrue(publicistika.hasMore)
        assertEquals("publicistika", publicistika.path)
        assertTrue(groups.flatMap { it.shows }.none { it.title == "Zobraziť viac" })
    }

    @Test fun groupsFromArchiveRoot() {
        val groups = StvrParsers.parseGroups(fixture("archive_root.html")).filter { it.shows.isNotEmpty() }
        assertEquals("Odporúčame", groups[0].title)
        assertEquals(5, groups[0].shows.size)
        assertEquals("filmy", groups.first { it.title == "Filmy" }.path)
        assertTrue(groups.none { it.title == "Hero" })
    }

    @Test fun groupsFromDateFilter() {
        val groups = StvrParsers.parseGroups(fixture("chunk_root_date.html"))
        assertTrue(groups.isNotEmpty() && groups.all { it.title.isNotEmpty() })
    }

    // --- epizódy

    @Test fun episodesMonth() {
        val (episodes, total) = StvrParsers.parseEpisodes(fixtureJson("episodes_month.json"))
        assertEquals(12, total)
        assertEquals(12, episodes.size)
        val ep = episodes[0]
        assertEquals("630608", ep.id)
        assertEquals("2026-11-17", ep.date)
        assertEquals("Vedomostná súťaž s jedným moderátorom a dvoma hráčmi.", ep.plot)
        assertTrue(ep.cc && ep.hd)
        assertEquals("22948", ep.series)
    }

    @Test fun episodesPagedTotal() {
        val (episodes, total) = StvrParsers.parseEpisodes(fixtureJson("episodes_all_page.json"))
        assertEquals(2173, total)
        assertEquals(5, episodes.size)
    }

    @Test fun episodesInvalid() {
        assertFailsWith<ApiException> { StvrParsers.parseEpisodes(json("[]")) }
    }

    @Test fun episodesOfDay() {
        val (episodes, total) = StvrParsers.parseEpisodes(fixtureJson("episodes_day.json"))
        assertEquals(48, total)
        assertEquals(6, episodes.size)
        assertEquals(episodes.map { it.air }.sorted(), episodes.map { it.air })
        assertTrue(episodes.all { it.date == "2026-11-17" })
    }

    // --- stream

    @Test fun stream() {
        val info = StvrParsers.parseStream(fixtureJson("archive5f.json"))
        assertTrue(info.hls.endsWith("playlist.m3u8?auth=<TOKEN>"))
        assertTrue(info.dash.endsWith("manifest.mpd?auth=<TOKEN>"))
        assertEquals(29 * 60 + 21, info.durationSeconds)
        assertEquals("sk", info.subtitles[0].lang)
        assertTrue(info.subtitles[0].src.startsWith("https://www.stvr.sk/plain/webvtt/"))
    }

    @Test fun streamMissingClip() {
        assertFailsWith<NotAvailableException> { StvrParsers.parseStream(fixtureJson("archive5f_missing.json")) }
    }

    @Test fun streamWithoutSources() {
        assertFailsWith<NotAvailableException> {
            StvrParsers.parseStream(json("""{"clip": {"title": "x", "sources": []}}"""))
        }
    }

    @Test fun parseLength() {
        val cases = mapOf("00:29:21" to 1761, "01:00:00" to 3600, "45:10" to 2710, "" to 0, null to 0, "x" to 0)
        for ((value, seconds) in cases) assertEquals(seconds, StvrParsers.parseLength(value), "$value")
    }

    @Test fun hlsMasterAndPick() {
        val variants = StvrParsers.parseHlsMaster(fixture("master.m3u8"), "https://n11.stv.livebox.sk/x/playlist.m3u8")
        assertEquals(listOf(1080, 720, 480, 360), variants.map { it.height })
        assertTrue(variants[0].url.startsWith("https://n11.stv.livebox.sk/vod/"))
        assertEquals(720, StvrParsers.pickVariant(variants, 720)?.height)
        assertEquals(480, StvrParsers.pickVariant(variants, 600)?.height)
        assertEquals(360, StvrParsers.pickVariant(variants, 100)?.height)
        assertNull(StvrParsers.pickVariant(emptyList(), 720))
    }

    @Test fun hlsMasterRelativeUrls() {
        val text = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1,RESOLUTION=640x360\nlow/index.m3u8\n"
        val variants = StvrParsers.parseHlsMaster(text, "https://h/a/b/playlist.m3u8")
        assertEquals("https://h/a/b/low/index.m3u8", variants[0].url)
    }

    // --- naživo

    @Test fun liveProgram() {
        val info = StvrParsers.parseLive(fixtureJson("live5f.json"))
        assertTrue(info.hls.endsWith("stv1-mob.smil/playlist.m3u8?auth=<TOKEN>"))
        assertEquals("Dámsky klub", info.title)          // titleorig, nie "… - od 12:28"
        assertEquals("12:25" to "13:55", info.start to info.stop)
        assertTrue(info.plot.startsWith("Radosti a starosti"))
        assertTrue(info.image.endsWith("dk-2026.jpg"))
        assertEquals(0, info.durationSeconds)
    }

    @Test fun liveOfflineChannel() {
        val info = StvrParsers.parseLive(fixtureJson("live5f_offline.json"))
        assertTrue(info.hls.isNotEmpty())
        assertEquals(Triple("", "", ""), Triple(info.title, info.start, info.image))
    }

    @Test fun liveFullQuality() {
        val base = "https://n14.stv.livebox.sk/stv-tv/_definst_/"
        assertEquals(base + "stv1.smil/playlist.m3u8?auth=x",
            StvrParsers.liveFullQuality(base + "stv1-mob.smil/playlist.m3u8?auth=x"))
        assertEquals(base + "stv4.smil/playlist.m3u8", StvrParsers.liveFullQuality(base + "stv4-lq.smil/playlist.m3u8"))
        assertEquals(base + "stv1.smil/playlist.m3u8", StvrParsers.liveFullQuality(base + "stv1.smil/playlist.m3u8"))
    }

    @Test fun liveMasterHasFullHd() {
        val variants = StvrParsers.parseHlsMaster(fixture("live_master.m3u8"), "https://n14.stv.livebox.sk/x/playlist.m3u8")
        assertEquals(1080, variants.first().height)
    }

    // --- vyhľadávanie a kalendár

    @Test fun searchFullSkipsShowsWithoutArchive() {
        val data = fixtureJson("search_full.json")
        val result = StvrParsers.parseSearch(data)
        val hits = data.jsonObject["blocks"]!!.jsonObject["video_series"]!!.jsonObject["hits"]!!.jsonArray
        assertTrue(result.shows.size < hits.size)   // /televizia/program/… bez archívu sú vynechané
        assertTrue(result.shows.all { s -> s.id.all(Char::isDigit) })
        assertEquals(210, result.total)
        assertEquals(40, result.nextOffset)
    }

    @Test fun searchLite() {
        val result = StvrParsers.parseSearch(fixtureJson("search_lite.json"))
        assertEquals(listOf("Duel", "Duel šampiónov", "Duel junior"), result.shows.map { it.title })
        assertEquals("14126", result.shows[0].id)
        assertNull(result.nextOffset)
    }

    @Test fun searchLiteMultipleBlocks() {
        assertTrue(StvrParsers.parseSearch(fixtureJson("search_lite_multi.json")).shows.isNotEmpty())
    }

    @Test fun calendar() {
        val days = StvrParsers.parseCalendar(fixtureJson("calendar.json"))
        assertEquals("2026-11-18", days.first())
        assertEquals("2026-11-01", days.last())
        assertEquals(emptyList(), StvrParsers.parseCalendar(JsonObject(emptyMap())))
    }

    @Test fun htmlUnescape() {
        assertEquals("a & b „c“ é", StvrParsers.text("<b>a &amp; b</b> &bdquo;c&ldquo; &#233;"))
    }

    @Test fun memoryCacheTtl() {
        var now = 0L
        val cache = MemoryCache { now }
        cache.set("k", "v")
        assertEquals("v", cache.get("k", 10))
        now = 11_000
        assertNull(cache.get("k", 10))
    }
}
