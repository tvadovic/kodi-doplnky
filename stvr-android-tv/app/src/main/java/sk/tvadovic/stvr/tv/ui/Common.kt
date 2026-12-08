package sk.tvadovic.stvr.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Button
import androidx.tv.material3.ClassicCard
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sk.tvadovic.stvr.core.Page
import sk.tvadovic.stvr.tv.R
import sk.tvadovic.stvr.tv.Stvr

/** Stav načítania jednej hodnoty. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Error(val error: Throwable) : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
}

/**
 * Stránkovaný zoznam (relácie, epizódy, výsledky hľadania) s položkou „Ďalšie…“ na konci.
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

@Composable
fun StvrTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(), content = content)
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = modifier.padding(bottom = 16.dp),
    )
}

@Composable
fun RowTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 24.dp, bottom = 12.dp),
    )
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.loading))
    }
}

@Composable
fun ErrorBox(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(Stvr.errorText(LocalContext.current, error))
        Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}

/** Karta s obrázkom 16:9 a názvom (relácia, žáner, kanál). */
@Composable
fun PosterCard(
    title: String,
    image: String,
    onClick: () -> Unit,
    subtitle: String = "",
    width: Dp = 240.dp,
) {
    ClassicCard(
        onClick = onClick,
        modifier = Modifier.width(width),
        image = {
            AsyncImage(
                model = image.ifEmpty { null },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
        },
        title = {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        },
        subtitle = {
            if (subtitle.isNotEmpty()) {
                Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}

/** Karta na konci zoznamu, ktorá načíta ďalšiu stránku. */
@Composable
fun MoreCard(loading: Boolean, onClick: () -> Unit, width: Dp = 240.dp) {
    ClassicCard(
        onClick = { if (!loading) onClick() },
        modifier = Modifier.width(width),
        image = {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
                Text(stringResource(if (loading) R.string.loading else R.string.more))
            }
        },
        title = {},
    )
}
