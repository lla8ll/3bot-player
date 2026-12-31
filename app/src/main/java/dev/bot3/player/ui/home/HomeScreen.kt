package dev.bot3.player.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.key
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.bot3.player.data.BrowseItem
import dev.bot3.player.data.SessionRepository
import dev.bot3.player.data.library.LibraryRepository
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.data.xtream.Category
import dev.bot3.player.data.xtream.ContentType
import dev.bot3.player.ui.components.CategoryRow
import dev.bot3.player.ui.components.NumberedRow
import dev.bot3.player.ui.components.PreviewPanel
import dev.bot3.player.ui.theme.Bot3Colors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collect
import dev.bot3.player.data.Catalogue
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val type: ContentType = ContentType.LIVE,
    val loading: Boolean = true,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String? = null,
    val items: List<BrowseItem> = emptyList(),
    val preview: PlaybackTarget? = null
)

class HomeViewModel(
    private val sessionRepository: SessionRepository,
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val favoriteKeys = libraryRepository.favoriteKeys.map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val resumePositions = libraryRepository.recentHistory
        .map { history -> history.associate { it.itemKey to it.resumablePositionMs } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _focused = MutableStateFlow<PlaybackTarget?>(null)
    val focused = _focused.asStateFlow()

    private val tabs = mutableMapOf<ContentType, HomeUiState>()
    private val originals = mutableMapOf<ContentType, Catalogue>()
    private val pending = mutableMapOf<ContentType, Job>()

    init {
        viewModelScope.launch {
            sessionRepository.credentials.collect { credentials ->
                reset()
                if (credentials != null) load(ContentType.LIVE)
            }
        }
    }

    private fun reset() {
        pending.values.forEach { it.cancel() }
        pending.clear()
        tabs.clear()
        originals.clear()
        _focused.value = null
        _state.value = HomeUiState()
    }

    fun selectType(type: ContentType) {
        val previous = _state.value
        if (previous.type == type) return
        if (!previous.loading) tabs[previous.type] = previous.copy(preview = _focused.value)
        load(type)
    }

    private fun load(type: ContentType) {
        tabs[type]?.let {
            _state.value = it
            _focused.value = it.preview
            return
        }
        _state.value = HomeUiState(type = type)
        if (pending[type]?.isActive == true) return
        pending[type] = viewModelScope.launch {
            val result = try {
                val (categories, catalogue) = coroutineScope {
                    val groups = async { sessionRepository.categories(type) }
                    val section = sessionRepository.catalogue(type)
                    groups.await() to section
                }
                originals[type] = catalogue
                val items = catalogue.items
                HomeUiState(type = type, loading = false, categories = categories,
                    items = items, preview = items.firstOrNull()?.toTarget())
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                HomeUiState(type = type, loading = false, error = "تعذّر تحميل القائمة. تحقّق من الاتصال.")
            }
            tabs[type] = result
            if (_state.value.type == type) {
                _state.value = result
                _focused.value = result.preview
            }
        }
    }

    fun refresh() {
        val type = _state.value.type
        reset()
        sessionRepository.clearCatalogues()
        load(type)
    }

    fun retry() {
        val type = _state.value.type
        tabs.remove(type)
        load(type)
    }

    fun selectCategory(categoryId: String?) {
        val filtered = originals[_state.value.type]?.inCategory(categoryId).orEmpty()
        _focused.value = filtered.firstOrNull()?.toTarget()
        _state.value = _state.value.copy(
            selectedCategoryId = categoryId,
            items = filtered,
            preview = filtered.firstOrNull()?.toTarget()
        )
    }

    fun setPreview(target: PlaybackTarget) {
        _focused.value = target
    }

    fun toggleFavorite(target: PlaybackTarget) {
        viewModelScope.launch {
            libraryRepository.setFavorite(target, target.key !in favoriteKeys.value)
        }
    }

    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
            sessionRepository.logout()
            onDone()
        }
    }
}

