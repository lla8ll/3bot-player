package dev.bot3.player.ui.series

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import dev.bot3.player.data.SessionRepository
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.data.xtream.ContentType
import dev.bot3.player.data.xtream.Episode
import dev.bot3.player.data.xtream.Season
import dev.bot3.player.ui.components.CategoryRow
import dev.bot3.player.ui.components.NumberedRow
import dev.bot3.player.ui.home.CenteredMessage
import dev.bot3.player.ui.theme.Bot3Colors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SeriesDetailUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val title: String = "",
    val plot: String = "",
    val seasons: List<Season> = emptyList(),
    val selectedSeason: Int? = null,
    val episodes: List<Episode> = emptyList()
)

class SeriesDetailViewModel(
    private val sessionRepository: SessionRepository
) : ViewModel() {

    private val _state = MutableStateFlow(SeriesDetailUiState())
    val state: StateFlow<SeriesDetailUiState> = _state.asStateFlow()

    private var episodesBySeason: Map<String, List<Episode>> = emptyMap()
    private var seriesId: Int = 0
    private var seriesName: String = ""
    private var cover: String = ""

    fun load(seriesId: Int) {
        this.seriesId = seriesId
        _state.value = SeriesDetailUiState(loading = true)
        viewModelScope.launch {
            runCatching { sessionRepository.seriesInfo(seriesId) }
                .onSuccess { info ->
                    episodesBySeason = info.episodes.mapValues { (number, entries) ->
                        entries.filter { it.playbackId != null }.distinctBy { it.playbackId }
                            .map { it.copy(season = number.toIntOrNull() ?: it.season) }
                    }.filterValues { it.isNotEmpty() }
                    seriesName = info.info?.name ?: ""
                    cover = info.info?.cover ?: ""
                    val seasons = episodesBySeason.keys.mapNotNull { it.toIntOrNull() }.sorted().map { n ->
                        info.seasons.firstOrNull { it.seasonNumber == n } ?: Season(seasonNumber = n)
                    }
                    val firstSeason = seasons.firstOrNull()?.seasonNumber
                    _state.value = SeriesDetailUiState(
                        loading = false,
                        title = seriesName,
                        error = if (seasons.isEmpty()) "لا توجد حلقات بمعرّف تشغيل صالح" else null,
                        plot = info.info?.plot ?: "",
                        seasons = seasons,
                        selectedSeason = firstSeason,
                        episodes = episodesFor(firstSeason)
                    )
                }
                .onFailure { e ->
                    _state.value = SeriesDetailUiState(
                        loading = false,
                        error = "تعذّر تحميل الحلقات. تحقّق من الاتصال وأعد فتح المسلسل."
                    )
                }
        }
    }

    private fun episodesFor(seasonNumber: Int?): List<Episode> =
        seasonNumber?.let { episodesBySeason[it.toString()].orEmpty().sortedBy { ep -> ep.episodeNum } }
            ?: emptyList()

    fun selectSeason(seasonNumber: Int) {
        _state.value = _state.value.copy(
            selectedSeason = seasonNumber,
            episodes = episodesFor(seasonNumber)
        )
    }

    fun episodeTarget(episode: Episode): PlaybackTarget = PlaybackTarget(
        type = ContentType.SERIES,
        streamId = requireNotNull(episode.playbackId),
        name = "$seriesName — الموسم ${episode.season} حلقة ${episode.episodeNum}" +
            if (episode.title.isNotBlank() && !episode.title.contains(seriesName, ignoreCase = true)) {
                ": ${episode.title}"
            } else "",
        imageUrl = cover,
        containerExtension = episode.containerExtension,
        seriesId = seriesId,
        seasonNumber = episode.season,
        episodeNumber = episode.episodeNum
    )
}

@Composable
fun SeriesDetailScreen(
    seriesId: Int,
    viewModel: SeriesDetailViewModel,
    onPlay: (PlaybackTarget) -> Unit
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(seriesId) { viewModel.load(seriesId) }

    Column(
        modifier = Modifier.fillMaxSize().background(Bot3Colors.Backdrop).padding(28.dp)
    ) {
        Text(
            text = state.title.ifBlank { "المسلسل" },
            style = MaterialTheme.typography.headlineMedium,
            color = Bot3Colors.TextPrimary
        )
        if (state.plot.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = state.plot,
                style = MaterialTheme.typography.bodyMedium,
                color = Bot3Colors.TextSecondary,
                maxLines = 2
            )
        }
        Spacer(Modifier.height(18.dp))

        when {
            state.loading -> CenteredMessage("جارٍ تحميل الحلقات…")
            state.error != null -> CenteredMessage(state.error!!)
            else -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.seasons, key = { it.seasonNumber }) { season ->
                        CategoryRow(
                            name = season.name.ifBlank { "الموسم ${season.seasonNumber}" },
                            selected = state.selectedSeason == season.seasonNumber
                        ) { viewModel.selectSeason(season.seasonNumber) }
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(2.2f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(state.episodes, key = { _, ep -> requireNotNull(ep.playbackId) }) { index, episode ->
                        NumberedRow(
                            number = index + 1,
                            title = episode.title.ifBlank { "حلقة ${episode.episodeNum}" },
                            subtitle = "حلقة ${episode.episodeNum}",
                            onClick = { onPlay(viewModel.episodeTarget(episode)) }
                        )
                    }
                }
            }
        }
    }
}
