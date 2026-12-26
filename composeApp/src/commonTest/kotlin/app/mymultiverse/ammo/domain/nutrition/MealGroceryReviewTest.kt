package app.mymultiverse.ammo.domain.nutrition

import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MealGroceryReviewTest {

    private val emptyGrocery = emptyList<GroceryItem>()

    @Test
    fun italianStaples_markedAsPantryStaple() {
        val review = MealGroceryReview.build(
            dayLabel = "Lunedì",
            slot = MealSlot.Lunch,
            dishText = "Pasta al pomodoro",
            labels = listOf("sale", "pepe nero", "olio extravergine", "aglio", "pollo", "latte", "mele"),
            grocery = emptyGrocery,
        )
        val sale = review.lines.first { it.label == "sale" }
        assertEquals(MealGroceryReview.Kind.PANTRY_STAPLE, sale.kind)
        assertFalse("sale" in review.selected)

        val pepe = review.lines.first { it.label == "pepe nero" }
        assertEquals(MealGroceryReview.Kind.PANTRY_STAPLE, pepe.kind)
        assertFalse("pepe nero" in review.selected)

        val olio = review.lines.first { it.label == "olio extravergine" }
        assertEquals(MealGroceryReview.Kind.PANTRY_STAPLE, olio.kind)
        assertFalse("olio extravergine" in review.selected)

        val aglio = review.lines.first { it.label == "aglio" }
        assertEquals(MealGroceryReview.Kind.PANTRY_STAPLE, aglio.kind)
        assertFalse("aglio" in review.selected)
    }

    @Test
    fun bellPepper_notMarkedAsStaple() {
        val review = MealGroceryReview.build(
            dayLabel = "Monday",
            slot = MealSlot.Dinner,
            dishText = "Stir fry",
            labels = listOf("bell pepper", "peperone", "chicken"),
            grocery = emptyGrocery,
        )
        val bell = review.lines.first { it.label == "bell pepper" }
        assertTrue(bell.kind != MealGroceryReview.Kind.PANTRY_STAPLE, "bell pepper should not be a staple")
        assertTrue("bell pepper" in review.selected)

        val peperone = review.lines.first { it.label == "peperone" }
        assertTrue(peperone.kind != MealGroceryReview.Kind.PANTRY_STAPLE, "peperone should not be a staple")
        assertTrue("peperone" in review.selected)
    }

    @Test
    fun nonStapleItems_markedToBuy() {
        val review = MealGroceryReview.build(
            dayLabel = "Monday",
            slot = MealSlot.Lunch,
            dishText = "Dinner",
            labels = listOf("pollo", "latte", "mele"),
            grocery = emptyGrocery,
        )
        for (line in review.lines) {
            assertEquals(MealGroceryReview.Kind.TO_BUY, line.kind, "${line.label} should be TO_BUY")
        }
        assertEquals(setOf("pollo", "latte", "mele"), review.selected)
    }

    @Test
    fun alreadyOnList_markedAlready() {
        val grocery = listOf(
            GroceryItem(id = "1", label = "Milk"),
            GroceryItem(id = "2", label = "milk"), // case variant
        )
        val review = MealGroceryReview.build(
            dayLabel = "Monday",
            slot = MealSlot.Lunch,
            dishText = "Cereal",
            labels = listOf("Milk", "Bread", "Eggs"),
            grocery = grocery,
        )
        val milkLine = review.lines.first { it.label == "Milk" }
        assertEquals(MealGroceryReview.Kind.ALREADY_ON_LIST, milkLine.kind)
        assertFalse("Milk" in review.selected)

        // Bread and Eggs are new
        val breadLine = review.lines.first { it.label == "Bread" }
        assertEquals(MealGroceryReview.Kind.TO_BUY, breadLine.kind)
        assertTrue("Bread" in review.selected)
    }

    @Test
    fun duplicatesInBatch_collapsed() {
        val review = MealGroceryReview.build(
            dayLabel = "Monday",
            slot = MealSlot.Lunch,
            dishText = "Test",
            labels = listOf("Milk", "  milk  ", "MILK", "Bread"),
            grocery = emptyGrocery,
        )
        assertEquals(2, review.lines.size, "Duplicates should be collapsed to 2 lines")
        assertTrue(review.lines.any { it.label == "Milk" || it.label == "  milk  " || it.label == "MILK" })
        assertTrue(review.lines.any { it.label == "Bread" })
    }

    @Test
    fun toBuyOrderedByCategoryEnum() {
        val review = MealGroceryReview.build(
            dayLabel = "Monday",
            slot = MealSlot.Lunch,
            dishText = "Test",
            labels = listOf("Salt", "Chicken", "Apple", "Pasta"),
            grocery = emptyGrocery,
        )
        // Salt, Pasta → PANTRY_STAPLE → not TO_BUY
        // Chicken → MEAT_FISH, Apple → PRODUCE
        // TO_BUY lines should be ordered by GroceryCategory enum: PRODUCE(0) then MEAT_FISH(1)
        val toBuyLabels = review.lines
            .filter { it.kind == MealGroceryReview.Kind.TO_BUY }
            .map { it.label }
        // Apple (PRODUCE) should come before Chicken (MEAT_FISH)
        val appleIndex = toBuyLabels.indexOf("Apple")
        val chickenIndex = toBuyLabels.indexOf("Chicken")
        assertTrue(appleIndex >= 0, "Apple should be TO_BUY")
        assertTrue(chickenIndex >= 0, "Chicken should be TO_BUY")
        assertTrue(appleIndex < chickenIndex, "Apple (PRODUCE) should come before Chicken (MEAT_FISH)")
    }

    @Test
    fun blankLabels_skipped() {
        val review = MealGroceryReview.build(
            dayLabel = "Monday",
            slot = MealSlot.Lunch,
            dishText = "Test",
            labels = listOf("", "  ", "Milk"),
            grocery = emptyGrocery,
        )
        assertEquals(1, review.lines.size)
        assertEquals("Milk", review.lines.single().label)
    }
}