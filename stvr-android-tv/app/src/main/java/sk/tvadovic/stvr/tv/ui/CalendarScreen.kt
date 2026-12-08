package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sk.tvadovic.stvr.core.Episode
import sk.tvadovic.stvr.tv.ContinueWatching
import sk.tvadovic.stvr.tv.Library
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.SavedEpisode
import sk.tvadovic.stvr.tv.Stvr
import sk.tvadovic.stvr.tv.WatchLater
import sk.tvadovic.stvr.tv.toSaved
import java.util.Calendar
import java.util.GregorianCalendar

class CalendarViewModel : ViewModel() {
    var month by mutableStateOf(Library.today().take(7))
        private set
    var days by mutableStateOf<Load<List<String>>>(Load.Loading)
        private set
    var selected by mutableStateOf<String?>(null)
        private set
    var episodes by mutableStateOf<Load<List<Episode>>>(Load.Loading)
        private set

    init {
        loadMonth(month)
    }

    /** Dni mesiaca `YYYY-MM` s vysielaním v archíve; vyberie najnovší deň. */
    fun loadMonth(value: String) {
        month = value
        days = Load.Loading
        selected = null
        episodes = Load.Loading
        viewModelScope.launch(Dispatchers.IO) {
            val result = try {
                Stvr.client.calendar(value)
            } catch (e: Exception) {
                if (month == value) days = Load.Error(e)
                return@launch
            }
            if (month != value) return@launch
            days = Load.Ok(result)
            val newest = result.firstOrNull()
            if (newest != null) selectDay(newest) else episodes = Load.Ok(emptyList())
        }
    }

    fun selectDay(day: String) {
        selected = day
        episodes = Load.Loading
        viewModelScope.launch(Dispatchers.IO) {
            val result = try {
                Load.Ok(Stvr.client.dayEpisodes(day))
            } catch (e: Exception) {
                Load.Error(e)
            }
            if (selected == day) episodes = result
        }
    }

    fun retry() {
        val day = selected
        if (days is Load.Error || day == null) loadMonth(month) else selectDay(day)
    }
}

@Composable
fun CalendarScreen(onEpisode: (SavedEpisode) -> Unit, vm: CalendarViewModel = viewModel()) {
    val toggleLater = rememberWatchLaterToggle()
    CalendarContent(
        month = vm.month,
        days = vm.days,
        selected = vm.selected,
        episodes = vm.episodes,
        onMonth = vm::loadMonth,
        onDay = vm::selectDay,
        onRetry = vm::retry,
        onEpisode = { ep -> onEpisode(ContinueWatching[ep.id] ?: ep.toSaved(ep.name)) },
        watchLaterIds = WatchLater.items.mapTo(HashSet()) { it.id },
        progress = ContinueWatching.items.mapNotNull { e -> e.progress?.let { e.id to it } }.toMap(),
        onToggleWatchLater = { toggleLater(it.toSaved(it.name)) },
    )
}

/**
 * Kalendár: dni mesiaca s vysielaním (najnovšie vľavo, na konci staršie mesiace)
 * a mriežka epizód vybraného dňa podľa času vysielania.
 */
