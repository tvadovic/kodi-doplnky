package sk.tvadovic.stvr.tv

import android.content.Context
import sk.tvadovic.stvr.core.GeoBlockedException
import sk.tvadovic.stvr.core.MemoryCache
import sk.tvadovic.stvr.core.NotAvailableException
import sk.tvadovic.stvr.core.StvrClient

/** Jeden klient STVR pre celú aplikáciu (zdieľaná medzipamäť zoznamov). */
object Stvr {
    val client: StvrClient by lazy { StvrClient(cache = MemoryCache()) }

    /** Text chyby pre používateľa. */
    fun errorText(context: Context, error: Throwable): String = when (error) {
        is GeoBlockedException -> context.getString(R.string.error_geo)
        is NotAvailableException -> context.getString(R.string.error_not_available)
        else -> context.getString(R.string.error_generic, error.message ?: error.javaClass.simpleName)
    }
}
