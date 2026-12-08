package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sk.tvadovic.stvr.core.Page
import sk.tvadovic.stvr.core.Show
import sk.tvadovic.stvr.tv.Favorites
import sk.tvadovic.stvr.tv.Library
import sk.tvadovic.stvr.tv.SavedEpisode
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.Stvr

/** Stav načítania jednej hodnoty. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Error(val error: Throwable) : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
}

/**
 * Stránkovaný zoznam (relácie, epizódy, výsledky hľadania) s kartou „Ďalšie…“ na konci.
 * Položky s už videným kľúčom [key] sa preskočia (lazy zoznamy nepripúšťajú duplicitné kľúče).
 */
class PagedList<T>(private val key: (T) -> String, private val loadPage: (page: Int) -> Page<T>) {
    val items = mutableStateListOf<T>()
    val hasMore = mutableStateOf(false)
    val loading = mutableStateOf(false)
    val error = mutableStateOf<Throwable?>(null)
    private var page = 0

    fun loadNext(vm: ViewModel) {
        if (loading.value) return
        loading.value = true
        error.value = null
        vm.viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { loadPage(page + 1) }
                page += 1
                val seen = items.mapTo(HashSet(), key)
                items += result.items.filter { seen.add(key(it)) }
                hasMore.value = result.hasMore
            } catch (e: Exception) {
                error.value = e
            } finally {
                loading.value = false
            }
        }
    }
}

/** Pridá alebo odoberie reláciu z obľúbených a ukáže krátku správu. */
@Composable
fun rememberFavoriteToggle(): (Show) -> Unit {
    val context = LocalContext.current
    val resources = LocalResources.current
    return remember(context, resources) {
        { show: Show ->
            val added = Favorites.toggle(show)
            val text = resources.getString(if (added) R.string.favorite_added else R.string.favorite_removed, show.title)
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
}

/** Pridá alebo odoberie epizódu z Pozrieť neskôr a ukáže krátku správu. */
@Composable
fun rememberWatchLaterToggle(): (SavedEpisode) -> Unit {
    val context = LocalContext.current
    val resources = LocalResources.current
    return remember(context, resources) {
        { episode: SavedEpisode ->
            val added = Library.toggleWatchLater(context, episode)
            val res = if (added) R.string.watch_later_added else R.string.watch_later_removed
            Toast.makeText(context, resources.getString(res, episodeLabel(episode)), Toast.LENGTH_SHORT).show()
        }
    }
}

/** Odstráni epizódu z Pokračovať v pozeraní a ukáže krátku správu. */
@Composable
fun rememberContinueRemove(): (SavedEpisode) -> Unit {
    val context = LocalContext.current
    val resources = LocalResources.current
    return remember(context, resources) {
        { episode: SavedEpisode ->
            Library.removeFromContinue(context, episode.id)
            val text = resources.getString(R.string.continue_removed, episodeLabel(episode))
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
}

/** „Duel 17. 11. 2026“ do správ a náhľadu. */
fun episodeLabel(episode: SavedEpisode): String =
    listOf(episode.showTitle, formatDate(episode.date)).filter { it.isNotEmpty() }.joinToString(" ")

@Composable
fun LoadingText(modifier: Modifier = Modifier, start: Dp = ScreenPadding) {
    Text(
        stringResource(R.string.loading),
        style = MaterialTheme.typography.bodyLarge,
        color = StvrColors.TextSecondary,
        modifier = modifier.padding(start = start, top = 8.dp, bottom = 8.dp),
    )
}

@Composable
fun MessageText(text: String, modifier: Modifier = Modifier, start: Dp = ScreenPadding) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = StvrColors.TextSecondary,
        modifier = modifier.padding(start = start, top = 8.dp, bottom = 8.dp),
    )
}

@Composable
fun ErrorBox(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.Start) {
            Text(
                Stvr.errorText(LocalContext.current, error),
                style = MaterialTheme.typography.bodyLarge,
                color = StvrColors.TextPrimary,
            )
            Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        }
    }
}
