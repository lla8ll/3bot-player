package dev.bot3.player.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Build one lookup table off the UI thread and reuse existing item references. */
internal class Catalogue(val items: List<BrowseItem>) {
    private val categories = items.groupBy { it.categoryId }

    fun inCategory(id: String?): List<BrowseItem> =
        if (id == null) items else categories[id].orEmpty()

    suspend fun matching(query: String): List<BrowseItem> {
        val context = currentCoroutineContext()
        return items.filterIndexed { index, item ->
            if (index % 256 == 0) context.ensureActive()
            item.name.contains(query, ignoreCase = true)
        }
    }
}
