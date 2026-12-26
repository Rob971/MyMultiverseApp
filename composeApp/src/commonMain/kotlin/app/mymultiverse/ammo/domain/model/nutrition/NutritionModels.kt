package app.mymultiverse.ammo.domain.model.nutrition

data class GroceryItem(
    val id: String,
    val label: String,
    val isChecked: Boolean = false,
    val isPantryCheck: Boolean = false,
    val categoryOverride: GroceryCategory? = null,
)

data class DayMeals(
    val lunch: String = "",
    val dinner: String = "",
)

data class WeeklyMealPlan(
    val weekKey: String,
    val days: List<DayMeals> = List(DAYS_IN_WEEK) { DayMeals() },
) {
    companion object {
        const val DAYS_IN_WEEK = 7
    }
}
