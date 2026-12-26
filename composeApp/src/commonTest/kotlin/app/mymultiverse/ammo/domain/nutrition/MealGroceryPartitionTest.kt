package app.mymultiverse.ammo.domain.nutrition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MealGroceryPartitionTest {

    @Test
    fun partition_separatesPantryStaplesFromShopping() {
        val result = MealGroceryPartition.partition(
            listOf("Chicken breast", "Garlic", "Olive oil", "Salt", "Black pepper", "Broccoli"),
        )

        assertEquals(listOf("Chicken breast", "Broccoli"), result.shopping)
        assertTrue(result.pantryStaples.containsAll(listOf("Garlic", "Olive oil", "Salt", "Black pepper")))
    }

    @Test
    fun partition_skipsBlankLabels() {
        val result = MealGroceryPartition.partition(listOf("Milk", "  ", "Salt"))

        assertEquals(listOf("Milk"), result.shopping)
        assertEquals(listOf("Salt"), result.pantryStaples)
    }

    @Test
    fun partition_classifiesGarlicAsPantryAndPastaAsShopping() {
        val result = MealGroceryPartition.partition(listOf("Garlic", "Pasta"))

        assertEquals(listOf("Pasta"), result.shopping)
        assertEquals(listOf("Garlic"), result.pantryStaples)
    }

    @Test
    fun isPantryStaple_matchesCommonStaples() {
        assertTrue(MealGroceryPartition.isPantryStaple("Olive oil"))
        assertFalse(MealGroceryPartition.isPantryStaple("Chicken breast"))
    }
// ── Multilingual tests ─────────────────────────────────────────────────────────

    @Test
    fun isPantryStaple_italian() {
        assertTrue(MealGroceryPartition.isPantryStaple("sale"))
        assertTrue(MealGroceryPartition.isPantryStaple("pepe nero"))
        assertTrue(MealGroceryPartition.isPantryStaple("olio extravergine d'oliva"))
        assertTrue(MealGroceryPartition.isPantryStaple("aglio"))
        assertTrue(MealGroceryPartition.isPantryStaple("cipolla"))
        assertTrue(MealGroceryPartition.isPantryStaple("burro"))
        assertTrue(MealGroceryPartition.isPantryStaple("aceto"))
        assertTrue(MealGroceryPartition.isPantryStaple("brodo"))
        assertTrue(MealGroceryPartition.isPantryStaple("miele"))
        assertTrue(MealGroceryPartition.isPantryStaple("basilico"))
        assertTrue(MealGroceryPartition.isPantryStaple("zenzero"))
        assertTrue(MealGroceryPartition.isPantryStaple("salsa di soia"))
        assertTrue(MealGroceryPartition.isPantryStaple("cumino"))
        assertTrue(MealGroceryPartition.isPantryStaple("olio di sesamo"))
    }

    @Test
    fun isPantryStaple_french() {
        assertTrue(MealGroceryPartition.isPantryStaple("sel"))
        assertTrue(MealGroceryPartition.isPantryStaple("poivre"))
        assertTrue(MealGroceryPartition.isPantryStaple("huile"))
        assertTrue(MealGroceryPartition.isPantryStaple("ail"))
        assertTrue(MealGroceryPartition.isPantryStaple("beurre"))
        assertTrue(MealGroceryPartition.isPantryStaple("vinaigre"))
        assertTrue(MealGroceryPartition.isPantryStaple("miel"))
        assertTrue(MealGroceryPartition.isPantryStaple("bouillon"))
    }

    @Test
    fun isPantryStaple_spanish() {
        assertTrue(MealGroceryPartition.isPantryStaple("sal"))
        assertTrue(MealGroceryPartition.isPantryStaple("pimienta"))
        assertTrue(MealGroceryPartition.isPantryStaple("aceite"))
        assertTrue(MealGroceryPartition.isPantryStaple("ajo"))
        assertTrue(MealGroceryPartition.isPantryStaple("cebolla"))
        assertTrue(MealGroceryPartition.isPantryStaple("mantequilla"))
        assertTrue(MealGroceryPartition.isPantryStaple("vinagre"))
        assertTrue(MealGroceryPartition.isPantryStaple("caldo"))
        assertTrue(MealGroceryPartition.isPantryStaple("hierbas"))
    }

    @Test
    fun isPantryStaple_german() {
        assertTrue(MealGroceryPartition.isPantryStaple("salz"))
        assertTrue(MealGroceryPartition.isPantryStaple("pfeffer"))
        assertTrue(MealGroceryPartition.isPantryStaple("knoblauch"))
        assertTrue(MealGroceryPartition.isPantryStaple("zwiebel"))
        assertTrue(MealGroceryPartition.isPantryStaple("honig"))
        assertTrue(MealGroceryPartition.isPantryStaple("essig"))
        assertTrue(MealGroceryPartition.isPantryStaple("brühe"))
        assertTrue(MealGroceryPartition.isPantryStaple("kräuter"))
    }

    @Test
    fun isPantryStaple_nonStapleLookalikes() {
        assertFalse(MealGroceryPartition.isPantryStaple("bell pepper"))
        assertFalse(MealGroceryPartition.isPantryStaple("peperone"))
        assertFalse(MealGroceryPartition.isPantryStaple("peperoncino"))
        assertFalse(MealGroceryPartition.isPantryStaple("green onion"))
        assertFalse(MealGroceryPartition.isPantryStaple("scallion"))
        assertFalse(MealGroceryPartition.isPantryStaple("cipollotto"))
        assertFalse(MealGroceryPartition.isPantryStaple("ginger ale"))
    }

    @Test
    fun isPantryStaple_commonNonStaples() {
        assertFalse(MealGroceryPartition.isPantryStaple("Chicken breast"))
        assertFalse(MealGroceryPartition.isPantryStaple("Pasta"))
        assertFalse(MealGroceryPartition.isPantryStaple("Milk"))
        assertFalse(MealGroceryPartition.isPantryStaple("Apples"))
        assertFalse(MealGroceryPartition.isPantryStaple("Bread"))
        assertFalse(MealGroceryPartition.isPantryStaple("Cheese"))
        assertFalse(MealGroceryPartition.isPantryStaple("Eggs"))
        assertFalse(MealGroceryPartition.isPantryStaple("Yogurt"))
    }
}
