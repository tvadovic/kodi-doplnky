package sk.tvadovic.stvr.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URL

/**
 * Parsery neoficiálneho API archívu STVR, prepis `plugin.video.stvr/resources/lib/api.py`.
 *
 * Všetko, čo závisí od podoby webu stvr.sk, je v tomto súbore a v [StvrClient].
 * Popis rozhrania: `plugin.video.stvr/docs/API.md`.
 */
object StvrParsers {

    const val ARCHIVE_PATH = "/televizia/archiv"

    private val RE_SERIES_ID = Regex("""data-series-id="(\d+)"""")
    private val RE_HREF_IDS = Regex("""href="/televizia/archiv/(\d+)/(\d+)"""")
    private val RE_ITEM_NAME = Regex("""data-item-name="([^"]*)"""")
    private val RE_IMG = Regex("""<img[^>]*\ssrc="([^"]+)"""")
    private val RE_GROUP_TITLE = Regex("""data-item-list-name="([^"]*)"""")
    private val RE_MORE = Regex(
        """href="(/televizia/archiv/[^"?]+)(?:\?[^"]*)?"\s+data-item-name="Zobraziť viac"""")
    private val RE_NAV = Regex(
        """<a\s+class="filter-carousel__slide[^"]*"[^>]*?href="(/televizia/archiv/[^"]+)"""" +
            """[^>]*?data-datalayer-item="([^"]*)"""")
    private val RE_BASE_PARAMS = Regex("""data-chunk-base-params="([^"]*)"""")
    private val RE_NODE = Regex("""id="tv-archiv-results"[^>]*?data-archive-node="(\d+)"""")
    private val RE_SCROLL = Regex("""<div data-infinite-scroll\s([^>]*)>""")
    private val RE_ATTR = Regex("""data-([a-z-]+)="([^"]*)"""")
    private val RE_ARCHIVE_URI = Regex("""/televizia/archiv/(\d+)/(\d+)""")
    private val RE_TAG = Regex("<[^>]+>")
    private val RE_SPACES = Regex("[ \\t]+")
    private val RE_RESOLUTION = Regex("""RESOLUTION=\d+x(\d+)""")
    private val RE_BANDWIDTH = Regex("""BANDWIDTH=(\d+)""")
    private val RE_LIVE_LOW = Regex("""-(?:mob|lq)(\.smil/)""")

    // ------------------------------------------------------------ pomocné ---

    /** Odstráni HTML značky a entity, zjednoduší medzery. */
    fun text(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        return RE_SPACES.replace(Html.unescape(RE_TAG.replace(value, "")), " ").trim()
    }

    private fun text(value: JsonElement?) = text(value.str())

    /** Hodnota JSON ako text; null, chýbajúca hodnota, objekt alebo pole → "". */
    internal fun JsonElement?.str(): String = when (this) {
        null, JsonNull -> ""
        is JsonPrimitive -> content
        else -> ""
    }

    private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.arr(): List<JsonElement> = (this as? JsonArray) ?: emptyList()

    private fun airDate(air: String) = air.take(10)

    // ----------------------------------------------------------- relácie ---

    /**
     * Relácie z HTML (stránka žánru, chunk alebo jedna skupina).
     * Duplicitné showId (rovnaká relácia vo viacerých skupinách) vynechá.
     */
    fun parseShowItems(fragment: String): List<Show> {
        val shows = mutableListOf<Show>()
        val seen = mutableSetOf<String>()
        val starts = RE_SERIES_ID.findAll(fragment).map { it.range.first }.toList() + fragment.length
        for ((begin, end) in starts.zipWithNext()) {
            val chunk = fragment.substring(begin, end)
            val showId = RE_SERIES_ID.find(chunk)!!.groupValues[1]
            val href = RE_HREF_IDS.find(chunk)
            val name = RE_ITEM_NAME.find(chunk)
            if (href == null || name == null || showId in seen) continue
            seen += showId
            val img = RE_IMG.find(chunk)
            shows += Show(
                id = showId,
                latestEpisode = href.groupValues[2],
                title = text(name.groupValues[1]),
                image = img?.let { Html.unescape(it.groupValues[1]) } ?: "",
            )
        }
        return shows
    }

    /** Z kontajnera `data-infinite-scroll` vráti (rows-all, page, page-limit). */
    fun parsePaging(fragment: String): Paging {
        val m = RE_SCROLL.find(fragment) ?: return Paging(null, null, null)
        val attrs = RE_ATTR.findAll(m.groupValues[1]).associate { it.groupValues[1] to it.groupValues[2] }
        return Paging(
            attrs["rows-all"]?.toIntOrNull(),
            attrs["page"]?.toIntOrNull(),
            attrs["page-limit"]?.toIntOrNull(),
        )
    }

    /**
     * Zo stránky `/televizia/archiv/{path}` vytiahne konfiguráciu chunku a podsekcie.
     * Pre koreň (`path == ""`) sú podsekcie žánre, pre žáner jeho podžánre.
     */
    fun parseSection(pageHtml: String, path: String): Section {
        val base = RE_BASE_PARAMS.find(pageHtml)
        val node = RE_NODE.find(pageHtml)
        val prefix = "$ARCHIVE_PATH/" + if (path.isNotEmpty()) "$path/" else ""
        val depth = prefix.count { it == '/' }
        val children = mutableListOf<SectionLink>()
        val seen = mutableSetOf<String>()
        for (m in RE_NAV.findAll(pageHtml)) {
            val href = m.groupValues[1].substringBefore('?').trimEnd('/')
            if (!href.startsWith(prefix) || href.count { it == '/' } != depth || href in seen) continue
            seen += href
            children += SectionLink(href.substring(ARCHIVE_PATH.length + 1), text(m.groupValues[2]))
        }
        return Section(
            baseParams = base?.let { Html.unescape(it.groupValues[1]) } ?: "",
            node = node?.groupValues?.get(1) ?: "",
            children = children,
        )
    }

    /** Koreň archívu s filtrom vráti relácie zoskupené podľa žánrov. */
    fun parseGroups(fragment: String): List<ShowGroup> =
        fragment.split("<div data-content-list=\"list\"").drop(1).mapNotNull { part ->
            val title = RE_GROUP_TITLE.find(part) ?: return@mapNotNull null
            val more = RE_MORE.find(part)
            ShowGroup(
                title = text(title.groupValues[1]),
                path = more?.groupValues?.get(1)?.substring(ARCHIVE_PATH.length + 1),
                hasMore = more != null,
                shows = parseShowItems(part),
            )
        }

    // ----------------------------------------------------------- epizódy ---

    /** JSON `/json/tv/archiv` → (epizódy, celkový počet alebo null). */
    fun parseEpisodes(data: JsonElement): Pair<List<Episode>, Int?> {
        val root = data.obj() ?: throw ApiException("Neočakávaná odpoveď zoznamu epizód")
        val episodes = root["program"].arr().mapNotNull { el ->
            val item = el.obj() ?: return@mapNotNull null
            val id = item["ID"].str()
            if (id.isEmpty() || id == "0") return@mapNotNull null
            Episode(
                id = id,
                name = text(item["name"]),
                subtitle = text(item["subtitle"]),
                air = item["air"].str(),
                date = airDate(item["air"].str()),
                plot = text(item["description"]).ifEmpty { text(item["synopsis"]) },
                image = item["image"].str(),
                series = item["series"].str().let { if (it == "0") "" else it },
                hd = item["video_quality"].str() == "HD",
                cc = item["accessibility_cc"].str() == "Y",
                availableUntil = airDate(item["license"].str()),
            )
        }
        val total = root["paging"].obj()?.get("results").str().toIntOrNull()
        return episodes to total
    }

    /** `00:29:21` → 1761 sekúnd; nesprávny formát → 0. */
    fun parseLength(value: String?): Int {
        val parts = (value ?: "").split(":").map { it.trim().toIntOrNull() ?: return 0 }
        return parts.fold(0) { acc, part -> acc * 60 + part }
    }

    /** JSON `archive5f.json` → stream. Bez clipu alebo zdrojov vyhodí [NotAvailableException]. */
    fun parseStream(data: JsonElement): Stream {
        val clip = data.obj()?.get("clip").obj() ?: throw NotAvailableException("Epizóda nemá clip")
        var hls = ""
        var dash = ""
        for (source in clip["sources"].arr()) {
            val src = source.obj() ?: continue
            val kind = src["type"].str().lowercase()
            if ("mpegurl" in kind && hls.isEmpty()) hls = src["src"].str()
            else if ("dash" in kind && dash.isEmpty()) dash = src["src"].str()
        }
        if (hls.isEmpty() && dash.isEmpty()) throw NotAvailableException("Epizóda nemá zdroje videa")
        val subtitles = clip["subtitles"].obj()?.get("tracks").arr().mapNotNull { el ->
            val track = el.obj() ?: return@mapNotNull null
            val src = track["src"].str()
            if (src.isEmpty()) null else Subtitle(track["lang"].str(), track["label"].str(), src)
        }
        return Stream(
            hls = hls,
            dash = dash,
            subtitles = subtitles,
            title = text(clip["title"]),
            plot = text(clip["description"]),
            image = clip["image"].str(),
            durationSeconds = parseLength(clip["length"].str()),
        )
    }

    /**
     * JSON `live5f.json` → stream kanála a práve vysielaný program.
     * Mimo vysielania (Live O, NR SR…) clip nemá program: chýba title a dateTimeStart == dateTimeStop.
     */
    fun parseLive(data: JsonElement): Stream {
        val info = parseStream(data)
        val clip = data.obj()!!["clip"].obj()!!
        val start = clip["dateTimeStart"].str()
        val stop = clip["dateTimeStop"].str()
        val hasProgram = clip["title"].str().isNotEmpty() && start != stop
        return info.copy(
            title = if (hasProgram) text(clip["titleorig"]).ifEmpty { info.title } else "",
            plot = if (hasProgram) info.plot else "",
            start = if (hasProgram) start.slice(11, 16) else "",
            stop = if (hasProgram) stop.slice(11, 16) else "",
            durationSeconds = 0,
            image = if ("placeholder" in info.image) "" else info.image,
        )
    }

    private fun String.slice(from: Int, to: Int) =
        if (length <= from) "" else substring(from, minOf(to, length))

    /**
     * Web dáva live HLS len do 480p (`stv1-mob.smil`, Šport `stv4-lq.smil`). Ten istý server
     * s tým istým tokenom má aj `stv1.smil` do 1080p. Neznámu URL vráti nezmenenú.
     */
    fun liveFullQuality(url: String): String = RE_LIVE_LOW.replaceFirst(url, "$1")

    /** HLS master playlist → varianty zoradené od najvyššej kvality. */
    fun parseHlsMaster(text: String, baseUrl: String): List<Variant> {
        val variants = mutableListOf<Variant>()
        var pending: Pair<Int, Int>? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val height = RE_RESOLUTION.find(line)?.groupValues?.get(1)?.toInt() ?: 0
                val bandwidth = RE_BANDWIDTH.find(line)?.groupValues?.get(1)?.toInt() ?: 0
                pending = height to bandwidth
            } else if (line.isNotEmpty() && !line.startsWith("#") && pending != null) {
                variants += Variant(pending.first, pending.second, urljoin(baseUrl, line))
                pending = null
            }
        }
        return variants.sortedWith(compareByDescending<Variant> { it.height }.thenByDescending { it.bandwidth })
    }

    /** Ako Python `urljoin`; `java.net.URI` by odmietol znaky, ktoré tokeny STVR obsahujú. */
    @Suppress("DEPRECATION")
    private fun urljoin(base: String, url: String): String =
        if (url.startsWith("http://") || url.startsWith("https://")) url else URL(URL(base), url).toString()

    /** Najlepší variant, ktorý nepresahuje [maxHeight] (inak najnižší). */
    fun pickVariant(variants: List<Variant>, maxHeight: Int): Variant? {
        if (variants.isEmpty()) return null
        return variants.firstOrNull { it.height in 1..maxHeight } ?: variants.last()
    }

    // ------------------------------------------------- hľadanie, kalendár ---

    /** JSON `/json/search/full` (alebo lite) → relácie s archívom, celkovo, ďalší offset. */
    fun parseSearch(data: JsonElement): SearchResult {
        val root = data.obj()
        val block = root?.get("blocks").obj()?.get("video_series").obj()
        val hits = block?.get("hits").arr()
        val shows = hits.mapNotNull { el ->
            val hit = el.obj() ?: return@mapNotNull null
            val m = RE_ARCHIVE_URI.find(hit["uri"].str())
                ?: RE_ARCHIVE_URI.find(hit["latest_episode_uri"].str())
                ?: return@mapNotNull null   // relácia bez archívu (/televizia/program/…)
            Show(
                id = m.groupValues[1],
                latestEpisode = m.groupValues[2],
                title = text(hit["name"]),
                plot = text(hit["description"]),
                image = hit["thumbnail"].str(),
            )
        }
        fun num(value: JsonElement?): Int? = value.str().ifEmpty { "0" }.toIntOrNull()
        val total = num(block?.get("total"))
        val more = num(block?.get("more"))
        val offset = num(root?.get("offset"))
        if (total == null || more == null || offset == null) return SearchResult(shows, shows.size, null)
        val nextOffset = if (more > 0 && hits.isNotEmpty()) offset + hits.size else null
        return SearchResult(shows, total, nextOffset)
    }

    /** JSON kalendára → dátumy `YYYY-MM-DD` (najnovšie prvé). */
    fun parseCalendar(data: JsonElement): List<String> {
        val days = data.obj()?.get("calendar").obj()?.get("days").obj() ?: return emptyList()
        return days.filter { (_, v) -> v.isTruthy() }.keys.map { it.take(10) }.sortedDescending()
    }

    private fun JsonElement.isTruthy(): Boolean = when (this) {
        JsonNull -> false
        is JsonPrimitive -> content.isNotEmpty() && content != "0" && content != "false"
        is JsonObject -> isNotEmpty()
        is JsonArray -> isNotEmpty()
    }
}

/** Minimálny `html.unescape`: číselné entity a pomenované entity, ktoré web STVR používa. */
internal object Html {
    private val RE_ENTITY = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|[a-zA-Z][a-zA-Z0-9]*);")
    private val NAMED = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "ndash" to "–", "mdash" to "—", "hellip" to "…", "bdquo" to "„", "ldquo" to "“",
        "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’", "sbquo" to "‚", "laquo" to "«",
        "raquo" to "»", "copy" to "©", "reg" to "®", "deg" to "°", "euro" to "€", "times" to "×",
    )

    fun unescape(value: String): String {
        if ('&' !in value) return value
        return RE_ENTITY.replace(value) { m ->
            val name = m.groupValues[1]
            val code = when {
                name.startsWith("#x") || name.startsWith("#X") -> name.substring(2).toIntOrNull(16)
                name.startsWith("#") -> name.substring(1).toIntOrNull()
                else -> null
            }
            when {
                code != null && Character.isValidCodePoint(code) -> String(Character.toChars(code))
                code != null -> m.value
                else -> NAMED[name] ?: m.value
            }
        }
    }
}
