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
import kotlinx.coroutines.flow.first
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

    val favoriteKeys: StateFlow<List<String>> = libraryRepository.favoriteKeys
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val historyByKey = libraryRepository.recentHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var allItems: List<BrowseItem> = emptyList()
    private var loadInFlight = false
    private var loadedOnce = false

    init {
        load(ContentType.LIVE)
        // Cold-start race (the v0.1.0 bug): Home is composed and starts
        // loading before the saved session finishes restoring, which latched
        // a permanent "no active session" error. When credentials land,
        // reload if the first attempt could not complete.
        viewModelScope.launch {
            sessionRepository.credentials.first { it != null }
            if (!loadedOnce && !loadInFlight) load(_state.value.type)
        }
    }

    fun selectType(type: ContentType) {
        if (type == _state.value.type && allItems.isNotEmpty()) return
        load(type)
    }

    private fun load(type: ContentType) {
        loadInFlight = true
        _state.value = HomeUiState(type = type, loading = true)
        viewModelScope.launch {
            runCatching {
                val categories = sessionRepository.categories(type)
                val items = sessionRepository.allItems(type)
                categories to items
            }.onSuccess { (categories, items) ->
                loadInFlight = false
                loadedOnce = true
                allItems = items
                _state.value = HomeUiState(
                    type = type,
                    loading = false,
                    categories = categories,
                    items = items,
                    preview = items.firstOrNull()?.toTarget()
                )
            }.onFailure { e ->
                loadInFlight = false
                if (sessionRepository.currentCredentials() == null) {
                    // The session restore is still in flight: stay in the
                    // loading state instead of latching an error — the init
                    // collector reloads as soon as credentials arrive.
                    _state.value = HomeUiState(type = type, loading = true)
                } else {
                    _state.value = HomeUiState(
                        type = type,
                        loading = false,
                        error = if (e.message?.contains("No active Xtream session") == true) {
                            "انتهت الجلسة — سجّل الدخول من جديد"
                        } else {
                            "تعذّر تحميل المحتوى: ${e.message ?: "خطأ غير معروف"}"
                        }
                    )
                }
            }
        }
    }

    fun retry() {
        if (!loadInFlight) load(_state.value.type)
    }

    fun selectCategory(categoryId: String?) {
        val filtered = if (categoryId == null) allItems else allItems.filter { it.categoryId == categoryId }
        _state.value = _state.value.copy(
            selectedCategoryId = categoryId,
            items = filtered,
            preview = filtered.firstOrNull()?.toTarget() ?: _state.value.preview
        )
    }

    fun setPreview(target: PlaybackTarget) {
        _state.value = _state.value.copy(preview = target)
    }

    fun resumePositionMs(target: PlaybackTarget): Long =
        historyByKey.value.firstOrNull { it.itemKey == target.key }?.resumablePositionMs ?: 0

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
    val favoriteKeys by viewModel.favoriteKeys.collectAsState()
    val firstCategoryFocus = remember { FocusRequester() }

    LaunchedEffect(state.type, state.loading) {
        if (!state.loading && state.categories.isNotEmpty()) {
            runCatching { firstCategoryFocus.requestFocus() }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Bot3Colors.Navy).padding(28.dp)
    ) {
        // --- Top bar: brand + section tabs + utility actions ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "3bot player",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Bot3Colors.Cyan,
                    modifier = Modifier.padding(end = 18.dp)
                )
                SectionTab("البث المباشر", state.type == ContentType.LIVE) { viewModel.selectType(ContentType.LIVE) }
                SectionTab("الأفلام", state.type == ContentType.VOD) { viewModel.selectType(ContentType.VOD) }
                SectionTab("المسلسلات", state.type == ContentType.SERIES) { viewModel.selectType(ContentType.SERIES) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTab("بحث", false, onOpenSearch)
                SectionTab("المفضلة", false, onOpenFavorites)
                SectionTab("السجل", false, onOpenHistory)
                SectionTab("خروج", false) { viewModel.logout(onLoggedOut) }
            }
        }

        Spacer(Modifier.height(20.dp))

        when {
            state.loading -> CenteredMessage("جارٍ تحميل المحتوى من سيرفر اشتراكك…")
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
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            CategoryRow(
                                name = "الكل",
                                selected = state.selectedCategoryId == null,
                                modifier = if (state.categories.isNotEmpty()) {
                                    Modifier.focusRequester(firstCategoryFocus)
                                } else Modifier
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
                        modifier = Modifier.weight(1.5f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(state.items, key = { _, item -> "${item.type}:${item.id}" }) { index, item ->
                            val target = item.toTarget()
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
                    val preview = state.preview
                    PreviewPanel(
                        target = preview,
                        isFavorite = preview != null && preview.key in favoriteKeys,
                        resumePositionMs = preview?.let { viewModel.resumePositionMs(it) } ?: 0,
                        onPlay = onPlay,
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        modifier = Modifier.weight(1.3f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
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
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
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
