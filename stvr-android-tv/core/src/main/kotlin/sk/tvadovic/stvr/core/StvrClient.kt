package sk.tvadovic.stvr.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap

/** Medzipamäť textových odpovedí. [get] vráti null, ak položka chýba alebo je staršia ako [ttlSeconds]. */
interface Cache {
    fun get(key: String, ttlSeconds: Long): String?
    fun set(key: String, value: String)
}

/** Jednoduchá medzipamäť v pamäti procesu. */
class MemoryCache(private val clock: () -> Long = System::currentTimeMillis) : Cache {
    private val entries = ConcurrentHashMap<String, Pair<Long, String>>()

    override fun get(key: String, ttlSeconds: Long): String? {
        val (time, value) = entries[key] ?: return null
        return if (clock() - time <= ttlSeconds * 1000) value else null
    }

    override fun set(key: String, value: String) {
        entries[key] = clock() to value
    }
}

/**
 * Prístup k archívu a živému vysielaniu STVR, prepis triedy `Client` z `api.py`.
 *
 * Všetky metódy sú blokujúce (sieť), volajte ich mimo hlavného vlákna.
 * Stream URL sa nikdy nekešujú: token v nich platí asi 2 hodiny.
 */
class StvrClient(
    private val cache: Cache? = MemoryCache(),
    private val listTtlSeconds: Long = 1800,
    val userAgent: String = DEFAULT_USER_AGENT,
    private val timeoutMillis: Int = 20_000,
) {
    companion object {
        const val BASE_URL = "https://www.stvr.sk"
        const val CHUNK_PATH = "/chunk/tv-archiv"
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (compatible; stvr-android-tv; +https://github.com/tvadovic/kodi-doplnky)"

        /** Hodnoty filtra kanála v archíve. */
        val CHANNELS = listOf("1" to "Jednotka", "2" to "Dvojka", "3" to ":24", "15" to "Šport")

        /** Hodnoty filtra abecedy (`9` = 0-9). */
        val LETTERS = listOf("9" to "0-9") + ('a'..'z').map { "$it" to it.uppercase() }

        /** Živé vysielanie: (c pre `live5f.json`, názov), poradie ako v menu stvr.sk/televizia. */
        val LIVE_CHANNELS = listOf(
            "1" to "Jednotka", "2" to "Dvojka", "3" to ":24", "15" to "Šport",
            "4" to "Live O", "6" to "Live STVR", "5" to "NR SR",
        )

        val FILTER_KEYS = setOf("ch", "l", "date", "content")

        const val TTL_SECTION = 24L * 3600       // base-params a podžánre sa menia zriedka
        const val TTL_DURATION = 30L * 24 * 3600

        private val json = Json { ignoreUnknownKeys = true }

        fun urlencode(params: List<Pair<String, String>>): String =
            params.joinToString("&") { (k, v) -> enc(k) + "=" + enc(v) }

        private fun enc(value: String) = URLEncoder.encode(value, Charsets.UTF_8.name())
    }

    // --------------------------------------------------------------- HTTP ---

    private fun url(path: String, params: String?): String {
        val url = if (path.startsWith("http")) path else BASE_URL + path
        if (params.isNullOrEmpty()) return url
        return url + (if ('?' in url) "&" else "?") + params
    }

    /** Stiahne text. [ttl] > 0 → použije medzipamäť (len pre zoznamy, nikdy pre stream). */
    fun fetch(path: String, params: String? = null, ttl: Long = 0): String {
        val url = url(path, params)
        if (ttl > 0) cache?.get(url, ttl)?.let { return it }
        val conn = try {
            URI(url).toURL().openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw ApiException("Neplatná URL: $url", e)
        }
        val text = try {
            conn.connectTimeout = timeoutMillis
            conn.readTimeout = timeoutMillis
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept-Language", "sk,en;q=0.5")
            val code = conn.responseCode
            if (code == 403 || code == 451) throw GeoBlockedException("HTTP $code: $url")
            if (code !in 200..299) throw ApiException("HTTP $code: $url")
            val charset = Regex("charset=([^;\\s]+)", RegexOption.IGNORE_CASE)
                .find(conn.contentType ?: "")?.groupValues?.get(1)
                ?.let { runCatching { Charset.forName(it.trim('"')) }.getOrNull() }
                ?: Charsets.UTF_8
            conn.inputStream.use { it.readBytes().toString(charset) }
        } catch (e: IOException) {
            throw ApiException("Sieťová chyba: ${e.message} ($url)", e)
        } finally {
            conn.disconnect()
        }
        if (ttl > 0) cache?.set(url, text)
        return text
    }

    fun fetchJson(path: String, params: String? = null, ttl: Long = 0): JsonElement {
        val text = fetch(path, params, ttl)
        return try {
            json.parseToJsonElement(text)
        } catch (e: Exception) {
            throw ApiException("Neplatný JSON z $path", e)
        }
    }

    private fun fetchJson(path: String, params: List<Pair<String, String>>, ttl: Long = 0) =
        fetchJson(path, urlencode(params), ttl)

    // ------------------------------------------------------------ relácie ---

    /** Konfigurácia sekcie archívu: base_params, node, podsekcie (žánre/podžánre). */
    fun section(path: String = ""): Section {
        val page = fetch(StvrParsers.ARCHIVE_PATH + if (path.isNotEmpty()) "/$path" else "", ttl = TTL_SECTION)
        val info = StvrParsers.parseSection(page, path)
        if (info.baseParams.isEmpty()) {
            throw ApiException("Stránka ${path.ifEmpty { "archívu" }} nemá konfiguráciu zoznamu")
        }
        return info
    }

    fun genres(): List<SectionLink> = section("").children

    private fun filterParams(filters: Map<String, String>) =
        filters.filter { (k, v) -> k in FILTER_KEYS && v.isNotEmpty() }.toList()

    /** Relácie žánru/podžánru (s voliteľnými filtrami). */
    fun shows(path: String, filters: Map<String, String> = emptyMap(), page: Int = 1): Page<Show> {
        val base = section(path).baseParams
        val extra = filterParams(filters) + ("page" to page.toString())
        val fragment = fetch(CHUNK_PATH, base + "&" + urlencode(extra), ttl = listTtlSeconds)
        val shows = StvrParsers.parseShowItems(fragment)
        val paging = StvrParsers.parsePaging(fragment)
        val hasMore = if (paging.rowsAll != null && paging.pageLimit != null && paging.pageLimit > 0) {
            page * paging.pageLimit < paging.rowsAll
        } else {
            shows.isNotEmpty() && shows.size >= (paging.pageLimit ?: 20)
        }
        return Page(shows, hasMore)
    }

    /**
     * Úvodná stránka archívu: „Odporúčame“ a ukážky po žánroch (5 relácií na žáner).
     * Skupiny bez relácií s archívom (napr. „Hero“ s odkazmi na /televizia/program) vynechá.
     */
    fun home(): List<ShowGroup> {
        val page = fetch(StvrParsers.ARCHIVE_PATH, ttl = TTL_SECTION)
        val byTitle = StvrParsers.parseSection(page, "").children.associate { it.title to it.path }
        return StvrParsers.parseGroups(page)
            .filter { it.shows.isNotEmpty() }
            .map { g -> if (g.path == null) g.copy(path = byTitle[g.title]) else g }
    }

    /** Koreň archívu s filtrom (písmeno, kanál, dátum…) → skupiny po žánroch. */
    fun filteredGroups(filters: Map<String, String>): List<ShowGroup> {
        val base = section("").baseParams
        val fragment = fetch(CHUNK_PATH, base + "&" + urlencode(filterParams(filters)), ttl = listTtlSeconds)
        val byTitle = genres().associate { it.title to it.path }
        return StvrParsers.parseGroups(fragment).map { g ->
            if (g.path == null) g.copy(path = byTitle[g.title]) else g
        }
    }

    /** Dni mesiaca (`YYYY-MM`), v ktorých je v archíve niečo vysielané. */
    fun calendar(month: String): List<String> {
        val node = section("").node
        val params = mutableListOf("calendar" to "Y", "d" to month)
        if (node.isNotEmpty()) params += "node" to node
        return StvrParsers.parseCalendar(fetchJson("/json/tv/archiv", params, listTtlSeconds))
    }

    // ------------------------------------------------------------ epizódy ---

    /** Epizódy relácie (všetky série), najnovšie prvé. */
    fun episodes(showId: String, page: Int = 1, perPage: Int = 30): Page<Episode> {
        val params = listOf(
            "e" to "1", "archive" to "1", "s" to showId,
            "p" to page.toString(), "l" to perPage.toString(), "o" to "desc",
        )
        val (episodes, total) = StvrParsers.parseEpisodes(fetchJson("/json/tv/archiv", params, listTtlSeconds))
        val hasMore = if (total != null) page * perPage < total else episodes.size >= perPage
        return Page(episodes, hasMore)
    }

    /** Všetky epizódy vysielané v deň `YYYY-MM-DD`, chronologicky. */
    fun dayEpisodes(date: String): List<Episode> {
        val params = listOf("e" to "1", "archive" to "1", "d" to date, "p" to "1", "l" to "500", "o" to "asc")
        return StvrParsers.parseEpisodes(fetchJson("/json/tv/archiv", params, listTtlSeconds)).first
    }

    /** Čerstvý stream epizódy. Nikdy sa nekešuje (token platí ~2 h, možno viazaný na IP). */
    fun stream(episodeId: String): Stream {
        val info = StvrParsers.parseStream(fetchJson("/json/archive5f.json", listOf("id" to episodeId)))
        if (info.durationSeconds > 0) cache?.set("duration:$episodeId", info.durationSeconds.toString())
        return info
    }

    /** Dĺžka epizódy v sekundách. Kešuje sa len číslo, nie odpoveď s tokenom. */
    fun duration(episodeId: String): Int {
        val key = "duration:$episodeId"
        cache?.get(key, TTL_DURATION)?.toIntOrNull()?.let { return it }
        val seconds = try {
            StvrParsers.parseStream(fetchJson("/json/archive5f.json", listOf("id" to episodeId))).durationSeconds
        } catch (e: ApiException) {
            0
        }
        cache?.set(key, seconds.toString())
        return seconds
    }

    // ------------------------------------------------------ živé vysielanie ---

    /** Čerstvý live stream kanála a aktuálny program. Nekešuje sa (token). */
    fun live(channel: String): Stream =
        StvrParsers.parseLive(fetchJson("/json/live5f.json", listOf("c" to channel)))

    /**
     * Live stream pripravený na prehratie: [Stream.hls] je master do 1080p (`stvN.smil`),
     * ak na serveri funguje, inak master z webu (do 480p). DASH pri live vracia 404.
     */
    fun livePlayable(channel: String): Stream {
        val info = live(channel)
        if (info.hls.isEmpty()) throw NotAvailableException("Chýba HLS stream kanála $channel")
        val full = StvrParsers.liveFullQuality(info.hls)
        if (full != info.hls) {
            try {
                if (hlsVariants(full).isNotEmpty()) return info.copy(hls = full)
            } catch (e: ApiException) {
                // ostane master z webu
            }
        }
        return info
    }

    fun hlsVariants(masterUrl: String): List<Variant> =
        StvrParsers.parseHlsMaster(fetch(masterUrl), masterUrl)

    // -------------------------------------------------------- vyhľadávanie ---

    /** Vyhľadá TV relácie s archívom. */
    fun search(query: String, offset: Int = 0): SearchResult {
        val params = mutableListOf("q" to query, "s" to "video_series")
        if (offset > 0) params += "o" to offset.toString()
        return StvrParsers.parseSearch(fetchJson("/json/search/full", params, listTtlSeconds))
    }
}
