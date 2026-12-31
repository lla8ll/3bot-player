package dev.bot3.player.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.bot3.player.data.BrowseItem
import dev.bot3.player.data.SessionRepository
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.data.xtream.ContentType
import dev.bot3.player.ui.components.NumberedRow
import dev.bot3.player.ui.home.toTarget
import dev.bot3.player.ui.theme.Bot3Colors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SearchUiState(
    val searching: Boolean = false,
    val results: Map<ContentType, List<BrowseItem>> = emptyMap(),
    val searchedQuery: String = ""
)

class SearchViewModel(
    private val sessionRepository: SessionRepository
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    fun onQueryChange(query: String) {
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _state.value = SearchUiState(searchedQuery = query)
            return
        }
        searchJob = viewModelScope.launch {
            delay(150) // debounce while typing on the TV keyboard
            _state.value = _state.value.copy(searching = true, searchedQuery = query)
            runCatching { sessionRepository.search(query) }
                .onSuccess { results ->
                    _state.value = SearchUiState(results = results, searchedQuery = query)
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    _state.value = SearchUiState(searchedQuery = query)
                }
        }
    }
}

/**
 * Local search across the whole catalogue of the owner's subscription
 * (Xtream panels offer no server-side search endpoint).
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onPlay: (PlaybackTarget) -> Unit,
    onOpenSeries: (Int) -> Unit
) {
    val state by viewModel.state.collectAsState()
    var query by remember { mutableStateOf(state.searchedQuery) }

    Column(
        modifier = Modifier.fillMaxSize().background(Bot3Colors.Backdrop).padding(28.dp)
    ) {
        Text(
            text = "بحث",
            style = MaterialTheme.typography.headlineMedium,
            color = Bot3Colors.TextPrimary
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                viewModel.onQueryChange(it)
            },
            label = { M3Text("اسم قناة أو فيلم أو مسلسل") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Bot3Colors.TextPrimary,
                focusedBorderColor = Bot3Colors.Cyan,
                unfocusedBorderColor = Bot3Colors.TextSecondary,
                focusedLabelColor = Bot3Colors.Cyan,
                unfocusedLabelColor = Bot3Colors.TextSecondary,
                cursorColor = Bot3Colors.Cyan
            ),
            modifier = Modifier.fillMaxWidth(0.6f)
        )
        Spacer(Modifier.height(18.dp))

        if (state.searching) {
            Text("جارٍ البحث…", color = Bot3Colors.TextSecondary, style = MaterialTheme.typography.titleMedium)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            state.results.forEach { (type, items) ->
                item(key = "header-$type") {
                    Text(
                        text = when (type) {
                            ContentType.LIVE -> "البث المباشر"
                            ContentType.VOD -> "الأفلام"
                            ContentType.SERIES -> "المسلسلات"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = Bot3Colors.Sky,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }
                itemsIndexed(items, key = { _, item -> "${item.type}:${item.id}" }) { index, item ->
                    NumberedRow(
                        number = index + 1,
                        title = item.name,
                        onClick = {
                            if (item.type == ContentType.SERIES) onOpenSeries(item.id) else onPlay(item.toTarget())
                        }
                    )
                }
            }
        }
    }
}
