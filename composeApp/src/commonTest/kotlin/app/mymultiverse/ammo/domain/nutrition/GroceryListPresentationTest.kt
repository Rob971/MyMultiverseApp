package app.mymultiverse.ammo.domain.nutrition

import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GroceryListPresentationTest {

    @Test
    fun partition_splitsActiveAndCompleted() {
        val items = listOf(
            GroceryItem("1", "Milk", isChecked = false),
            GroceryItem("2", "Bread", isChecked = true),
            GroceryItem("3", "Eggs", isChecked = false),
        )

        val sections = GroceryListPresentation.partition(items)

        assertEquals(listOf("Milk", "Eggs"), sections.active.map { it.label })
        assertEquals(listOf("Bread"), sections.completed.map { it.label })
    }

    @Test
    fun isDuplicateLabel_ignoresCaseAndWhitespace() {
        val items = listOf(GroceryItem("1", "Olive Oil", isChecked = false))

        assertTrue(GroceryListPresentation.isDuplicateLabel(items, "  olive oil "))
        assertFalse(GroceryListPresentation.isDuplicateLabel(items, "olive oil", excludingId = "1"))
    }

    @Test
    fun findItemByNormalizedLabel_returnsMatchingItem() {
        val milk = GroceryItem("1", "Milk", isChecked = false)
        val items = listOf(milk)

        assertEquals(milk, GroceryListPresentation.findItemByNormalizedLabel(items, "  milk "))
        assertEquals(null, GroceryListPresentation.findItemByNormalizedLabel(items, "Bread"))
    }

    @Test
    fun forShoppingDisplay_hidesCompletedWhenRequested() {
        val sections = GroceryListPresentation.Sections(
            active = listOf(GroceryItem("1", "Milk")),
            completed = listOf(GroceryItem("2", "Bread", isChecked = true)),
        )

        val hidden = GroceryListPresentation.forShoppingDisplay(sections, hideCompleted = true)
        val shown = GroceryListPresentation.forShoppingDisplay(sections, hideCompleted = false)

        assertEquals(emptyList(), hidden.completed)
        assertEquals(1, shown.completed.size)
    }

    @Test
    fun moveActiveItem_reordersUncheckedItemsOnly() {
        val items = listOf(
            GroceryItem("1", "Milk", isChecked = false),
            GroceryItem("2", "Bread", isChecked = false),
            GroceryItem("3", "Eggs", isChecked = true),
        )

        val movedDown = GroceryListPresentation.moveActiveItem(items, "1", direction = 1)
        assertEquals(listOf("Bread", "Milk", "Eggs"), movedDown.map { it.label })

        val movedUp = GroceryListPresentation.moveActiveItem(movedDown, "1", direction = -1)
        assertEquals(listOf("Milk", "Bread", "Eggs"), movedUp.map { it.label })
    }

    @Test
    fun partition_dropsDuplicateIds_keepingFirstOccurrence() {
        val items = listOf(
            GroceryItem("dup", "Milk", isChecked = false),
            GroceryItem("dup", "Duplicate Milk", isChecked = false),
            GroceryItem("3", "Eggs", isChecked = true),
        )

        val sections = GroceryListPresentation.partition(items)

        assertEquals(listOf("Milk"), sections.active.map { it.label })
        assertEquals(listOf("Eggs"), sections.completed.map { it.label })
    }

    @Test
    fun partition_dropsDuplicateAcrossSections() {
        val items = listOf(
            GroceryItem("shared", "Milk", isChecked = false),
            GroceryItem("shared", "Milk checked", isChecked = true),
        )

        val sections = GroceryListPresentation.partition(items)

        assertEquals(listOf("Milk"), sections.active.map { it.label })
        assertEquals(emptyList(), sections.completed.map { it.label })
    }

    @Test
    fun moveActiveItem_ignoresCheckedItems() {
        val items = listOf(
            GroceryItem("1", "Milk", isChecked = true),
            GroceryItem("2", "Bread", isChecked = false),
        )

        val result = GroceryListPresentation.moveActiveItem(items, "1", direction = 1)
        assertEquals(items, result)
    }

    // ── Category grouping ──────────────────────────────────────────────────────

    private val categorizer: (GroceryItem) -> GroceryCategory = { item ->
        item.categoryOverride ?: when {
            item.label.contains("milk", ignoreCase = true) ||
                item.label.contains("cheese", ignoreCase = true) ||
                item.label.contains("yogurt", ignoreCase = true) -> GroceryCategory.DAIRY_EGGS
            item.label.contains("chicken", ignoreCase = true) ||
                item.label.contains("beef", ignoreCase = true) ||
                item.label.contains("fish", ignoreCase = true) -> GroceryCategory.MEAT_FISH
            item.label.contains("bread", ignoreCase = true) ||
                item.label.contains("pane", ignoreCase = true) -> GroceryCategory.BAKERY
            item.label.contains("rice", ignoreCase = true) ||
                item.label.contains("pasta", ignoreCase = true) -> GroceryCategory.PANTRY
            else -> GroceryCategory.OTHER
        }
    }

    @Test
    fun `groupByCategory orders categories by enum`() {
        val items = listOf(
            GroceryItem("1", "Chicken"),
            GroceryItem("2", "Milk"),
            GroceryItem("3", "Bread"),
            GroceryItem("4", "Rice"),
            GroceryItem("5", "Unknown"),
        )
        val grouped = GroceryListPresentation.groupByCategory(items, categorizer)
        val catOrder = grouped.active.keys.toList()
        // PRODUCE comes before MEAT_FISH, MEAT_FISH before DAIRY_EGGS, etc.
        assertTrue(catOrder.indexOf(GroceryCategory.MEAT_FISH) < catOrder.indexOf(GroceryCategory.DAIRY_EGGS))
        assertTrue(catOrder.indexOf(GroceryCategory.DAIRY_EGGS) < catOrder.indexOf(GroceryCategory.BAKERY))
        assertTrue(catOrder.indexOf(GroceryCategory.BAKERY) < catOrder.indexOf(GroceryCategory.PANTRY))
    }

    @Test
    fun `groupByCategory omits empty categories`() {
        val items = listOf(
            GroceryItem("1", "Chicken"),
            GroceryItem("2", "Milk"),
        )
        val grouped = GroceryListPresentation.groupByCategory(items, categorizer)
        assertEquals(setOf(GroceryCategory.MEAT_FISH, GroceryCategory.DAIRY_EGGS), grouped.active.keys.toSet())
        assertFalse(GroceryCategory.BAKERY in grouped.active)
    }

    @Test
    fun `override beats auto in groupByCategory`() {
        val items = listOf(
            GroceryItem("1", "Chicken", categoryOverride = GroceryCategory.PANTRY),
        )
        val grouped = GroceryListPresentation.groupByCategory(items, categorizer)
        assertEquals(GroceryCategory.PANTRY, grouped.active.keys.single())
    }

    @Test
    fun `withinCategory reorder moves item within same category`() {
        val items = listOf(
            GroceryItem("1", "Milk"),
            GroceryItem("2", "Cheese"),
            GroceryItem("3", "Chicken"),
        )
        // Categorizer: milk/cheese -> DAIRY_EGGS, chicken -> MEAT_FISH
        val moved = GroceryListPresentation.moveActiveItemWithinCategory(items, "1", direction = 1, categorizer)
        // "1" (Milk, DAIRY_EGGS) should swap with "2" (Cheese, DAIRY_EGGS) within same category
        assertEquals(listOf("2", "1", "3"), moved.map { it.id })
    }

    @Test
    fun `withinCategory reorder of last item is a no-op`() {
        val items = listOf(
            GroceryItem("1", "Milk"),
            GroceryItem("2", "Chicken"),
        )
        val moved = GroceryListPresentation.moveActiveItemWithinCategory(items, "2", direction = 1, categorizer)
        assertEquals(items, moved)
    }

    @Test
    fun `populatedCategories returns only categories with unchecked items`() {
        val items = listOf(
            GroceryItem("1", "Chicken", isChecked = false),
            GroceryItem("2", "Milk", isChecked = true),
            GroceryItem("3", "Bread", isChecked = false),
        )
        val cats = GroceryListPresentation.populatedCategories(items, categorizer)
        assertEquals(listOf(GroceryCategory.MEAT_FISH, GroceryCategory.BAKERY), cats)
    }
}