fun BrowseItem.toTarget(): PlaybackTarget = PlaybackTarget(
    type = type,
    streamId = id.toString(),
    name = name,
    imageUrl = imageUrl,
    containerExtension = containerExtension,
    seriesId = if (type == ContentType.SERIES) id else null
)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onPlay: (PlaybackTarget) -> Unit,
    onOpenSeries: (Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val firstCategoryFocus = remember { FocusRequester() }

    val categoryLists = ContentType.entries.associateWith { key(it) { rememberLazyListState() } }
    val itemLists = ContentType.entries.associateWith { key(it) { rememberLazyListState() } }
    LaunchedEffect(Unit) { runCatching { firstCategoryFocus.requestFocus() } }

    Column(Modifier.fillMaxSize().background(Bot3Colors.Backdrop).padding(horizontal = 30.dp, vertical = 22.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("3bot", style = MaterialTheme.typography.headlineMedium, color = Bot3Colors.Cyan)
            Box(Modifier.width(3.dp).height(20.dp).background(Bot3Colors.Magenta))
            Text("PLAYER", style = MaterialTheme.typography.labelLarge, color = Bot3Colors.TextSecondary)
            Spacer(Modifier.weight(1f))
            SectionTab("بحث", false, onOpenSearch)
            SectionTab("المفضلة", false, onOpenFavorites)
            SectionTab("السجل", false, onOpenHistory)
            SectionTab("تحديث", false, viewModel::refresh)
            SectionTab("خروج", false, { viewModel.logout(onLoggedOut) })
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTab("البث المباشر", state.type == ContentType.LIVE, { viewModel.selectType(ContentType.LIVE) }, Modifier.focusRequester(firstCategoryFocus))
            SectionTab("الأفلام", state.type == ContentType.VOD, { viewModel.selectType(ContentType.VOD) })
            SectionTab("المسلسلات", state.type == ContentType.SERIES, { viewModel.selectType(ContentType.SERIES) })
            Spacer(Modifier.weight(1f))
            if (!state.loading && state.error == null) {
                val category = state.categories.find { it.categoryId == state.selectedCategoryId }
                Text("${category?.categoryName ?: "الكل"}   •   ${state.items.size}",
                    color = Bot3Colors.Sky, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background(Brush.horizontalGradient(
            listOf(Bot3Colors.Magenta, Bot3Colors.Violet, Bot3Colors.Blue, Bot3Colors.Cyan))))
        Spacer(Modifier.height(14.dp))
        when {
            state.loading -> CenteredMessage("جارٍ فتح القائمة…")
            state.error != null -> ErrorWithRetry(
                text = state.error!!,
                onRetry = { viewModel.retry() }
            )
            else -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // --- Side pane: categories ---
                    LazyColumn(
                        state = categoryLists.getValue(state.type),
                        modifier = Modifier.weight(1f).fillMaxHeight().background(Bot3Colors.NavyCard, RoundedCornerShape(16.dp)).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            CategoryRow(
                                name = "الكل",
                                selected = state.selectedCategoryId == null
                            ) { viewModel.selectCategory(null) }
                        }
                        items(state.categories, key = { it.categoryId }) { category ->
                            CategoryRow(
                                name = category.categoryName,
                                selected = state.selectedCategoryId == category.categoryId
                            ) { viewModel.selectCategory(category.categoryId) }
                        }
                    }

                    // --- Middle pane: numbered items ---
                    LazyColumn(
                        state = itemLists.getValue(state.type),
                        modifier = Modifier.weight(1.55f).fillMaxHeight().padding(horizontal = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(state.items, key = { i, item -> "${item.type}:${item.id}:$i" }) { index, item ->
                            val target = remember(item) { item.toTarget() }
                            NumberedRow(
                                number = index + 1,
                                title = item.name,
                                onFocused = { viewModel.setPreview(target) },
                                onClick = {
                                    if (item.type == ContentType.SERIES) onOpenSeries(item.id) else onPlay(target)
                                }
                            )
                        }
                    }

                    // --- Other side: preview ---
                    FocusedPreview(viewModel, onPlay, Modifier.weight(1.42f).fillMaxHeight())
                }
            }
        }
    }
}

// Read frequently changing focus here so scrolling does not recompose both lists.
@Composable
private fun FocusedPreview(viewModel: HomeViewModel, onPlay: (PlaybackTarget) -> Unit, modifier: Modifier) {
    val target by viewModel.focused.collectAsState()
    val favorites by viewModel.favoriteKeys.collectAsState()
    val positions by viewModel.resumePositions.collectAsState()
    val key = target?.key
    PreviewPanel(
        target = target,
        isFavorite = key != null && key in favorites,
        resumePositionMs = positions[key] ?: 0L,
        onPlay = onPlay,
        onToggleFavorite = viewModel::toggleFavorite,
        modifier = modifier
    )
}

@Composable
private fun SectionTab(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(22.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Bot3Colors.Blue else Bot3Colors.NavyCard,
            focusedContainerColor = Bot3Colors.Cyan,
            contentColor = if (selected) Color.White else Bot3Colors.TextPrimary,
            focusedContentColor = Bot3Colors.Navy
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun CenteredMessage(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            color = Bot3Colors.TextSecondary
        )
    }
}

@Composable
private fun ErrorWithRetry(text: String, onRetry: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(text) { runCatching { retryFocus.requestFocus() } }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                color = Bot3Colors.TextSecondary
            )
            Spacer(Modifier.height(18.dp))
            Surface(
                onClick = onRetry,
                modifier = Modifier.focusRequester(retryFocus),
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(22.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Bot3Colors.Blue,
                    focusedContainerColor = Bot3Colors.Cyan,
                    contentColor = Color.White,
                    focusedContentColor = Bot3Colors.Navy
                )
            ) {
                Text(
                    text = "إعادة المحاولة",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
                )
            }
        }
    }
}
