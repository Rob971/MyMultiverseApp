package app.mymultiverse.ammo.domain.nutrition

import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem

object GroceryListPresentation {

    data class Sections(
        val active: List<GroceryItem>,
        val completed: List<GroceryItem>,
    )

    fun partition(items: List<GroceryItem>): Sections {
        val seen = mutableSetOf<String>()
        val active = mutableListOf<GroceryItem>()
        val completed = mutableListOf<GroceryItem>()
        items.forEach { item ->
            if (!seen.add(item.id)) return@forEach
            if (item.isChecked) completed += item else active += item
        }
        return Sections(active = active, completed = completed)
    }

    /** Shopping mode: unchecked first; optionally omit completed from display. */
    fun forShoppingDisplay(sections: Sections, hideCompleted: Boolean): Sections =
        if (hideCompleted) {
            sections.copy(completed = emptyList())
        } else {
            sections
        }

    fun isDuplicateLabel(items: List<GroceryItem>, label: String, excludingId: String? = null): Boolean =
        findItemByNormalizedLabel(items, label, excludingId) != null

    fun findItemByNormalizedLabel(
        items: List<GroceryItem>,
        label: String,
        excludingId: String? = null,
    ): GroceryItem? {
        val normalized = label.trim().lowercase()
        if (normalized.isEmpty()) return null
        return items.firstOrNull { item ->
            item.id != excludingId && item.label.trim().lowercase() == normalized
        }
    }

    /** Moves an unchecked item up (-1) or down (+1) among active items; completed order is preserved. */
    fun moveActiveItem(items: List<GroceryItem>, itemId: String, direction: Int): List<GroceryItem> {
        if (direction == 0) return items
        val sections = partition(items)
        val active = sections.active.toMutableList()
        val fromIndex = active.indexOfFirst { it.id == itemId }
        if (fromIndex < 0) return items
        val toIndex = (fromIndex + direction).coerceIn(0, active.lastIndex)
        if (fromIndex == toIndex) return items
        val item = active.removeAt(fromIndex)
        active.add(toIndex, item)
        return active + sections.completed
    }

    // ── Category grouping ──────────────────────────────────────────────────────

    /**
     * Result of grouping items by category for display.
     */
    data class GroupedSections(
        val active: Map<GroceryCategory, List<GroceryItem>>,
        val completed: List<GroceryItem>,
    )

    /**
     * Groups active items by their effective category (auto or override).
     * Categories with no items are omitted. Order follows [GroceryCategory] enum.
     * Completed items are not grouped.
     */
    fun groupByCategory(
        items: List<GroceryItem>,
        categorizer: (GroceryItem) -> GroceryCategory = GroceryCategorizer::effectiveCategory,
    ): GroupedSections {
        val sections = partition(items)
        val grouped = LinkedHashMap<GroceryCategory, MutableList<GroceryItem>>()
        for (item in sections.active) {
            val cat = categorizer(item)
            grouped.getOrPut(cat) { mutableListOf() } += item
        }
        // Preserve enum order
        val ordered = mutableMapOf<GroceryCategory, List<GroceryItem>>()
        for (cat in GroceryCategory.entries) {
            grouped[cat]?.let { ordered[cat] = it }
        }
        return GroupedSections(active = ordered, completed = sections.completed)
    }

    /**
     * Moves an item within its current category group only.
     * Returns the same list if the move would cross a category boundary.
     */
    fun moveActiveItemWithinCategory(
        items: List<GroceryItem>,
        itemId: String,
        direction: Int,
        categorizer: (GroceryItem) -> GroceryCategory = GroceryCategorizer::effectiveCategory,
    ): List<GroceryItem> {
        if (direction == 0) return items
        val sections = partition(items)
        val active = sections.active.toMutableList()
        val fromIndex = active.indexOfFirst { it.id == itemId }
        if (fromIndex < 0) return items
        val item = active[fromIndex]
        val cat = categorizer(item)
        // Find bounds of the same category in the active list
        val sameCatIndices = active.indices.filter { categorizer(active[it]) == cat }
        val catFromPos = sameCatIndices.indexOf(fromIndex)
        if (catFromPos < 0) return items
        val catToPos = (catFromPos + direction).coerceIn(0, sameCatIndices.lastIndex)
        if (catFromPos == catToPos) return items
        val toIndex = sameCatIndices[catToPos]
        active.removeAt(fromIndex)
        active.add(toIndex, item)
        return active + sections.completed
    }

    /**
     * Returns the list of categories that have at least one visible item.
     */
    fun populatedCategories(
        items: List<GroceryItem>,
        categorizer: (GroceryItem) -> GroceryCategory = GroceryCategorizer::effectiveCategory,
    ): List<GroceryCategory> {
        val catSet = mutableSetOf<GroceryCategory>()
        for (item in items) {
            if (!item.isChecked) catSet += categorizer(item)
        }
        return GroceryCategory.entries.filter { it in catSet }
    }

    /**
     * Counts items per category for the given list (no partition by checked state).
     * Returns a map in enum order, omitting categories with zero count.
     */
    fun populatedCategoryCounts(
        items: List<GroceryItem>,
        categorizer: (GroceryItem) -> GroceryCategory = GroceryCategorizer::effectiveCategory,
    ): Map<GroceryCategory, Int> {
        val counts = LinkedHashMap<GroceryCategory, Int>()
        for (item in items) {
            val cat = categorizer(item)
            counts[cat] = (counts[cat] ?: 0) + 1
        }
        val ordered = LinkedHashMap<GroceryCategory, Int>()
        for (cat in GroceryCategory.entries) {
            counts[cat]?.let { ordered[cat] = it }
        }
        return ordered
    }

    /**
     * Resolves the effective selected category for filtering.
     * Returns `selected` if it is non-null and has count > 0, otherwise null (All).
     */
    fun resolveSelectedCategory(
        selected: GroceryCategory?,
        counts: Map<GroceryCategory, Int>,
    ): GroceryCategory? = if (selected != null && (counts[selected] ?: 0) > 0) selected else null

    /**
     * Groups ALL items (active and checked) by their effective category.
     * Categories with no items are omitted. Order follows [GroceryCategory] enum.
     * Within each category, items retain their original list order.
     * Checked items stay in their category group (no separate completed section).
     */
    fun groupAllByCategory(
        items: List<GroceryItem>,
        categorizer: (GroceryItem) -> GroceryCategory = GroceryCategorizer::effectiveCategory,
    ): Map<GroceryCategory, List<GroceryItem>> {
        val grouped = LinkedHashMap<GroceryCategory, MutableList<GroceryItem>>()
        for (item in items) {
            val cat = categorizer(item)
            grouped.getOrPut(cat) { mutableListOf() } += item
        }
        val ordered = LinkedHashMap<GroceryCategory, List<GroceryItem>>()
        for (cat in GroceryCategory.entries) {
            grouped[cat]?.let { ordered[cat] = it }
        }
        return ordered
    }
    /**
     * Returns the index of the item with the given [itemId] in [fullItems].
     * This is the correct index to use for delete-undo insertion into the full list,
     * as opposed to the index within a filtered sub-list.
     */
    fun fullListIndex(fullItems: List<GroceryItem>, itemId: String): Int =
        fullItems.indexOfFirst { it.id == itemId }
}
