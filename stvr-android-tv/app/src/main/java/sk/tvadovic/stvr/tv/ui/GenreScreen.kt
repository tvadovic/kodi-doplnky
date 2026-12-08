package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sk.tvadovic.stvr.core.SectionLink
import sk.tvadovic.stvr.core.Show
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.Stvr

class GenreViewModel(private val path: String) : ViewModel() {
    val shows = PagedList<Show>({ it.id }) { page -> Stvr.client.shows(path, page = page) }
    var subgenres by mutableStateOf<List<SectionLink>>(emptyList())
        private set

    init {
        shows.loadNext(this)
        viewModelScope.launch(Dispatchers.IO) {
            subgenres = runCatching { Stvr.client.section(path).children }.getOrDefault(emptyList())
        }
    }
}

/** Relácie žánru alebo podžánru v mriežke, hore riadok podžánrov. */
@Composable
fun GenreScreen(
    path: String,
    title: String,
    onGenre: (path: String, title: String) -> Unit,
    onShow: (id: String, title: String) -> Unit,
    vm: GenreViewModel = viewModel(key = "genre:$path") { GenreViewModel(path) },
) {
    ShowGrid(
        title = title,
        list = vm.shows,
        onShow = onShow,
        onMore = { vm.shows.loadNext(vm) },
        header = {
            if (vm.subgenres.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(vm.subgenres, key = { it.path }) { sub ->
                        GenreChip(sub.title) { onGenre(sub.path, sub.title) }
                    }
                }
            }
        },
    )
}

/** Mriežka relácií so stránkovaním; použitá v žánri aj vo výsledkoch hľadania. */
@Composable
fun ShowGrid(
    title: String,
    list: PagedList<Show>?,
    onShow: (id: String, title: String) -> Unit,
    onMore: () -> Unit,
    header: @Composable () -> Unit = {},
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(240.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(48.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            if (title.isNotEmpty()) ScreenTitle(title)
        }
        item(span = { GridItemSpan(maxLineSpan) }) { header() }
        if (list == null) return@LazyVerticalGrid   // ešte sa nehľadalo
        items(list.items, key = { it.id }) { show ->
            PosterCard(title = show.title, image = show.image, onClick = { onShow(show.id, show.title) })
        }
        val error = list.error.value
        when {
            error != null -> item(span = { GridItemSpan(maxLineSpan) }) { ErrorBox(error, onRetry = onMore) }
            list.hasMore.value -> item { MoreCard(loading = list.loading.value, onClick = onMore) }
            list.loading.value -> item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.loading)) }
            list.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.empty)) }
        }
    }
}
