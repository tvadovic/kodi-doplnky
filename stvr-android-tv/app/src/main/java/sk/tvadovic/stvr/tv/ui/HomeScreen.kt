package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import sk.tvadovic.stvr.core.ApiException
import sk.tvadovic.stvr.core.SectionLink
import sk.tvadovic.stvr.core.Show
import sk.tvadovic.stvr.core.ShowGroup
import sk.tvadovic.stvr.core.Stream
import sk.tvadovic.stvr.core.StvrClient
import sk.tvadovic.stvr.tv.ContinueWatching
import sk.tvadovic.stvr.tv.Favorites
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.SavedEpisode
import sk.tvadovic.stvr.tv.Stvr
import sk.tvadovic.stvr.tv.WatchLater
import java.util.Calendar

/** Živý kanál a jeho práve vysielaný program (null = ešte nenačítané alebo chyba). */
data class LiveChannel(val channel: String, val name: String, val program: Stream?)

class HomeViewModel : ViewModel() {
    var live by mutableStateOf(StvrClient.LIVE_CHANNELS.map { (c, name) -> LiveChannel(c, name, null) })
        private set
    var groups by mutableStateOf<Load<List<ShowGroup>>>(Load.Loading)
        private set
    var genres by mutableStateOf<List<SectionLink>>(emptyList())
        private set

    init {
        refresh()
    }

    fun refresh() {
        groups = Load.Loading
        viewModelScope.launch(Dispatchers.IO) {
            groups = try {
                Load.Ok(Stvr.client.home())
            } catch (e: Exception) {
                Load.Error(e)
            }
            genres = runCatching { Stvr.client.genres() }.getOrDefault(emptyList())
        }
        viewModelScope.launch(Dispatchers.IO) {
            live = StvrClient.LIVE_CHANNELS.map { (c, name) ->
                async {
                    val program = try { Stvr.client.live(c) } catch (e: ApiException) { null }
                    LiveChannel(c, name, program)
                }
            }.awaitAll()
        }
    }
}

@Composable
fun HomeScreen(
    onLive: (channel: String, name: String) -> Unit,
    onShow: (Show) -> Unit,
    onGenre: (path: String, title: String) -> Unit,
    onSearch: () -> Unit,
    onEpisode: (SavedEpisode) -> Unit,
    onCalendar: () -> Unit,
    onBrowse: (Browse) -> Unit,
    vm: HomeViewModel = viewModel(),
) {
    HomeContent(
        live = vm.live,
        groups = vm.groups,
        genres = vm.genres,
        onLive = onLive,
        onShow = onShow,
        onGenre = onGenre,
        onSearch = onSearch,
        onRetry = vm::refresh,
        favorites = Favorites.shows,
        onToggleFavorite = rememberFavoriteToggle(),
        continueWatching = ContinueWatching.items,
        watchLater = WatchLater.items,
        onEpisode = onEpisode,
        onRemoveContinue = rememberContinueRemove(),
        onToggleWatchLater = rememberWatchLaterToggle(),
        onCalendar = onCalendar,
        onBrowse = onBrowse,
    )
}

/**
 * Domov: náhľad vybranej položky hore, pod ním riadky Pokračovať v pozeraní, Naživo,
 * Pozrieť neskôr, Obľúbené, Odporúčame a žánre.
 */
