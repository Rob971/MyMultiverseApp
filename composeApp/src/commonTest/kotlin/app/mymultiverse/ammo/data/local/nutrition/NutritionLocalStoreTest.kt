package app.mymultiverse.ammo.data.local.nutrition

import app.mymultiverse.ammo.data.repository.NutritionStorageCodec
import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem
import app.mymultiverse.ammo.domain.model.nutrition.WeeklyMealPlan
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class NutritionLocalStoreTest {

    private val weekKey = "2026-05-18"

    @Test
    fun saveGroceryItems_persistsUnderScopedKey() = runTest {
        val settings = MapSettings()
        val store = NutritionLocalStore(settings, householdId = "household-1", weekKey = weekKey)
        val items = listOf(GroceryItem("1", "Rice", false))

        store.saveGroceryItems(items)

        assertEquals(items, store.observeGroceryItems().first())
        assertEquals(
            items,
            NutritionLocalStore(settings, householdId = "household-1", weekKey = weekKey)
                .observeGroceryItems()
                .first(),
        )
    }

    @Test
    fun applyPayload_updatesGroceryFromRemoteBlob() = runTest {
        val settings = MapSettings()
        val store = NutritionLocalStore(settings, householdId = "household-1", weekKey = weekKey)
        val payload = store.encodeGrocery(listOf(GroceryItem("1", "Beans", true)))

        store.applyPayload("grocery", payload)

        assertEquals("Beans", store.observeGroceryItems().first().single().label)
        assertEquals(true, store.observeGroceryItems().first().single().isChecked)
    }

    @Test
    fun personalAndHouseholdScopes_useSeparateKeys() = runTest {
        val settings = MapSettings()
        val personal = NutritionLocalStore(settings, householdId = null, weekKey = weekKey)
        val shared = NutritionLocalStore(settings, householdId = "household-1", weekKey = weekKey)

        personal.saveGroceryItems(listOf(GroceryItem("p", "Personal", false)))
        shared.saveGroceryItems(listOf(GroceryItem("s", "Shared", false)))

        assertEquals("Personal", personal.observeGroceryItems().first().single().label)
        assertEquals("Shared", shared.observeGroceryItems().first().single().label)
    }

    @Test
    fun applyPayload_mealPlan_roundTrips() = runTest {
        val settings = MapSettings()
        val store = NutritionLocalStore(settings, householdId = "household-1", weekKey = weekKey)
        val plan = WeeklyMealPlan(weekKey = weekKey)
        val payload = store.encodeMealPlan(plan)

        store.applyPayload("meal_plan", payload)

        assertEquals(weekKey, store.observeMealPlan().first().weekKey)
    }

    // ── Codec tests for GroceryCategory override ────────────────────────────────

    @Test
    fun `codec round trip with categoryOverride`() {
        val items = listOf(
            GroceryItem("1", "Milk", categoryOverride = GroceryCategory.DAIRY_EGGS),
            GroceryItem("2", "Bread", categoryOverride = null),
            GroceryItem("3", "Chicken", categoryOverride = GroceryCategory.MEAT_FISH),
        )
        val encoded = NutritionStorageCodec.encodeGrocery(items)
        val decoded = NutritionStorageCodec.decodeGrocery(encoded)
        assertEquals(items, decoded)
    }

    @Test
    fun `codec legacy 4-field record decodes with null override`() {
        // Simulate an old 4-field record (no categoryOverride field)
        val legacyRecord = "id1\u001Flabel1\u001Ffalse\u001Ffalse"
        val decoded = NutritionStorageCodec.decodeGrocery(legacyRecord)
        assertEquals(1, decoded.size)
        assertEquals(null, decoded.single().categoryOverride)
    }

    @Test
    fun `codec unknown enum name decodes to null`() {
        val items = listOf(
            GroceryItem("1", "Test", categoryOverride = GroceryCategory.PRODUCE),
        )
        val encoded = NutritionStorageCodec.encodeGrocery(items)
        // Replace PRODUCE with an unknown enum name
        val tampered = encoded.replace("PRODUCE", "UNKNOWN_CATEGORY")
        val decoded = NutritionStorageCodec.decodeGrocery(tampered)
        assertEquals(1, decoded.size)
        assertEquals(null, decoded.single().categoryOverride)
    }

    @Test
    fun `codec old decoder tolerates new 5-field record`() {
        // Simulate the OLD decodeGrocery body (ignoring field index 4)
        fun oldDecodeGrocery(raw: String?): List<GroceryItem> {
            if (raw.isNullOrBlank()) return emptyList()
            val RECORD = '\u001E'
            val FIELD = '\u001F'
            return raw.split(RECORD).mapNotNull { record ->
                val parts = record.split(FIELD)
                if (parts.size < 3) return@mapNotNull null
                GroceryItem(
                    id = parts[0],
                    label = parts[1],
                    isChecked = parts[2].toBooleanStrictOrNull() ?: false,
                    isPantryCheck = parts.getOrNull(3)?.toBooleanStrictOrNull() ?: false,
                )
            }
        }
        // New 5-field record
        val newRecord = "id1\u001Fmilk\u001Ffalse\u001Ffalse\u001FDAIRY_EGGS"
        val decoded = oldDecodeGrocery(newRecord)
        assertEquals(1, decoded.size)
        assertEquals("id1", decoded.single().id)
        assertEquals("milk", decoded.single().label)
        assertEquals(false, decoded.single().isChecked)
        assertEquals(false, decoded.single().isPantryCheck)
        // Old decoder doesn't read categoryOverride, so it stays null
        assertEquals(null, decoded.single().categoryOverride)
    }
}
