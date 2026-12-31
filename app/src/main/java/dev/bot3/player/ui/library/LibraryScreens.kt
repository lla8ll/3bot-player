package dev.bot3.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.bot3.player.data.library.LibraryRepository
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.ui.components.NumberedRow
import dev.bot3.player.ui.components.formatDuration
import dev.bot3.player.ui.home.CenteredMessage
import dev.bot3.player.ui.theme.Bot3Colors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    val favorites: StateFlow<List<PlaybackTarget>> = libraryRepository.favorites
        .map { entities -> entities.map { it.toTarget() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history = libraryRepository.recentHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun removeFavorite(target: PlaybackTarget) {
        viewModelScope.launch { libraryRepository.setFavorite(target, false) }
    }

    fun removeFromHistory(target: PlaybackTarget) {
        viewModelScope.launch { libraryRepository.removeFromHistory(target) }
    }

    fun clearHistory() {
        viewModelScope.launch { libraryRepository.clearHistory() }
    }
}

@Composable
fun FavoritesScreen(
    viewModel: LibraryViewModel,
    onPlay: (PlaybackTarget) -> Unit,
    onOpenSeries: (Int) -> Unit
) {
    val favorites by viewModel.favorites.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().background(Bot3Colors.Backdrop).padding(28.dp)
    ) {
        Text(
            text = "المفضلة",
            style = MaterialTheme.typography.headlineMedium,
            color = Bot3Colors.TextPrimary
        )
        Spacer(Modifier.height(16.dp))
        if (favorites.isEmpty()) {
            CenteredMessage("لا توجد عناصر بالمفضلة بعد — أضف من لوحة المعاينة في أي قسم")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(favorites, key = { _, t -> t.key }) { index, target ->
                    NumberedRow(
                        number = index + 1,
                        title = target.name,
                        subtitle = when (target.type) {
                            dev.bot3.player.data.xtream.ContentType.LIVE -> "بث مباشر"
                            dev.bot3.player.data.xtream.ContentType.VOD -> "فيلم"
                            dev.bot3.player.data.xtream.ContentType.SERIES -> "مسلسل"
                        },
                        onClick = {
                            if (target.type == dev.bot3.player.data.xtream.ContentType.SERIES && target.seriesId != null && target.episodeNumber == null) {
                                onOpenSeries(target.seriesId!!)
                            } else {
                                onPlay(target)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(
    viewModel: LibraryViewModel,
    onPlay: (PlaybackTarget) -> Unit
) {
    val history by viewModel.history.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().background(Bot3Colors.Backdrop).padding(28.dp)
    ) {
        Text(
            text = "سجل المشاهدة",
            style = MaterialTheme.typography.headlineMedium,
            color = Bot3Colors.TextPrimary
        )
        Spacer(Modifier.height(16.dp))
        if (history.isEmpty()) {
            CenteredMessage("سجل المشاهدة فارغ")
        } else {
            Surface(
                onClick = { viewModel.clearHistory() },
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(22.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Bot3Colors.NavyCard,
                    focusedContainerColor = Bot3Colors.Magenta,
                    contentColor = Color.White,
                    focusedContentColor = Color.White
                ),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Text(
                    text = "مسح السجل بالكامل",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(history, key = { _, e -> e.itemKey }) { index, entry ->
                    val resume = entry.resumablePositionMs
                    NumberedRow(
                        number = index + 1,
                        title = entry.name,
                        subtitle = if (resume > 0) {
                            "استكمال من ${formatDuration(resume)}"
                        } else {
                            when (entry.type) {
                                dev.bot3.player.data.xtream.ContentType.LIVE -> "بث مباشر"
                                dev.bot3.player.data.xtream.ContentType.VOD -> "فيلم"
                                dev.bot3.player.data.xtream.ContentType.SERIES -> "مسلسل"
                            }
                        },
                        onClick = { onPlay(entry.toTarget()) }
                    )
                }
            }
        }
    }
}
