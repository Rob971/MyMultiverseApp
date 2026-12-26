package app.mymultiverse.ammo.domain.nutrition

import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem

/**
 * Builder for the ingredient-review bottom sheet that appears after Gemini returns
 * meal→grocery labels.  It partitions raw labels into three kinds:
 *
 *  - TO_BUY           (selected by default)
 *  - PANTRY_STAPLE    (unselected by default)
 *  - ALREADY_ON_LIST  (disabled, cannot toggle)
 *
 * Duplicates within the batch are collapsed using the same trim+lowercase rule as
 * [app.mymultiverse.ammo.presentation.screens.nutrition.NutritionScreenModel.appendMealGroceryLabels],
 * and the already-on-list check reuses [GroceryListPresentation.isDuplicateLabel] so
 * what the sheet shows and what gets added never disagree.
 */
object MealGroceryReview {

    enum class Kind { TO_BUY, PANTRY_STAPLE, ALREADY_ON_LIST }

    data class Line(
        val label: String,
        val category: GroceryCategory,
        val kind: Kind,
    )

    data class Review(
        val dayLabel: String,
        val slot: MealSlot,
        val dishText: String,
        val lines: List<Line>,
        /** Labels the user has selected to add. */
        val selected: Set<String>,
    )

    /**
     * Builds a [Review] from raw Gemini labels and the current grocery list.
     *
     * @param dayLabel  localized day name for the snackbar
     * @param slot      meal slot (Lunch / Dinner)
     * @param dishText  the meal text that was sent to Gemini
     * @param labels    raw labels returned by Gemini (language-matched to user's locale)
     * @param grocery   the current grocery list (for duplicate detection)
     */
    fun build(
        dayLabel: String,
        slot: MealSlot,
        dishText: String,
        labels: List<String>,
        grocery: List<GroceryItem>,
    ): Review {
        // Dedupe within batch — same rule as appendMealGroceryLabels
        val seenInBatch = mutableSetOf<String>()
        val distinct = mutableListOf<String>()
        labels.forEach { raw ->
            val label = raw.trim()
            val key = label.lowercase()
            if (label.isEmpty() || key in seenInBatch) return@forEach
            seenInBatch += key
            distinct += label
        }

        val lines = distinct.map { label ->
            val category = GroceryCategorizer.categorize(label)
            val kind = when {
                GroceryListPresentation.isDuplicateLabel(grocery, label) -> Kind.ALREADY_ON_LIST
                MealGroceryPartition.isPantryStaple(label) -> Kind.PANTRY_STAPLE
                else -> Kind.TO_BUY
            }
            Line(label = label, category = category, kind = kind)
        }

        // TO_BUY ordered by GroceryCategory enum then original order
        val toBuy = lines.filter { it.kind == Kind.TO_BUY }
            .sortedWith(compareBy<Line> { it.category.ordinal }.thenBy { lines.indexOf(it) })

        val other = lines.filter { it.kind != Kind.TO_BUY }

        val ordered = toBuy + other

        val defaultSelected = ordered
            .filter { it.kind == Kind.TO_BUY }
            .map { it.label }
            .toSet()

        return Review(
            dayLabel = dayLabel,
            slot = slot,
            dishText = dishText,
            lines = ordered,
            selected = defaultSelected,
        )
    }
}