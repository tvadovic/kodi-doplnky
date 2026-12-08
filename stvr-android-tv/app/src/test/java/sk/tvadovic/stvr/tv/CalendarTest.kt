package sk.tvadovic.stvr.tv

import org.junit.Assert.assertEquals
import org.junit.Test
import sk.tvadovic.stvr.tv.ui.DayNames
import sk.tvadovic.stvr.tv.ui.parseFilter
import sk.tvadovic.stvr.tv.ui.shiftMonth

class CalendarTest {

    private val names = DayNames(
        short = listOf("Po", "Ut", "St", "Št", "Pi", "So", "Ne"),
        long = listOf("Pondelok", "Utorok", "Streda", "Štvrtok", "Piatok", "Sobota", "Nedeľa"),
        months = listOf("Január", "Február", "Marec", "Apríl", "Máj", "Jún", "Júl", "August",
            "September", "Október", "November", "December"),
        today = "Dnes",
        yesterday = "Včera",
    )

    @Test
    fun dayLabels() {
        assertEquals("Dnes", names.short("2026-12-08", "2026-12-08"))
        assertEquals("Včera", names.short("2026-12-07", "2026-12-08"))
        assertEquals("Ut 17. 11.", names.short("2026-11-17", "2026-12-08"))
        assertEquals("Včera", names.short("2026-11-30", "2026-12-01"))   // cez hranicu mesiaca
        assertEquals("Utorok 17. 11. 2026", names.long("2026-11-17", "2026-12-08"))
        assertEquals("Nedeľa 1. 11. 2026", names.long("2026-11-01", "2026-12-08"))
        assertEquals("Dnes  ·  8. 12. 2026", names.long("2026-12-08", "2026-12-08"))
    }

    @Test
    fun months() {
        assertEquals("November 2026", names.month("2026-11"))
        assertEquals("2026-11", shiftMonth("2026-12", -1))
        assertEquals("2025-12", shiftMonth("2026-01", -1))
        assertEquals("2027-01", shiftMonth("2026-12", 1))
    }

    @Test
    fun filters() {
        assertEquals(mapOf("l" to "a"), parseFilter("l=a"))
        assertEquals(mapOf("content" to "kids"), parseFilter("content=kids"))
        assertEquals(emptyMap<String, String>(), parseFilter(""))
        assertEquals(emptyMap<String, String>(), parseFilter("l="))
    }
}
