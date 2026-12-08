package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import sk.tvadovic.stvr.core.ApiException
import sk.tvadovic.stvr.core.SectionLink
import sk.tvadovic.stvr.core.Stream
import sk.tvadovic.stvr.core.StvrClient
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.Stvr

/** Živý kanál a jeho práve vysielaný program (null = nepodarilo sa načítať). */
data class LiveChannel(val channel: String, val name: String, val program: Stream?)

class HomeViewModel : ViewModel() {
    var live by mutableStateOf<List<LiveChannel>>(
        StvrClient.LIVE_CHANNELS.map { (c, name) -> LiveChannel(c, name, null) })
        private set
    var genres by mutableStateOf<Load<List<SectionLink>>>(Load.Loading)
        private set

    init {
        refresh()
    }

    fun refresh() {
        genres = Load.Loading
        viewModelScope.launch(Dispatchers.IO) {
            genres = try {
                Load.Ok(Stvr.client.genres())
            } catch (e: Exception) {
                Load.Error(e)
            }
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
    onGenre: (path: String, title: String) -> Unit,
    onSearch: () -> Unit,
    vm: HomeViewModel = viewModel(),
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(48.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                ScreenTitle(stringResource(R.string.app_name), Modifier.padding(top = 16.dp))
                Button(onClick = onSearch) { Text(stringResource(R.string.search)) }
            }
            Text(stringResource(R.string.disclaimer), style = MaterialTheme.typography.bodySmall)
        }
        item {
            RowTitle(stringResource(R.string.live))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(vm.live, key = { it.channel }) { ch ->
                    val program = ch.program
                    val subtitle = when {
                        program == null -> ""
                        program.title.isEmpty() -> stringResource(R.string.off_air)
                        else -> "${program.start}–${program.stop}  ${program.title}"
                    }
                    PosterCard(
                        title = ch.name,
                        image = program?.image.orEmpty(),
                        subtitle = subtitle,
                        onClick = { onLive(ch.channel, ch.name) },
                    )
                }
            }
        }
        item {
            RowTitle(stringResource(R.string.genres))
            when (val g = vm.genres) {
                Load.Loading -> Text(stringResource(R.string.loading))
                is Load.Error -> ErrorBox(g.error, onRetry = vm::refresh)
                is Load.Ok -> LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(g.value, key = { it.path }) { genre ->
                        GenreChip(genre.title) { onGenre(genre.path, genre.title) }
                    }
                }
            }
        }
    }
}

@Composable
fun GenreChip(title: String, onClick: () -> Unit) {
    Button(onClick = onClick) { Text(title) }
}
