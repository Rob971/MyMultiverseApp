package app.mymultiverse.ammo.domain.nutrition

import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem
import kotlin.test.Test
import kotlin.test.assertEquals

class GroceryCategorizerTest {

    @Test
    fun `680 g sovracosce di pollo disossate is MEAT_FISH`() {
        assertEquals(GroceryCategory.MEAT_FISH, GroceryCategorizer.categorize("680 g sovracosce di pollo disossate"))
    }

    @Test
    fun `150 g cipolla is PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("150 g cipolla"))
    }

    @Test
    fun `aglio is PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("aglio"))
    }

    @Test
    fun `peperone is PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("peperone"))
    }

    @Test
    fun `bell pepper is PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("bell pepper"))
    }

    @Test
    fun `pepe nero is PANTRY`() {
        assertEquals(GroceryCategory.PANTRY, GroceryCategorizer.categorize("pepe nero"))
    }

    @Test
    fun `salsa di soia is PANTRY`() {
        assertEquals(GroceryCategory.PANTRY, GroceryCategorizer.categorize("salsa di soia"))
    }

    @Test
    fun `amido di mais is PANTRY`() {
        assertEquals(GroceryCategory.PANTRY, GroceryCategorizer.categorize("amido di mais"))
    }

    @Test
    fun `brodo di pollo is PANTRY (phrase beats pollo)`() {
        assertEquals(GroceryCategory.PANTRY, GroceryCategorizer.categorize("brodo di pollo"))
    }

    @Test
    fun `latte is DAIRY_EGGS`() {
        assertEquals(GroceryCategory.DAIRY_EGGS, GroceryCategorizer.categorize("latte"))
    }

    @Test
    fun `uova is DAIRY_EGGS`() {
        assertEquals(GroceryCategory.DAIRY_EGGS, GroceryCategorizer.categorize("uova"))
    }

    @Test
    fun `eggs is DAIRY_EGGS`() {
        assertEquals(GroceryCategory.DAIRY_EGGS, GroceryCategorizer.categorize("eggs"))
    }

    @Test
    fun `Mozzarella is DAIRY_EGGS`() {
        assertEquals(GroceryCategory.DAIRY_EGGS, GroceryCategorizer.categorize("Mozzarella"))
    }

    @Test
    fun `pane is BAKERY`() {
        assertEquals(GroceryCategory.BAKERY, GroceryCategorizer.categorize("pane"))
    }

    @Test
    fun `acqua frizzante is DRINKS`() {
        assertEquals(GroceryCategory.DRINKS, GroceryCategorizer.categorize("acqua frizzante"))
    }

    @Test
    fun `carta igienica is HOUSEHOLD`() {
        assertEquals(GroceryCategory.HOUSEHOLD, GroceryCategorizer.categorize("carta igienica"))
    }

    @Test
    fun `Pomodori is PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("Pomodori"))
    }

    @Test
    fun `pomodoro is PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("pomodoro"))
    }

    @Test
    fun `concentrato di pomodoro is PANTRY not PRODUCE`() {
        assertEquals(GroceryCategory.PANTRY, GroceryCategorizer.categorize("concentrato di pomodoro"))
    }

    @Test
    fun `Ginger is PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("Ginger"))
    }

    @Test
    fun `chicken thighs is MEAT_FISH`() {
        assertEquals(GroceryCategory.MEAT_FISH, GroceryCategorizer.categorize("chicken thighs"))
    }

    @Test
    fun `salmon is MEAT_FISH`() {
        assertEquals(GroceryCategory.MEAT_FISH, GroceryCategorizer.categorize("salmon"))
    }

    @Test
    fun `frozen peas is FROZEN`() {
        assertEquals(GroceryCategory.FROZEN, GroceryCategorizer.categorize("frozen peas"))
    }

    @Test
    fun `zzz unknown is OTHER`() {
        assertEquals(GroceryCategory.OTHER, GroceryCategorizer.categorize("zzz unknown"))
    }

    @Test
    fun `PERe with accent resolves to pera PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("PERÈ"))
    }

    @Test
    fun `empty label is OTHER`() {
        assertEquals(GroceryCategory.OTHER, GroceryCategorizer.categorize(""))
    }

    @Test
    fun `blank label is OTHER`() {
        assertEquals(GroceryCategory.OTHER, GroceryCategorizer.categorize("   "))
    }

    @Test
    fun `effectiveCategory uses override when set`() {
        val item = GroceryItem("1", "milk", categoryOverride = GroceryCategory.PANTRY)
        assertEquals(GroceryCategory.PANTRY, GroceryCategorizer.effectiveCategory(item))
    }

    @Test
    fun `effectiveCategory uses auto when no override`() {
        val item = GroceryItem("1", "latte")
        assertEquals(GroceryCategory.DAIRY_EGGS, GroceryCategorizer.effectiveCategory(item))
    }

    @Test
    fun `pollo semplice is MEAT_FISH`() {
        assertEquals(GroceryCategory.MEAT_FISH, GroceryCategorizer.categorize("pollo"))
    }

    @Test
    fun `olio d'oliva is PANTRY`() {
        assertEquals(GroceryCategory.PANTRY, GroceryCategorizer.categorize("olio d'oliva"))
    }

    @Test
    fun `yogurt greco is DAIRY_EGGS`() {
        assertEquals(GroceryCategory.DAIRY_EGGS, GroceryCategorizer.categorize("yogurt greco"))
    }

    @Test
    fun `peperonata is OTHER not PANTRY from pepe substring`() {
        // "peperonata" contains "pepe" as substring but not as whole token;
        // whole-token matching must not match "pepe" (PANTRY) inside "peperonata"
        assertEquals(GroceryCategory.OTHER, GroceryCategorizer.categorize("peperonata"))
    }

    // ── Leading-quantity stripping ───────────────────────────────────────────────

    @Test
    fun `2 lemons is PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("2 lemons"))
    }

    @Test
    fun `2 garlic is PRODUCE`() {
        assertEquals(GroceryCategory.PRODUCE, GroceryCategorizer.categorize("2 garlic"))
    }

    @Test
    fun `1 latte is DAIRY_EGGS`() {
        assertEquals(GroceryCategory.DAIRY_EGGS, GroceryCategorizer.categorize("1 latte"))
    }

    @Test
    fun `500 gtonno is OTHER (negative control for unit-letter boundary)`() {
        // Without the (?![a-z]) lookahead in LEADING_QUANTITY_REGEX, "500 g" would
        // be stripped, leaving "tonno" → MEAT_FISH (tuna). The lookahead prevents
        // matching "g" as a unit when followed by a letter, so "500 gtonno" stays
        // intact and is not a known item → OTHER.
        assertEquals(GroceryCategory.OTHER, GroceryCategorizer.categorize("500 gtonno"))
    }
}