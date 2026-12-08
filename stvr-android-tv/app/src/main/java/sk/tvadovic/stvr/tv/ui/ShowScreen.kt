package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import sk.tvadovic.stvr.core.Episode
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.Stvr

class ShowViewModel(showId: String) : ViewModel() {
    val episodes = PagedList<Episode>({ it.id }) { page -> Stvr.client.episodes(showId, page = page) }

    init {
        episodes.loadNext(this)
    }
}

/** Epizódy relácie, najnovšie hore. */
@Composable
fun ShowScreen(
    showId: String,
    title: String,
    onEpisode: (Episode) -> Unit,
    vm: ShowViewModel = viewModel(key = "show:$showId") { ShowViewModel(showId) },
) {
    val list = vm.episodes
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(48.dp)) {
        item { ScreenTitle(title) }
        items(list.items, key = { it.id }) { ep -> EpisodeItem(ep) { onEpisode(ep) } }
        val error = list.error.value
        when {
            error != null -> item { ErrorBox(error, onRetry = { list.loadNext(vm) }) }
            list.hasMore.value -> item {
                ListItem(
                    selected = false,
                    onClick = { list.loadNext(vm) },
                    headlineContent = {
                        Text(stringResource(if (list.loading.value) R.string.loading else R.string.more))
                    },
                )
            }
            list.loading.value -> item { Text(stringResource(R.string.loading)) }
            list.items.isEmpty() -> item { Text(stringResource(R.string.empty)) }
        }
    }
}

@Composable
private fun EpisodeItem(ep: Episode, onClick: () -> Unit) {
    val date = formatDate(ep.date)
    val label = listOf(date, ep.subtitle.ifEmpty { ep.name }).filter { it.isNotEmpty() }.joinToString("  ")
    val until = if (ep.availableUntil.isNotEmpty()) {
        stringResource(R.string.available_until, formatDate(ep.availableUntil))
    } else ""
    ListItem(
        selected = false,
        onClick = onClick,
        modifier = Modifier.padding(vertical = 4.dp),
        headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                listOf(ep.plot, until).filter { it.isNotEmpty() }.joinToString("\n"),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            AsyncImage(
                model = ep.image.ifEmpty { null },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(160.dp).aspectRatio(16f / 9f),
            )
        },
    )
}

/** `2026-11-17` → `17. 11. 2026`. */
fun formatDate(iso: String): String {
    val parts = iso.split("-")
    if (parts.size != 3) return iso
    return "${parts[2].trimStart('0')}. ${parts[1].trimStart('0')}. ${parts[0]}"
}
