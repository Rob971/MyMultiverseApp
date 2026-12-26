package app.mymultiverse.ammo.domain.nutrition

import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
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

    // ── New category-count and resolution tests ──────────────────────────────────

    @Test
    fun `populatedCategoryCounts counts only given items in enum order`() {
        val items = listOf(
            GroceryItem("1", "Chicken"),          // MEAT_FISH
            GroceryItem("2", "Milk"),              // DAIRY_EGGS
            GroceryItem("3", "Bread"),             // BAKERY
            GroceryItem("4", "Chicken thighs"),    // MEAT_FISH
        )
        val counts = GroceryListPresentation.populatedCategoryCounts(items, categorizer)
        // Enum order: PRODUCE omitted (0), then MEAT_FISH, DAIRY_EGGS, BAKERY...
        val expected = linkedMapOf(
            GroceryCategory.MEAT_FISH to 2,
            GroceryCategory.DAIRY_EGGS to 1,
            GroceryCategory.BAKERY to 1,
        )
        assertEquals(expected, counts)
    }

    @Test
    fun `populatedCategoryCounts omits zero-count categories`() {
        val items = listOf(GroceryItem("1", "Chicken"))
        val counts = GroceryListPresentation.populatedCategoryCounts(items, categorizer)
        assertEquals(setOf(GroceryCategory.MEAT_FISH), counts.keys)
        assertFalse(GroceryCategory.DAIRY_EGGS in counts)
    }

    @Test
    fun `resolveSelectedCategory keeps populated selection`() {
        val counts = mapOf(GroceryCategory.MEAT_FISH to 3, GroceryCategory.BAKERY to 1)
        assertEquals(GroceryCategory.MEAT_FISH, GroceryListPresentation.resolveSelectedCategory(GroceryCategory.MEAT_FISH, counts))
        assertEquals(GroceryCategory.BAKERY, GroceryListPresentation.resolveSelectedCategory(GroceryCategory.BAKERY, counts))
    }

    @Test
    fun `resolveSelectedCategory returns null for emptied category`() {
        val counts = mapOf(GroceryCategory.MEAT_FISH to 3)
        assertEquals(null, GroceryListPresentation.resolveSelectedCategory(GroceryCategory.BAKERY, counts))
    }

    @Test
    fun `resolveSelectedCategory returns null for null input`() {
        val counts = mapOf(GroceryCategory.MEAT_FISH to 3)
        assertEquals(null, GroceryListPresentation.resolveSelectedCategory(null, counts))
    }

    @Test
    fun `populatedCategoryCounts feeds resolveSelectedCategory same as screen`() {
        // Model the screen derivation: counts from visibleItems, resolution from selectedCategory
        val items = listOf(
            GroceryItem("1", "Chicken"),   // MEAT_FISH
            GroceryItem("2", "Bread"),     // BAKERY
            GroceryItem("3", "Rice"),      // PANTRY
        )
        val counts = GroceryListPresentation.populatedCategoryCounts(items, categorizer)
        // After selecting BAKERY, counts still show DAIRY_EGGS=1 (if it existed)...
        // Verify that selecting a category with items keeps it
        assertEquals(GroceryCategory.BAKERY, GroceryListPresentation.resolveSelectedCategory(GroceryCategory.BAKERY, counts))
        // Verify that selecting an empty category falls back to All
        assertEquals(null, GroceryListPresentation.resolveSelectedCategory(GroceryCategory.DAIRY_EGGS, counts))
    }

    // ── groupAllByCategory tests ──────────────────────────────────────────────────

    @Test
    fun `groupAllByCategory groups all items including checked by category`() {
        val items = listOf(
            GroceryItem("1", "Chicken", isChecked = false),   // MEAT_FISH
            GroceryItem("2", "Milk", isChecked = true),        // DAIRY_EGGS (checked stays in aisle)
            GroceryItem("3", "Bread", isChecked = false),      // BAKERY
        )
        val grouped = GroceryListPresentation.groupAllByCategory(items, categorizer)
        assertEquals(3, grouped.values.sumOf { it.size })
        assertEquals(1, grouped[GroceryCategory.MEAT_FISH]?.size)
        assertEquals(1, grouped[GroceryCategory.DAIRY_EGGS]?.size)
        assertEquals(1, grouped[GroceryCategory.BAKERY]?.size)
    }

    @Test
    fun `groupAllByCategory preserves list order within group`() {
        val items = listOf(
            GroceryItem("1", "Milk"),           // DAIRY_EGGS
            GroceryItem("2", "Chicken"),        // MEAT_FISH
            GroceryItem("3", "Cheese"),         // DAIRY_EGGS
            GroceryItem("4", "Beef"),           // MEAT_FISH
        )
        val grouped = GroceryListPresentation.groupAllByCategory(items, categorizer)
        val meatFish = grouped[GroceryCategory.MEAT_FISH] ?: error("missing")
        val dairyEggs = grouped[GroceryCategory.DAIRY_EGGS] ?: error("missing")
        assertEquals(listOf("2", "4"), meatFish.map { it.id })
        assertEquals(listOf("1", "3"), dairyEggs.map { it.id })
    }

    @Test
    fun `groupAllByCategory override moves item to new group`() {
        // Item with categoryOverride PANTRY should be in PANTRY, not MEAT_FISH
        val items = listOf(
            GroceryItem("1", "Chicken", categoryOverride = GroceryCategory.PANTRY),
            GroceryItem("2", "Bread"),  // BAKERY
        )
        val grouped = GroceryListPresentation.groupAllByCategory(items, categorizer)
        assertEquals(GroceryCategory.PANTRY, grouped.keys.first { "1" in (grouped[it]?.map { i -> i.id } ?: emptyList()) })
    }

    @Test
    fun `groupAllByCategory omits empty categories`() {
        val items = listOf(GroceryItem("1", "Chicken"))
        val grouped = GroceryListPresentation.groupAllByCategory(items, categorizer)
        assertEquals(setOf(GroceryCategory.MEAT_FISH), grouped.keys)
        assertFalse(GroceryCategory.DAIRY_EGGS in grouped)
    }

    // ── fullListIndex ──────────────────────────────────────────────────────────────

    @Test
    fun `fullListIndex returns correct index in full list`() {
        val items = listOf(
            GroceryItem("1", "Milk", isChecked = false),
            GroceryItem("2", "Bread", isChecked = true),
            GroceryItem("3", "Eggs", isChecked = false),
        )
        assertEquals(0, GroceryListPresentation.fullListIndex(items, "1"))
        assertEquals(1, GroceryListPresentation.fullListIndex(items, "2"))
        assertEquals(2, GroceryListPresentation.fullListIndex(items, "3"))
    }

    @Test
    fun `fullListIndex differs from filtered index when hide-checked is on`() {
        val items = listOf(
            GroceryItem("1", "Milk", isChecked = false),
            GroceryItem("2", "Bread", isChecked = true),
            GroceryItem("3", "Eggs", isChecked = false),
        )
        val filtered = items.filter { !it.isChecked } // simulate hide-checked
        // filtered = [Milk(id=1), Eggs(id=3)]
        assertEquals(0, filtered.indexOfFirst { it.id == "1" })
        assertEquals(1, filtered.indexOfFirst { it.id == "3" })
        // But in the full list:
        assertEquals(0, GroceryListPresentation.fullListIndex(items, "1"))
        assertEquals(2, GroceryListPresentation.fullListIndex(items, "3"))
    }

    /** Negative control: using the filtered index would restore at the wrong position. */
    @Test
    fun `filtered index differs from full index for checked-out item`() {
        val items = listOf(
            GroceryItem("1", "Milk", isChecked = false),
            GroceryItem("2", "Bread", isChecked = true),
            GroceryItem("3", "Eggs", isChecked = false),
        )
        val filtered = items.filter { !it.isChecked }
        // Item "3" (Eggs) is at filtered index 1 but full index 2
        val wrongIndex = filtered.indexOfFirst { it.id == "3" }
        val correctIndex = GroceryListPresentation.fullListIndex(items, "3")
        assertEquals(1, wrongIndex)
        assertEquals(2, correctIndex)
        // Using wrongIndex to restore would insert Eggs at position 1 instead of 2
        val restoredWithWrongIndex = items.toMutableList().apply {
            // Simulate: delete item "3", then restore at wrongIndex (1)
            removeAt(2) // remove Eggs
            add(1, GroceryItem("3", "Eggs", isChecked = false)) // restore at wrong position
        }
        val restoredWithCorrectIndex = items.toMutableList().apply {
            removeAt(2)
            add(2, GroceryItem("3", "Eggs", isChecked = false))
        }
        // The wrong restore puts Eggs BEFORE Bread instead of AFTER Bread
        assertEquals(listOf("1", "3", "2"), restoredWithWrongIndex.map { it.id })
        assertEquals(listOf("1", "2", "3"), restoredWithCorrectIndex.map { it.id })
        assertNotEquals(restoredWithWrongIndex.map { it.id }, restoredWithCorrectIndex.map { it.id })
    }

}
