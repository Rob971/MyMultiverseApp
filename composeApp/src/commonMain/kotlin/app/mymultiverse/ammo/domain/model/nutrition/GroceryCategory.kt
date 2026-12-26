package app.mymultiverse.ammo.domain.model.nutrition

/**
 * Grocery aisle/category for automatic grouping.
 *
 * Declaration order IS the display order on screen.
 * Language-neutral identifiers — never formatted English in the screen model.
 */
enum class GroceryCategory {
    PRODUCE,
    MEAT_FISH,
    DAIRY_EGGS,
    BAKERY,
    PANTRY,
    FROZEN,
    DRINKS,
    HOUSEHOLD,
    OTHER,
}