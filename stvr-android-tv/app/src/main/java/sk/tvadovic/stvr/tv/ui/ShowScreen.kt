package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import sk.tvadovic.stvr.core.Episode
import sk.tvadovic.stvr.core.Show
import sk.tvadovic.stvr.tv.Favorites
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.Stvr

class ShowViewModel(showId: String) : ViewModel() {
    val episodes = PagedList<Episode>({ it.id }) { page -> Stvr.client.episodes(showId, page = page) }

    init {
        episodes.loadNext(this)
    }
}

@Composable
fun ShowScreen(
    showId: String,
    title: String,
    image: String,
    onEpisode: (Episode) -> Unit,
    vm: ShowViewModel = viewModel(key = "show:$showId") { ShowViewModel(showId) },
) {
    val toggle = rememberFavoriteToggle()
    ShowContent(
        title, image, vm.episodes, onEpisode, onMore = { vm.episodes.loadNext(vm) },
        favorite = showId in Favorites,
        onToggleFavorite = {
            val first = vm.episodes.items.firstOrNull()
            toggle(Show(showId, first?.id.orEmpty(), title, image.ifEmpty { first?.image.orEmpty() }))
        },
    )
}

/** Relácia: náhľad vybranej epizódy (dátum, popis, dostupnosť) a mriežka epizód. */
@Composable
fun ShowContent(
    title: String,
    image: String,
    episodes: PagedList<Episode>,
    onEpisode: (Episode) -> Unit,
    onMore: () -> Unit,
    favorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
) {
    var focused by remember { mutableStateOf<Episode?>(null) }
    val first = rememberInitialFocus(episodes.items.isNotEmpty())
    val ep = focused ?: episodes.items.firstOrNull()
    val hdLabel = "HD"
    val ccLabel = stringResource(R.string.subtitles)
    val until = ep?.availableUntil?.takeIf { it.isNotEmpty() }
        ?.let { stringResource(R.string.available_until, formatDate(it)) }
    val hero = if (ep == null) {
        HeroInfo(title = title, image = image)
    } else {
        HeroInfo(
            label = listOf(title, formatDate(ep.date)).filter { it.isNotEmpty() }.joinToString("  ·  "),
            title = episodeTitle(ep, title),
            meta = listOfNotNull(
                hdLabel.takeIf { ep.hd },
                ccLabel.takeIf { ep.cc },
                until,
            ).joinToString("  ·  "),
            plot = ep.plot,
            image = ep.image.ifEmpty { image },
        )
    }
    val favoriteText = stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add)
    GridScreen(
        hero = hero,
        heroHeight = 150.dp,
        header = {
            Row(
                Modifier.padding(start = ScreenPadding, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Chip(favoriteText, onToggleFavorite)
                Text(
                    stringResource(R.string.favorites_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = StvrColors.TextMuted,
                )
            }
        },
    ) {
        items(episodes.items, key = { it.id }) { episode ->
            MediaCard(
                title = formatDate(episode.date),
                subtitle = episodeTitle(episode, title).takeIf { it != title }.orEmpty(),
                onClick = { onEpisode(episode) },
                onFocus = { focused = episode },
                width = Dp.Unspecified,
                cardModifier = if (episode == episodes.items.first()) Modifier.focusRequester(first) else Modifier,
            ) {
                CardImage(episode.image.ifEmpty { image }, title, Modifier.fillMaxSize())
                if (episode.hd || episode.cc) {
                    Row(
                        Modifier.align(Alignment.TopEnd).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (episode.cc) Tag("CC")
                        if (episode.hd) Tag(hdLabel)
                    }
                }
            }
        }
        pagingFooter(episodes, onMore, moreText = R.string.older)
    }
}

/** Podnázov epizódy, inak jej názov, inak názov relácie. */
private fun episodeTitle(ep: Episode, showTitle: String): String =
    ep.subtitle.ifEmpty { ep.name }.ifEmpty { showTitle }

@Composable
private fun Tag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** `2026-11-17` → `17. 11. 2026`. */
fun formatDate(iso: String): String {
    val parts = iso.split("-")
    if (parts.size != 3) return iso
    return "${parts[2].trimStart('0')}. ${parts[1].trimStart('0')}. ${parts[0]}"
}
