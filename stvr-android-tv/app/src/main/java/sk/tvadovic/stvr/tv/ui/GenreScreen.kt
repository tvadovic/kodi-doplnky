package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sk.tvadovic.stvr.core.SectionLink
import sk.tvadovic.stvr.core.Show
import sk.tvadovic.stvr.tv.Favorites
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.Stvr

/** Relácie žánru; [filters] (písmeno, kanál, pre deti…) zúžia zoznam, potom sa podžánre neukazujú. */
class GenreViewModel(private val path: String, filters: Map<String, String> = emptyMap()) : ViewModel() {
    val shows = PagedList<Show>({ it.id }) { page -> Stvr.client.shows(path, filters, page = page) }
    var subgenres by mutableStateOf<List<SectionLink>>(emptyList())
        private set

    init {
        shows.loadNext(this)
        if (filters.isEmpty()) viewModelScope.launch(Dispatchers.IO) {
            subgenres = runCatching { Stvr.client.section(path).children }.getOrDefault(emptyList())
        }
    }
}

@Composable
fun GenreScreen(
    path: String,
    title: String,
    onGenre: (path: String, title: String) -> Unit,
    onShow: (Show) -> Unit,
    filter: String = "",
    vm: GenreViewModel = viewModel(key = "genre:$path?$filter") { GenreViewModel(path, parseFilter(filter)) },
) {
    GenreContent(
        title, vm.subgenres, vm.shows, onGenre, onShow, onMore = { vm.shows.loadNext(vm) },
        favoriteIds = Favorites.shows.mapTo(HashSet()) { it.id },
        onToggleFavorite = rememberFavoriteToggle(),
    )
}

/** Žáner: náhľad vybranej relácie, podžánre a mriežka relácií. */
@Composable
fun GenreContent(
    title: String,
    subgenres: List<SectionLink>,
    shows: PagedList<Show>,
    onGenre: (path: String, title: String) -> Unit,
    onShow: (Show) -> Unit,
    onMore: () -> Unit,
    favoriteIds: Set<String> = emptySet(),
    onToggleFavorite: (Show) -> Unit = {},
) {
    val genreLabel = stringResource(R.string.genre)
    var focused by remember { mutableStateOf<Show?>(null) }
    val first = rememberInitialFocus(shows.items.isNotEmpty())
    val show = focused
    val hero = if (show != null) {
        HeroInfo(label = title, title = show.title, plot = show.plot, image = show.image)
    } else {
        HeroInfo(label = genreLabel, title = title, image = shows.items.firstOrNull()?.image.orEmpty())
    }
    GridScreen(
        hero = hero,
        header = {
            if (subgenres.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(subgenres, key = { it.path }) { sub -> Chip(sub.title, onClick = { onGenre(sub.path, sub.title) }) }
                }
            }
        },
    ) {
        showItems(
            shows, onShow, onFocus = { focused = it }, onMore = onMore, firstItem = first,
            isFavorite = { it in favoriteIds }, onLongClick = onToggleFavorite,
        )
    }
}

/**
 * Spoločné rozloženie obrazoviek so mriežkou: pozadie a náhľad hore (pevne),
 * pod nimi voliteľná hlavička a posúvateľná mriežka so 4 stĺpcami.
 */
@Composable
fun GridScreen(
    hero: HeroInfo,
    heroHeight: Dp = 120.dp,
    header: @Composable () -> Unit = {},
    content: LazyGridScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Backdrop(hero.image)
        Column(Modifier.fillMaxSize().padding(top = 28.dp)) {
            HeroText(hero, height = heroHeight, titleLines = 1, plotLines = if (heroHeight < 150.dp) 2 else 3)
            Box(Modifier.height(8.dp))
            header()
            PivotScrolling(pivot = 12.dp) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 12.dp, bottom = 300.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = content,
                )
            }
        }
    }
}

/** Relácie v mriežke + karta „Ďalšie“, načítavanie, chyba alebo „nič sa nenašlo“. */
fun LazyGridScope.showItems(
    list: PagedList<Show>,
    onShow: (Show) -> Unit,
    onFocus: (Show) -> Unit,
    onMore: () -> Unit,
    firstItem: FocusRequester? = null,
    isFavorite: (String) -> Boolean = { false },
    onLongClick: (Show) -> Unit = {},
) {
    items(list.items, key = { it.id }) { show ->
        ShowCard(
            title = show.title,
            image = show.image,
            onClick = { onShow(show) },
            onFocus = { onFocus(show) },
            onLongClick = { onLongClick(show) },
            favorite = isFavorite(show.id),
            width = Dp.Unspecified,
            modifier = if (show == list.items.first() && firstItem != null) {
                Modifier.focusRequester(firstItem)
            } else Modifier,
        )
    }
    pagingFooter(list, onMore)
}

/** Koniec stránkovanej mriežky: „Ďalšie“, načítavanie, chyba alebo prázdny zoznam. */
fun LazyGridScope.pagingFooter(list: PagedList<*>, onMore: () -> Unit, moreText: Int = R.string.more) {
    val error = list.error.value
    when {
        error != null -> item(span = { GridItemSpan(maxLineSpan) }) { ErrorBox(error, onRetry = onMore) }
        list.hasMore.value -> item(key = "more") {
            MoreCard(
                stringResource(if (list.loading.value) R.string.loading else moreText),
                onClick = { if (!list.loading.value) onMore() },
                width = Dp.Unspecified,
            )
        }
        list.loading.value -> item(span = { GridItemSpan(maxLineSpan) }) { LoadingText(start = 0.dp) }
        list.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
            MessageText(stringResource(R.string.empty), start = 0.dp)
        }
    }
}

/** Filter v navigácii: `l=a` → mapa {l: a}; prázdny reťazec → bez filtra. */
fun parseFilter(filter: String): Map<String, String> =
    filter.split("&").mapNotNull { part ->
        val (k, v) = part.split("=", limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        if (k.isEmpty() || v.isEmpty()) null else k to v
    }.toMap()
