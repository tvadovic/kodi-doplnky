package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import sk.tvadovic.stvr.core.Page
import sk.tvadovic.stvr.core.Show
import sk.tvadovic.stvr.tv.Favorites
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.Stvr

class SearchViewModel : ViewModel() {
    var results by mutableStateOf<PagedList<Show>?>(null)
        private set

    fun search(query: String) {
        val q = query.trim()
        if (q.length < 3) return
        var nextOffset: Int? = 0
        val list = PagedList<Show>({ it.id }) { _ ->
            val result = Stvr.client.search(q, offset = nextOffset ?: 0)
            nextOffset = result.nextOffset
            Page(result.shows, result.nextOffset != null)
        }
        results = list
        list.loadNext(this)
    }
}

@Composable
fun SearchScreen(onShow: (Show) -> Unit, vm: SearchViewModel = viewModel()) {
    var query by rememberSaveable { mutableStateOf("") }
    SearchContent(
        query = query,
        onQuery = { query = it },
        onSearch = { vm.search(query) },
        results = vm.results,
        onShow = onShow,
        onMore = { vm.results?.loadNext(vm) },
        favoriteIds = Favorites.shows.mapTo(HashSet()) { it.id },
        onToggleFavorite = rememberFavoriteToggle(),
    )
}

/** Hľadanie: pole na text, náhľad vybraného výsledku a mriežka relácií. */
@Composable
fun SearchContent(
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    results: PagedList<Show>?,
    onShow: (Show) -> Unit,
    onMore: () -> Unit,
    favoriteIds: Set<String> = emptySet(),
    onToggleFavorite: (Show) -> Unit = {},
) {
    var focused by remember(results) { mutableStateOf<Show?>(null) }
    val show = focused
    val hero = if (show != null) {
        HeroInfo(label = stringResource(R.string.search), title = show.title, plot = show.plot, image = show.image)
    } else {
        HeroInfo(label = stringResource(R.string.app_name), title = stringResource(R.string.search))
    }
    val field = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }
    GridScreen(
        hero = hero,
        heroHeight = 120.dp,
        header = {
            Row(
                Modifier.padding(start = ScreenPadding, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val shape = RoundedCornerShape(50)
                Box(
                    Modifier
                        .width(460.dp)
                        .background(StvrColors.SurfaceVariant, shape)
                        .border(2.dp, if (fieldFocused) StvrColors.Focus else StvrColors.SurfaceVariant, shape)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    if (query.isEmpty()) {
                        Text(
                            "⌕  " + stringResource(R.string.search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = StvrColors.TextMuted,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = StvrColors.TextPrimary),
                        cursorBrush = SolidColor(StvrColors.Primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                        modifier = Modifier.focusRequester(field).onFocusChanged { fieldFocused = it.isFocused },
                    )
                }
                Chip(stringResource(R.string.search), onSearch)
            }
        },
    ) {
        if (results != null) {
            showItems(
                results, onShow, onFocus = { focused = it }, onMore = onMore,
                isFavorite = { it in favoriteIds }, onLongClick = onToggleFavorite,
            )
        }
    }
    LaunchedEffect(Unit) { if (results == null) runCatching { field.requestFocus() } }
}