@Composable
fun CalendarContent(
    month: String,
    days: Load<List<String>>,
    selected: String?,
    episodes: Load<List<Episode>>,
    onMonth: (String) -> Unit,
    onDay: (String) -> Unit,
    onRetry: () -> Unit,
    onEpisode: (Episode) -> Unit,
    watchLaterIds: Set<String> = emptySet(),
    progress: Map<String, Float> = emptyMap(),
    onToggleWatchLater: (Episode) -> Unit = {},
    today: String = Library.today(),
) {
    val resources = LocalResources.current
    val names = remember(resources) {
        DayNames(
            short = resources.getStringArray(R.array.weekdays_short).toList(),
            long = resources.getStringArray(R.array.weekdays_long).toList(),
            months = resources.getStringArray(R.array.months).toList(),
            today = resources.getString(R.string.today),
            yesterday = resources.getString(R.string.yesterday),
        )
    }
    val calendarLabel = stringResource(R.string.calendar)
    val ccLabel = stringResource(R.string.subtitles)
    var focused by remember(selected) { mutableStateOf<Episode?>(null) }
    val dayTitle = selected?.let { names.long(it, today) }.orEmpty()
    val ep = focused
    val hero = if (ep != null) {
        HeroInfo(
            label = listOf(calendarLabel, dayTitle).joinToString("  ·  "),
            title = ep.name,
            meta = listOfNotNull(
                airTime(ep),
                ep.subtitle.takeIf { it.isNotEmpty() && it != ep.name },
                "HD".takeIf { ep.hd },
                ccLabel.takeIf { ep.cc },
            ).joinToString("  ·  "),
            plot = ep.plot,
            image = ep.image,
        )
    } else {
        HeroInfo(
            label = calendarLabel,
            title = dayTitle.ifEmpty { names.month(month) },
            image = (episodes as? Load.Ok)?.value?.lastOrNull { it.image.isNotEmpty() }?.image.orEmpty(),
        )
    }
    val dayList = (days as? Load.Ok)?.value.orEmpty()
    val first = rememberInitialFocus(days is Load.Ok)
    val older = shiftMonth(month, -1)
    val newer = shiftMonth(month, 1).takeIf { it <= today.take(7) }

    GridScreen(
        hero = hero,
        heroHeight = 150.dp,
        header = {
            ChipRow {
                if (newer != null) {
                    item(key = "newer") { Chip("← " + names.month(newer), onClick = { onMonth(newer) }) }
                }
                items(dayList, key = { it }) { day ->
                    Chip(
                        names.short(day, today),
                        onClick = { onDay(day) },
                        selected = day == selected,
                        modifier = if (day == selected) Modifier.focusRequester(first) else Modifier,
                    )
                }
                item(key = "older") {
                    Chip(
                        names.month(older) + " →",
                        onClick = { onMonth(older) },
                        modifier = if (dayList.isEmpty()) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
        },
    ) {
        val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
        when {
            days is Load.Error -> item(span = full) { ErrorBox(days.error, onRetry) }
            episodes is Load.Error -> item(span = full) { ErrorBox(episodes.error, onRetry) }
            episodes is Load.Loading -> item(span = full) { LoadingText(start = 0.dp) }
            episodes is Load.Ok && episodes.value.isEmpty() -> item(span = full) {
                MessageText(stringResource(R.string.empty), start = 0.dp)
            }
            episodes is Load.Ok -> items(episodes.value, key = { it.id }) { episode ->
                EpisodeGridCard(
                    episode,
                    title = listOfNotNull(airTime(episode), episode.name).joinToString("  "),
                    subtitle = episode.subtitle.takeIf { it != episode.name }.orEmpty(),
                    fallbackImage = "",
                    placeholderTitle = episode.name,
                    watchLater = episode.id in watchLaterIds,
                    progress = progress[episode.id],
                    onClick = { onEpisode(episode) },
                    onFocus = { focused = episode },
                    onLongClick = { onToggleWatchLater(episode) },
                )
            }
        }
    }
}

/** Čas vysielania `HH:MM` z `YYYY-MM-DD HH:MM:SS`. */
private fun airTime(ep: Episode): String? = ep.air.takeIf { it.length >= 16 }?.substring(11, 16)

/** `2026-11` posunutý o [delta] mesiacov. */
fun shiftMonth(month: String, delta: Int): String {
    val y = month.take(4).toIntOrNull() ?: return month
    val m = month.drop(5).take(2).toIntOrNull() ?: return month
    val index = y * 12 + (m - 1) + delta
    return "%04d-%02d".format(index / 12, index % 12 + 1)
}

/** Slovenské názvy dní a mesiacov pre kalendár. */
class DayNames(
    private val short: List<String>,
    private val long: List<String>,
    private val months: List<String>,
    private val today: String,
    private val yesterday: String,
) {
    private fun calendar(day: String): Calendar? {
        val parts = day.split("-").mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) return null
        return GregorianCalendar(parts[0], parts[1] - 1, parts[2])
    }

    /** Pondelok = 0 … nedeľa = 6. */
    private fun weekday(day: String): Int? =
        calendar(day)?.let { (it.get(Calendar.DAY_OF_WEEK) + 5) % 7 }

    private fun isYesterday(day: String, todayIso: String): Boolean {
        val c = calendar(todayIso) ?: return false
        c.add(Calendar.DAY_OF_MONTH, -1)
        return "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)) == day
    }

    /** Štítok dňa: Dnes, Včera, inak `Po 7. 12.` */
    fun short(day: String, todayIso: String): String = when {
        day == todayIso -> today
        isYesterday(day, todayIso) -> yesterday
        else -> {
            val wd = weekday(day)?.let { short.getOrNull(it) }.orEmpty()
            val date = formatDate(day).substringBeforeLast(" ")
            "$wd $date".trim()
        }
    }

    /** Nadpis dňa: `Dnes · 8. 12. 2026` alebo `Utorok 17. 11. 2026`. */
    fun long(day: String, todayIso: String): String = when {
        day == todayIso -> "$today  ·  ${formatDate(day)}"
        isYesterday(day, todayIso) -> "$yesterday  ·  ${formatDate(day)}"
        else -> "${weekday(day)?.let { long.getOrNull(it) }.orEmpty()} ${formatDate(day)}".trim()
    }

    /** `2026-11` → `November 2026`. */
    fun month(month: String): String {
        val m = month.drop(5).take(2).toIntOrNull() ?: return month
        return "${months.getOrNull(m - 1).orEmpty()} ${month.take(4)}".trim()
    }
}
