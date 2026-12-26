package app.mymultiverse.ammo.presentation.components

import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import kotlin.test.Test
import kotlin.test.assertNotNull

/**
 * Verifies that [groceryCategoryResource] is defined for every [GroceryCategory] entry.
 * This replaces the deleted [app.mymultiverse.ammo.presentation.screens.nutrition.groceryCategoryStringKey]
 * exhaustive-coverage test.
 */
class GroceryCategoryLabelTest {

    @Test
    fun `groceryCategoryResource covers all GroceryCategory entries`() {
        for (cat in GroceryCategory.entries) {
            assertNotNull(groceryCategoryResource(cat), "Missing resource for $cat")
        }
    }
}