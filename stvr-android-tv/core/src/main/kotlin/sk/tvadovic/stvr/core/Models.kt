package sk.tvadovic.stvr.core

/** Chyba komunikácie so STVR alebo neočakávaný formát odpovede. */
open class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Server odmietol požiadavku (HTTP 403/451), typicky mimo SR. */
class GeoBlockedException(message: String) : ApiException(message)

/** Epizóda nemá dostupný stream (neexistuje, geoblokácia, licencia). */
class NotAvailableException(message: String) : ApiException(message)

/** Relácia (showId = `data-series-id`). */
data class Show(
    val id: String,
    val latestEpisode: String,
    val title: String,
    val image: String,
    val plot: String = "",
)

/** Žáner alebo podžáner, napr. `zabava/varenie`. */
data class SectionLink(val path: String, val title: String)

/** Konfigurácia sekcie archívu: parametre chunku a podsekcie. */
data class Section(val baseParams: String, val node: String, val children: List<SectionLink>)

/** Skupina relácií jedného žánru na koreni archívu s filtrom. */
data class ShowGroup(val title: String, val path: String?, val hasMore: Boolean, val shows: List<Show>)

data class Paging(val rowsAll: Int?, val page: Int?, val pageLimit: Int?)

data class Episode(
    val id: String,
    val name: String,
    val subtitle: String,
    val air: String,
    val date: String,
    val plot: String,
    val image: String,
    val series: String,
    val hd: Boolean,
    val cc: Boolean,
    val availableUntil: String,
)

data class Subtitle(val lang: String, val label: String, val src: String)

/**
 * Stream epizódy alebo živého kanála. URL obsahujú token platný asi 2 hodiny,
 * preto sa nikdy nekešujú. Pri živom vysielaní sú vyplnené aj [start] a [stop].
 */
data class Stream(
    val hls: String,
    val dash: String,
    val subtitles: List<Subtitle>,
    val title: String,
    val plot: String,
    val image: String,
    val durationSeconds: Int,
    val start: String = "",
    val stop: String = "",
)

data class Variant(val height: Int, val bandwidth: Int, val url: String)

data class SearchResult(val shows: List<Show>, val total: Int, val nextOffset: Int?)

/** Stránka zoznamu: položky a či existuje ďalšia stránka. */
data class Page<T>(val items: List<T>, val hasMore: Boolean)