@Composable
fun HomeContent(
    live: List<LiveChannel>,
    groups: Load<List<ShowGroup>>,
    genres: List<SectionLink>,
    onLive: (channel: String, name: String) -> Unit,
    onShow: (Show) -> Unit,
    onGenre: (path: String, title: String) -> Unit,
    onSearch: () -> Unit,
    onRetry: () -> Unit,
    favorites: List<Show> = emptyList(),
    onToggleFavorite: (Show) -> Unit = {},
    continueWatching: List<SavedEpisode> = emptyList(),
    watchLater: List<SavedEpisode> = emptyList(),
    onEpisode: (SavedEpisode) -> Unit = {},
    onRemoveContinue: (SavedEpisode) -> Unit = {},
    onToggleWatchLater: (SavedEpisode) -> Unit = {},
    onCalendar: () -> Unit = {},
    onBrowse: (Browse) -> Unit = {},
) {
    val favoriteIds = favorites.mapTo(HashSet()) { it.id }
    val favoritesLabel = stringResource(R.string.favorites)
    val liveLabel = stringResource(R.string.live)
    val offAir = stringResource(R.string.off_air)
    val genreLabel = stringResource(R.string.genre)
    val showAll = stringResource(R.string.show_all)
    val genresLabel = stringResource(R.string.genres)
    val continueLabel = stringResource(R.string.continue_watching)
    val laterLabel = stringResource(R.string.watch_later)
    val remainingFormat = stringResource(R.string.remaining)
    val episodeHero = { label: String, ep: SavedEpisode ->
        HeroInfo(
            label = label,
            title = ep.showTitle.ifEmpty { ep.title },
            meta = listOfNotNull(
                ep.title.takeIf { it.isNotEmpty() && it != ep.showTitle },
                formatDate(ep.date).takeIf { it.isNotEmpty() },
                ep.remainingMinutes?.takeIf { ep.positionMs > 0 }?.let { String.format(remainingFormat, it) },
            ).joinToString("  ·  "),
            plot = ep.plot,
            image = ep.image,
        )
    }
    var focusedHero by remember { mutableStateOf<HeroInfo?>(null) }
    val hero = focusedHero ?: live.firstOrNull { it.program?.title?.isNotEmpty() == true }
        ?.let { liveHero(it, liveLabel, offAir) }
        ?: HeroInfo(title = stringResource(R.string.app_name), plot = stringResource(R.string.disclaimer))
    val firstCard = rememberInitialFocus()

    Box(Modifier.fillMaxSize()) {
        Backdrop(hero.image)
        Column(Modifier.fillMaxSize()) {
            TopBar(onSearch, onCalendar, onBrowse)
            HeroText(hero)
            PivotScrolling(pivot = 52.dp) { LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 12.dp, bottom = 400.dp),
            ) {
                if (continueWatching.isNotEmpty()) {
                    cardRow("continue", continueLabel) {
                        items(continueWatching, key = { it.id }) { ep ->
                            EpisodeCard(
                                ep,
                                onClick = { onEpisode(ep) },
                                onFocus = { focusedHero = episodeHero(continueLabel, ep) },
                                onLongClick = { onRemoveContinue(ep) },
                                modifier = if (ep == continueWatching.first()) Modifier.focusRequester(firstCard) else Modifier,
                            )
                        }
                    }
                }
                cardRow("live", liveLabel) {
                    items(live, key = { it.channel }) { ch ->
                        val p = ch.program
                        val onAir = p != null && p.title.isNotEmpty()
                        LiveCard(
                            channel = ch.name,
                            program = if (onAir) p!!.title else if (p != null) offAir else "",
                            time = if (onAir) "${p!!.start} – ${p.stop}" else "",
                            image = p?.image.orEmpty(),
                            progress = if (onAir) liveProgress(p!!.start, p.stop) else null,
                            onClick = { onLive(ch.channel, ch.name) },
                            onFocus = { focusedHero = liveHero(ch, liveLabel, offAir) },
                            modifier = if (continueWatching.isEmpty() && ch == live.first()) {
                                Modifier.focusRequester(firstCard)
                            } else {
                                Modifier
                            },
                        )
                    }
                }
                if (watchLater.isNotEmpty()) {
                    cardRow("later", laterLabel) {
                        items(watchLater, key = { it.id }) { ep ->
                            EpisodeCard(
                                ep,
                                onClick = { onEpisode(ep) },
                                onFocus = { focusedHero = episodeHero(laterLabel, ep) },
                                onLongClick = { onToggleWatchLater(ep) },
                            )
                        }
                    }
                }
                if (favorites.isNotEmpty()) {
                    cardRow("favorites", favoritesLabel) {
                        items(favorites, key = { it.id }) { show ->
                            ShowCard(
                                title = show.title,
                                image = show.image,
                                onClick = { onShow(show) },
                                onLongClick = { onToggleFavorite(show) },
                                favorite = true,
                                onFocus = {
                                    focusedHero = HeroInfo(favoritesLabel, show.title, plot = show.plot, image = show.image)
                                },
                            )
                        }
                    }
                }
                when (groups) {
                    Load.Loading -> item { LoadingText() }
                    is Load.Error -> item { ErrorBox(groups.error, onRetry) }
                    is Load.Ok -> groups.value.forEach { group ->
                        cardRow("group:${group.title}", group.title) {
                            items(group.shows, key = { it.id }) { show ->
                                ShowCard(
                                    title = show.title,
                                    image = show.image,
                                    onClick = { onShow(show) },
                                    onLongClick = { onToggleFavorite(show) },
                                    favorite = show.id in favoriteIds,
                                    onFocus = {
                                        focusedHero = HeroInfo(group.title, show.title, plot = show.plot, image = show.image)
                                    },
                                )
                            }
                            val path = group.path
                            if (group.hasMore && path != null) {
                                item(key = "more") {
                                    MoreCard(showAll, onClick = { onGenre(path, group.title) }, onFocus = {
                                        focusedHero = HeroInfo(genreLabel, group.title)
                                    })
                                }
                            }
                        }
                    }
                }
                if (genres.isNotEmpty()) {
                    cardRow("genres", genresLabel) {
                        items(genres, key = { it.path }) { genre ->
                            GenreTile(
                                genre.title,
                                onClick = { onGenre(genre.path, genre.title) },
                                onFocus = { focusedHero = HeroInfo(genreLabel, genre.title) },
                            )
                        }
                    }
                }
            } }
        }
    }
}

@Composable
private fun TopBar(onSearch: () -> Unit, onCalendar: () -> Unit, onBrowse: (Browse) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = ScreenPadding, end = ScreenPadding, top = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
            color = StvrColors.TextPrimary,
        )
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip(stringResource(R.string.calendar), onCalendar)
            Chip(stringResource(R.string.letters), { onBrowse(Browse.LETTERS) })
            Chip(stringResource(R.string.channels), { onBrowse(Browse.CHANNELS) })
            Chip(stringResource(R.string.kids), { onBrowse(Browse.KIDS) })
            Chip(stringResource(R.string.eu), { onBrowse(Browse.EU) })
            Chip(stringResource(R.string.search), onSearch)
        }
    }
}

private fun liveHero(ch: LiveChannel, liveLabel: String, offAir: String): HeroInfo {
    val p = ch.program
    val onAir = p != null && p.title.isNotEmpty()
    return HeroInfo(
        label = ch.name,
        title = if (onAir) p!!.title else offAir,
        meta = if (onAir) "${p!!.start} – ${p.stop}" else liveLabel,
        plot = p?.plot.orEmpty(),
        image = p?.image.orEmpty(),
        live = true,
    )
}

/** Koľko z programu (`HH:MM`–`HH:MM`) už uplynulo, 0–1; null pri neznámom čase. */
fun liveProgress(start: String, stop: String, now: Calendar = Calendar.getInstance()): Float? {
    fun minutes(t: String): Int? {
        val parts = t.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }
    val s = minutes(start) ?: return null
    var e = minutes(stop) ?: return null
    var n = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    if (e <= s) e += 24 * 60            // program cez polnoc
    if (n < s) n += 24 * 60
    return ((n - s).toFloat() / (e - s)).coerceIn(0f, 1f)
}
