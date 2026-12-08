package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sk.tvadovic.stvr.core.Show
import sk.tvadovic.stvr.core.ShowGroup
import sk.tvadovic.stvr.core.StvrClient
import sk.tvadovic.stvr.tv.Favorites
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.Stvr

/** Prehliadanie archívu cez filter webu: kľúč filtra a jeho hodnoty (hodnota → názov). */
enum class Browse(val key: String, val options: List<Pair<String, String>>) {
    LETTERS("l", StvrClient.LETTERS),
    CHANNELS("ch", StvrClient.CHANNELS),
    KIDS("content", listOf("kids" to "")),
    EU("content", listOf("eu" to "")),
}

class BrowseViewModel(private val browse: Browse) : ViewModel() {
    var selected by mutableStateOf(browse.options.first().first)
        private set
    var groups by mutableStateOf<Load<List<ShowGroup>>>(Load.Loading)
        private set

    init {
        load()
    }

    fun select(value: String) {
        if (value == selected && groups !is Load.Error) return
        selected = value
        load()
    }

    fun load() {
        val value = selected
        groups = Load.Loading
        viewModelScope.launch(Dispatchers.IO) {
            val result = try {
                Load.Ok(Stvr.client.filteredGroups(mapOf(browse.key to value)).filter { it.shows.isNotEmpty() })
            } catch (e: Exception) {
                Load.Error(e)
            }
            // Medzitým mohol používateľ vybrať iné písmeno/kanál.
            if (value == selected) groups = result
        }
    }
}

@Composable
fun BrowseScreen(
    browse: Browse,
    title: String,
    onShow: (Show) -> Unit,
    onGenre: (path: String, title: String, filter: String) -> Unit,
    vm: BrowseViewModel = viewModel(key = "browse:${browse.name}") { BrowseViewModel(browse) },
) {
    val label = browse.options.firstOrNull { it.first == vm.selected }?.second.orEmpty()
    BrowseContent(
        title = title,
        options = browse.options,
        selected = vm.selected,
        onSelect = vm::select,
        groups = vm.groups,
        onShow = onShow,
        onMore = { group, path ->
            onGenre(path, listOf(group.title, label).filter { it.isNotEmpty() }.joinToString(" · "), "${browse.key}=${vm.selected}")
        },
        onRetry = vm::load,
        favoriteIds = Favorites.shows.mapTo(HashSet()) { it.id },
        onToggleFavorite = rememberFavoriteToggle(),
    )
}

/**
 * Výber z archívu (A–Z, kanál, Pre deti, Európska tvorba): hore náhľad a voľby filtra,
 * pod nimi riadky relácií po žánroch ako na domove.
 */
@Composable
fun BrowseContent(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    groups: Load<List<ShowGroup>>,
    onShow: (Show) -> Unit,
    onMore: (group: ShowGroup, path: String) -> Unit,
    onRetry: () -> Unit,
    favoriteIds: Set<String> = emptySet(),
    onToggleFavorite: (Show) -> Unit = {},
) {
    val showAll = stringResource(R.string.show_all)
    val selectedLabel = options.firstOrNull { it.first == selected }?.second.orEmpty()
    val withChips = options.size > 1
    var focusedHero by remember(selected) { mutableStateOf<HeroInfo?>(null) }
    val firstImage = (groups as? Load.Ok)?.value?.firstOrNull()?.shows?.firstOrNull()?.image.orEmpty()
    val hero = focusedHero ?: HeroInfo(label = title, title = selectedLabel.ifEmpty { title }, image = firstImage)
    val loaded = groups is Load.Ok && groups.value.isNotEmpty()
    val first = rememberInitialFocus(withChips || loaded)

    Box(Modifier.fillMaxSize()) {
        Backdrop(hero.image)
        Column(Modifier.fillMaxSize().padding(top = 28.dp)) {
            HeroText(hero, height = 150.dp, titleLines = 1, plotLines = 2)
            if (withChips) {
                ChipRow {
                    items(options, key = { it.first }) { (value, label) ->
                        Chip(
                            label,
                            onClick = { onSelect(value) },
                            selected = value == selected,
                            modifier = if (value == selected) Modifier.focusRequester(first) else Modifier,
                        )
                    }
                }
            }
            PivotScrolling(pivot = 12.dp) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 400.dp),
                ) {
                    when (groups) {
                        Load.Loading -> item { LoadingText() }
                        is Load.Error -> item { ErrorBox(groups.error, onRetry) }
                        is Load.Ok -> {
                            if (groups.value.isEmpty()) item { MessageText(stringResource(R.string.empty)) }
                            groups.value.forEachIndexed { index, group ->
                                cardRow("group:${group.title}", group.title) {
                                    items(group.shows, key = { it.id }) { show ->
                                        ShowCard(
                                            title = show.title,
                                            image = show.image,
                                            onClick = { onShow(show) },
                                            onLongClick = { onToggleFavorite(show) },
                                            favorite = show.id in favoriteIds,
                                            onFocus = {
                                                focusedHero = HeroInfo(
                                                    listOf(group.title, selectedLabel).filter { it.isNotEmpty() }
                                                        .joinToString("  ·  "),
                                                    show.title, plot = show.plot, image = show.image,
                                                )
                                            },
                                            modifier = if (!withChips && index == 0 && show == group.shows.first()) {
                                                Modifier.focusRequester(first)
                                            } else {
                                                Modifier
                                            },
                                        )
                                    }
                                    val path = group.path
                                    if (group.hasMore && path != null) {
                                        item(key = "more") {
                                            MoreCard(showAll, onClick = { onMore(group, path) })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
