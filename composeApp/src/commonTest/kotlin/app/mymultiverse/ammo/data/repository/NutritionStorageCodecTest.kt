package app.mymultiverse.ammo.data.repository

import app.mymultiverse.ammo.domain.model.nutrition.DayMeals
import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem
import app.mymultiverse.ammo.domain.model.nutrition.WeeklyMealPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NutritionStorageCodecTest {

    @Test
    fun encodeDecodeGrocery_roundTripsPantryFlag() {
        val items = listOf(
            GroceryItem(id = "1", label = "Salt", isPantryCheck = true),
            GroceryItem(id = "2", label = "Chicken", isPantryCheck = false),
        )

        val decoded = NutritionStorageCodec.decodeGrocery(NutritionStorageCodec.encodeGrocery(items))

        assertEquals(items, decoded)
    }

    @Test
    fun decodeGrocery_defaultsPantryFlagWhenMissing() {
        val raw = "1\u001FMilk\u001Ffalse"
        val decoded = NutritionStorageCodec.decodeGrocery(raw)

        assertFalse(decoded.single().isPantryCheck)
    }

    @Test
    fun encodeDecodeGrocery_roundTripsItems() {
        val items = listOf(
            GroceryItem(id = "1", label = "Milk", isChecked = false),
            GroceryItem(id = "2", label = "Tomatoes", isChecked = true),
        )

        val encoded = NutritionStorageCodec.encodeGrocery(items)
        val decoded = NutritionStorageCodec.decodeGrocery(encoded)

        assertEquals(items, decoded)
    }

    @Test
    fun decodeGrocery_returnsEmptyForNullOrBlank() {
        assertEquals(emptyList(), NutritionStorageCodec.decodeGrocery(null))
        assertEquals(emptyList(), NutritionStorageCodec.decodeGrocery("   "))
    }

    @Test
    fun decodeGrocery_skipsMalformedRecords() {
        val raw = "ok\u001Fmilk\u001Ffalse\u001Ebroken\u001Eid2\u001Flabel\u001Ftrue"
        val decoded = NutritionStorageCodec.decodeGrocery(raw)

        assertEquals(2, decoded.size)
        assertEquals("ok", decoded[0].id)
        assertEquals("id2", decoded[1].id)
    }

    @Test
    fun encodeGrocery_sanitizesFieldSeparatorInLabels() {
        val items = listOf(GroceryItem(id = "1", label = "weird\u001Flabel", isChecked = false))
        val decoded = NutritionStorageCodec.decodeGrocery(NutritionStorageCodec.encodeGrocery(items))

        assertEquals("weird label", decoded.single().label)
    }

    @Test
    fun encodeDecodeMealPlan_roundTripsSevenDays() {
        val weekKey = "2026-05-19"
        val plan = WeeklyMealPlan(
            weekKey = weekKey,
            days = List(WeeklyMealPlan.DAYS_IN_WEEK) { index ->
                DayMeals(lunch = "Lunch $index", dinner = "Dinner $index")
            },
        )

        val encoded = NutritionStorageCodec.encodeMealPlan(plan)
        val decoded = NutritionStorageCodec.decodeMealPlan(weekKey, encoded)

        assertEquals(plan, decoded)
    }

    @Test
    fun decodeMealPlan_padsShortDataToSevenDays() {
        val weekKey = "2026-05-19"
        val raw = "soup\u001Fstew"

        val decoded = NutritionStorageCodec.decodeMealPlan(weekKey, raw)

        assertEquals(WeeklyMealPlan.DAYS_IN_WEEK, decoded.days.size)
        assertEquals(DayMeals(lunch = "soup", dinner = "stew"), decoded.days.first())
        assertEquals(DayMeals(), decoded.days.last())
    }

    @Test
    fun decodeMealPlan_returnsEmptyWeekWhenRawMissing() {
        val decoded = NutritionStorageCodec.decodeMealPlan("2026-05-19", null)

        assertEquals("2026-05-19", decoded.weekKey)
        assertTrue(decoded.days.all { it == DayMeals() })
    }

    @Test
    fun encodeMealPlan_sanitizesFieldSeparatorInMealText() {
        val weekKey = "2026-05-19"
        val plan = WeeklyMealPlan(
            weekKey = weekKey,
            days = listOf(DayMeals(lunch = "a\u001Fb", dinner = "c\u001Fd")) +
                List(WeeklyMealPlan.DAYS_IN_WEEK - 1) { DayMeals() },
        )

        val decoded = NutritionStorageCodec.decodeMealPlan(weekKey, NutritionStorageCodec.encodeMealPlan(plan))

        assertEquals("a b", decoded.days.first().lunch)
        assertEquals("c d", decoded.days.first().dinner)
    }

    // ── Category override codec ─────────────────────────────────────────────────

    @Test
    fun encodeDecodeGrocery_roundTripsOverride() {
        val items = listOf(
            GroceryItem(id = "1", label = "Milk", categoryOverride = GroceryCategory.DAIRY_EGGS),
            GroceryItem(id = "2", label = "Chicken", categoryOverride = null),
        )
        val decoded = NutritionStorageCodec.decodeGrocery(NutritionStorageCodec.encodeGrocery(items))
        assertEquals(items, decoded)
    }

    @Test
    fun decodeGrocery_legacy4fieldDefaultsOverrideToNull() {
        val raw = "1\u001FMilk\u001Ffalse\u001Ffalse"
        val decoded = NutritionStorageCodec.decodeGrocery(raw)
        assertEquals(null, decoded.single().categoryOverride)
    }

    @Test
    fun decodeGrocery_legacy3fieldDefaultsOverrideToNull() {
        val raw = "1\u001FMilk\u001Ffalse"
        val decoded = NutritionStorageCodec.decodeGrocery(raw)
        assertEquals(null, decoded.single().categoryOverride)
    }

    @Test
    fun decodeGrocery_unknownEnumNameDecodesToNull() {
        val raw = "1\u001FMilk\u001Ffalse\u001Ffalse\u001FUNKNOWN_CATEGORY"
        val decoded = NutritionStorageCodec.decodeGrocery(raw)
        assertEquals(null, decoded.single().categoryOverride)
    }

    @Test
    fun decodeGrocery_oldDecoderBodyOnNew5FieldRecordYieldsSameItems() {
        // Verbatim copy of the OLD 4-field decodeGrocery body applied to a 5-field record
        fun oldDecodeGrocery(raw: String?): List<GroceryItem> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split('\u001E').mapNotNull { record ->
                val parts = record.split('\u001F')
                if (parts.size < 3) return@mapNotNull null
                GroceryItem(
                    id = parts[0],
                    label = parts[1],
                    isChecked = parts[2].toBooleanStrictOrNull() ?: false,
                    isPantryCheck = parts.getOrNull(3)?.toBooleanStrictOrNull() ?: false,
                )
            }
        }
        val encoded = NutritionStorageCodec.encodeGrocery(
            listOf(
                GroceryItem(id = "1", label = "Milk", categoryOverride = GroceryCategory.DAIRY_EGGS),
                GroceryItem(id = "2", label = "Bread"),
            )
        )
        val oldResult = oldDecodeGrocery(encoded)
        // The old decoder ignores the 5th field, so overrides are null
        assertEquals(2, oldResult.size)
        assertEquals(null, oldResult[0].categoryOverride)
        assertEquals(null, oldResult[1].categoryOverride)
        // But label, isChecked, isPantryCheck should match
        assertEquals("Milk", oldResult[0].label)
        assertEquals("Bread", oldResult[1].label)
    }
}
