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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import sk.tvadovic.stvr.core.Page
import sk.tvadovic.stvr.core.Show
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

/** Hľadanie relácií s archívom (rovnaké ako Hľadať v doplnku). */
@Composable
fun SearchScreen(onShow: (id: String, title: String) -> Unit, vm: SearchViewModel = viewModel()) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = vm.results
    val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier
                    .width(480.dp)
                    .background(Color(0xFF2A2A2A), RoundedCornerShape(8.dp))
                    .border(1.dp, Color.Gray, RoundedCornerShape(8.dp))
                    .padding(12.dp),
            ) {
                if (query.isEmpty()) Text(stringResource(R.string.search_hint), color = Color.Gray)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.search(query) }),
                )
            }
            Button(onClick = { vm.search(query) }) { Text(stringResource(R.string.search)) }
        }
    }
    ShowGrid(
        title = stringResource(R.string.search),
        list = results,
        onShow = onShow,
        onMore = { results?.loadNext(vm) },
        header = header,
    )
}
