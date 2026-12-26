package app.mymultiverse.ammo.presentation.screens.nutrition

import app.mymultiverse.ammo.data.observability.AppLogger
import app.mymultiverse.ammo.data.observability.NoOpCrashReporter
import app.mymultiverse.ammo.data.nutrition.GroceryGhostPairingDismissStore
import app.mymultiverse.ammo.data.service.LocalNutritionAiAssistantService
import app.mymultiverse.ammo.domain.observability.DiagnosticsContext
import app.mymultiverse.ammo.domain.model.nutrition.DayMeals
import app.mymultiverse.ammo.domain.model.nutrition.FavoriteDish
import app.mymultiverse.ammo.domain.model.nutrition.favoriteKeyFor
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem
import app.mymultiverse.ammo.domain.model.nutrition.WeeklyMealPlan
import app.mymultiverse.ammo.domain.repository.FavoriteDishesRepository
import app.mymultiverse.ammo.domain.repository.FavoriteMutationException
import app.mymultiverse.ammo.domain.repository.NutritionRepository
import app.mymultiverse.ammo.domain.model.sharing.HouseholdMember
import app.mymultiverse.ammo.domain.model.sharing.HouseholdMemberKind
import app.mymultiverse.ammo.domain.model.sharing.HouseholdMemberRole
import app.mymultiverse.ammo.presentation.navigation.HouseholdContext
import app.mymultiverse.ammo.presentation.di.FakeHouseholdCollaborationRepository
import app.mymultiverse.ammo.presentation.di.FakeHouseholdRepository
import app.mymultiverse.ammo.presentation.di.FakeNutritionSessionCoordinator
import app.mymultiverse.ammo.domain.nutrition.MealGroceryReview
import app.mymultiverse.ammo.domain.nutrition.MealPlanGenerationScope
import app.mymultiverse.ammo.domain.nutrition.MealSlot
import app.mymultiverse.ammo.domain.nutrition.NutritionAiMode
import app.mymultiverse.ammo.domain.nutrition.NutritionAiPlanner
import app.mymultiverse.ammo.domain.nutrition.NutritionCollaborationActivity
import app.mymultiverse.ammo.domain.nutrition.SeasonalWeekSuggester
import app.mymultiverse.ammo.domain.service.AiKeyNotConfiguredException
import app.mymultiverse.ammo.domain.service.GeminiApiException
import app.mymultiverse.ammo.domain.service.NutritionAiAssistantService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import com.russhwolf.settings.MapSettings
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NutritionScreenModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val weekKey = "2026-05-18"
    private lateinit var modelScope: CoroutineScope

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        modelScope = CoroutineScope(SupervisorJob() + testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Regression for v1.5.2 crash: NutritionScreenModel.init launches a coroutine that
     * accesses _aiState.  With Dispatchers.Main.immediate on the main thread the coroutine
     * runs synchronously during construction — before _aiState is initialized if it was
     * declared after the init block — causing a NullPointerException.
     *
     * Reproduces by creating the model with a NON-BLANK Gemini key so the init-block
     * coroutine does not exit early on the key.isBlank() check.
     */
    @Test
    fun construction_doesNotCrash_whenGeminiKeyIsConfigured() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val adviceWithKey = FakeNutritionAdviceService(configuredKey = "test-api-key")
        // Should not throw — _aiState must be initialized before the init block coroutine runs.
        val model = nutritionScreenModel(repository, advice = adviceWithKey, scope = modelScope)
        advanceUntilIdle()
        // Verify the model is functional after construction.
        assertIs<NutritionAiState.Idle>(model.aiState.value)
    }

    @Test
    fun addGroceryItem_trimsLabelAndPersists() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope) { "item-1" }

        assertTrue(model.addGroceryItem("  Olive oil  "))
        advanceUntilIdle()

        assertEquals(listOf(GroceryItem("item-1", "Olive oil", false)), repository.grocery.value)
    }

    @Test
    fun addGroceryItem_ignoresBlankInput() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope)

        assertFalse(model.addGroceryItem("   "))
        advanceUntilIdle()

        assertTrue(repository.grocery.value.isEmpty())
    }

    @Test
    fun toggleGroceryItem_flipsCheckedState() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(GroceryItem("1", "Rice", false))
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.toggleGroceryItem("1")
        advanceUntilIdle()

        assertTrue(repository.grocery.value.single().isChecked)
    }

    @Test
    fun addGroceryItem_mergesDuplicateLabelsSilently() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope) { "item-1" }

        assertTrue(model.addGroceryItem("Milk"))
        advanceUntilIdle()
        assertTrue(model.addGroceryItem(" milk "))
        advanceUntilIdle()

        assertEquals(1, repository.grocery.value.size)
    }

    @Test
    fun updateGroceryItemLabel_updatesExistingItem() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(GroceryItem("1", "Rice", false))
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        assertTrue(model.updateGroceryItemLabel("1", "Brown rice"))
        advanceUntilIdle()

        assertEquals("Brown rice", repository.grocery.value.single().label)
    }

    @Test
    fun updateGroceryItemLabel_rejectsBlankAndDuplicateLabels() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(
            GroceryItem("1", "Rice", false),
            GroceryItem("2", "Beans", false),
        )
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        assertFalse(model.updateGroceryItemLabel("1", "   "))
        assertFalse(model.updateGroceryItemLabel("1", " beans "))
        advanceUntilIdle()

        assertEquals(listOf("Rice", "Beans"), repository.grocery.value.map { it.label })
    }

    @Test
    fun restoreGroceryItem_insertsAtIndex() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(GroceryItem("2", "Beans", false))
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.restoreGroceryItem(GroceryItem("1", "Rice", false), index = 0)
        advanceUntilIdle()

        assertEquals(listOf("Rice", "Beans"), repository.grocery.value.map { it.label })
    }

    @Test
    fun restoreRemovedGroceryItem_readdsAtEndWithOriginalId() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(GroceryItem("2", "Beans", false))
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        val removed = GroceryItem("1", "Rice", isChecked = true)
        model.restoreRemovedGroceryItem(removed)
        advanceUntilIdle()

        // Re-added at the END of the list, keeping id, label and checked state.
        assertEquals(listOf(GroceryItem("2", "Beans", false), removed), repository.grocery.value)
    }

    @Test
    fun restoreRemovedGroceryItem_noopWhenIdAlreadyPresent() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(GroceryItem("1", "Rice", false))
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.restoreRemovedGroceryItem(GroceryItem("1", "Rice", isChecked = true))
        advanceUntilIdle()

        assertEquals(1, repository.grocery.value.size, "an existing id must not be re-added")
        assertEquals("Rice", repository.grocery.value.single().label)
    }

    @Test
    fun clearCheckedGroceryItems_removesOnlyChecked() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(
            GroceryItem("1", "Rice", false),
            GroceryItem("2", "Beans", true),
        )
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.clearCheckedGroceryItems()
        advanceUntilIdle()

        assertEquals("Rice", repository.grocery.value.single().label)
    }

    @Test
    fun restoreGroceryItemsSnapshot_restoresBulkClearedItemsInOriginalOrder() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(
            GroceryItem("1", "Rice", false),
            GroceryItem("2", "Beans", true),
            GroceryItem("3", "Milk", true),
        )
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        val snapshot = model.clearCheckedGroceryItems()
        advanceUntilIdle()
        assertEquals(listOf("Rice"), repository.grocery.value.map { it.label })

        model.restoreGroceryItemsSnapshot(snapshot)
        advanceUntilIdle()

        assertEquals(listOf("Rice", "Beans", "Milk"), repository.grocery.value.map { it.label })
    }

    @Test
    fun removeGroceryItem_deletesItem() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(
            GroceryItem("1", "Rice", false),
            GroceryItem("2", "Beans", false),
        )
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.removeGroceryItem("1")
        advanceUntilIdle()

        assertEquals("2", repository.grocery.value.single().id)
    }

    @Test
    fun moveActiveGroceryItem_reordersActiveItems() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(
            GroceryItem("1", "Milk", false),
            GroceryItem("2", "Bread", false),
            GroceryItem("3", "Eggs", true),
        )
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.moveActiveGroceryItem("1", direction = 1)
        advanceUntilIdle()

        assertEquals(listOf("Bread", "Milk", "Eggs"), repository.grocery.value.map { it.label })
    }

    @Test
    fun updateMeal_updatesLunchAndDinnerForDay() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.updateMeal(dayIndex = 2, lunch = "Quinoa bowl")
        advanceUntilIdle()
        model.updateMeal(dayIndex = 2, dinner = "Roast chicken")
        advanceUntilIdle()

        assertEquals("Quinoa bowl", repository.mealPlan.value.days[2].lunch)
        assertEquals("Roast chicken", repository.mealPlan.value.days[2].dinner)
    }

    @Test
    fun updateMeal_ignoresInvalidDayIndex() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.updateMeal(dayIndex = 99, lunch = "Ignored")
        advanceUntilIdle()

        assertEquals(DayMeals(), repository.mealPlan.value.days.first())
    }

    @Test
    fun askNutritionAdvice_successSetsAnswerState() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val advice = FakeNutritionAdviceService(answer = "Eat more vegetables.")
        val model = nutritionScreenModel(repository, advice, scope = modelScope)

        model.askNutritionAdvice("Vegetables?")
        advanceUntilIdle()

        assertIs<NutritionAiState.Advice>(model.aiState.value)
        assertEquals("Eat more vegetables.", (model.aiState.value as NutritionAiState.Advice).text)
    }

    @Test
    fun askNutritionAdvice_failureSetsErrorState() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val advice = FakeNutritionAdviceService(shouldFail = true, failureMessage = "empty_question")
        val model = nutritionScreenModel(repository, advice, scope = modelScope)

        model.askNutritionAdvice("")
        advanceUntilIdle()

        assertIs<NutritionAiState.Error>(model.aiState.value)
        assertEquals("empty_question", (model.aiState.value as NutritionAiState.Error).message)
    }

    @Test
    fun resetAiState_returnsToIdle() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope)
        model.askNutritionAdvice("Protein?")
        advanceUntilIdle()

        model.resetAiState()

        assertEquals(NutritionAiState.Idle, model.aiState.value)
    }

    @Test
    fun runAiAssistant_groceryMode_persistsReadOnlyAiGrocery() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(groceryLabels = listOf("Milk", "Eggs"))
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "ai-1" }

        model.runAiAssistant(NutritionAiMode.GroceryList, "high protein")
        advanceUntilIdle()

        val groceryState = model.aiState.value
        assertIs<NutritionAiState.GroceryList>(groceryState)
        assertEquals(2, groceryState.itemCount)
        assertEquals(2, repository.aiGrocery.value.size)
        assertEquals("Milk", repository.aiGrocery.value.first().label)
    }

    @Test
    fun runAiAssistant_groceryMode_usesSelectedLanguageForFoodSuggestions() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        var selectedLanguage = "es"
        val ai = LocalNutritionAiAssistantService(
            responseDelayMs = 0,
            currentLanguageCode = { selectedLanguage },
        )
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "ai-localized" }

        model.runAiAssistant(NutritionAiMode.GroceryList, "Almuerzos proteicos para la familia")
        advanceUntilIdle()

        assertIs<NutritionAiState.GroceryList>(model.aiState.value)
        assertTrue(repository.aiGrocery.value.any { it.label == "Pechuga de pollo" })
        assertTrue(repository.aiGrocery.value.none { it.label == "Chicken breast" })
    }

    @Test
    fun runAiAssistant_mealPlanMode_usesRegionalDishesForLanguage() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = LocalNutritionAiAssistantService(
            responseDelayMs = 0,
            currentLanguageCode = { "it" },
        )
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "mp-localized" }

        model.runAiAssistant(NutritionAiMode.MealPlan, "Pasto veloce 20 min")
        advanceUntilIdle()

        val state = model.aiState.value
        assertIs<NutritionAiState.MealPlanPreview>(state)
        // Regional Italian quick dishes — not translated English dish names
        assertTrue(state.plan.days.none { it.lunch == "20-min veggie omelette with toast" })
        assertTrue(state.plan.days.none { it.dinner == "20-min chicken stir-fry with rice" })
        // First regional Italian quick lunch
        assertTrue(state.plan.days[0].lunch == "Pasta aglio olio e peperoncino")
        assertTrue(state.plan.days.all { it.lunch.isNotBlank() && it.dinner.isNotBlank() })
    }

    @Test
    fun adoptAiGrocerySuggestion_movesItemToEditableListAndRemovesChip() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.aiGrocery.value = listOf(
            GroceryItem("ai-1", "Olive oil"),
            GroceryItem("ai-2", "Salt"),
        )
        val model = nutritionScreenModel(repository, scope = modelScope) { "grocery-1" }
        advanceUntilIdle()

        assertTrue(model.adoptAiGrocerySuggestion("ai-1"))
        advanceUntilIdle()

        assertEquals(listOf(GroceryItem("grocery-1", "Olive oil", false)), repository.grocery.value)
        assertEquals(listOf("Salt"), repository.aiGrocery.value.map { it.label })
    }

    @Test
    fun adoptAiGrocerySuggestion_whenDuplicateOnlyRemovesChip() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(GroceryItem("g-1", "Milk", false))
        repository.aiGrocery.value = listOf(GroceryItem("ai-1", "Milk"))
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        assertTrue(model.adoptAiGrocerySuggestion("ai-1"))
        advanceUntilIdle()

        assertEquals(1, repository.grocery.value.size)
        assertTrue(repository.aiGrocery.value.isEmpty())
    }

    @Test
    fun clearAiGrocery_returnsSnapshotAndRestoreRebuildsReadOnlyList() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.aiGrocery.value = listOf(
            GroceryItem("ai-1", "Spinach"),
            GroceryItem("ai-2", "Eggs"),
        )
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        val snapshot = model.clearAiGrocery()
        advanceUntilIdle()
        assertTrue(repository.aiGrocery.value.isEmpty())

        model.restoreAiGroceryItems(snapshot)
        advanceUntilIdle()

        assertEquals(listOf("Spinach", "Eggs"), repository.aiGrocery.value.map { it.label })
    }

    @Test
    fun runAiAssistant_mealPlanMode_previewsThenApplies() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService()
        val model = nutritionScreenModel(repository, ai, scope = modelScope)

        model.runAiAssistant(
            NutritionAiMode.MealPlan,
            "vegetarian",
            MealPlanGenerationScope.FullWeek,
        )
        advanceUntilIdle()

        assertIs<NutritionAiState.MealPlanPreview>(model.aiState.value)
        model.applyPreviewedMealPlan()
        advanceUntilIdle()

        assertEquals(NutritionAiState.Idle, model.aiState.value)
        assertTrue(repository.mealPlan.value.days.any { it.lunch.isNotBlank() })
    }

    @Test
    fun acceptPreviewedMeal_thenUndo_restoresPreviousValue() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService()
        val model = nutritionScreenModel(repository, ai, scope = modelScope)
        // Pre-fill day 0 lunch so accepting onto it is a "replace", not an "add".
        repository.mealPlan.value = repository.mealPlan.value.copy(
            days = repository.mealPlan.value.days.toMutableList().also {
                it[0] = it[0].copy(lunch = "Old Lunch")
            },
        )
        advanceUntilIdle()

        model.runAiAssistant(
            NutritionAiMode.MealPlan,
            "vegetarian",
            MealPlanGenerationScope.FullWeek,
        )
        advanceUntilIdle()

        val preview = model.aiState.value as? NutritionAiState.MealPlanPreview
        assertNotNull(preview)
        val suggested = preview.plan.days[0].lunch.trim()
        assertTrue(suggested.isNotBlank())

        assertTrue(model.acceptPreviewedMeal(0, MealSlot.Lunch))
        advanceUntilIdle()
        assertEquals(suggested, repository.mealPlan.value.days[0].lunch)

        model.undoMealPlanAccept()
        advanceUntilIdle()
        assertEquals("Old Lunch", repository.mealPlan.value.days[0].lunch)
    }

    @Test
    fun acceptPreviewedMeal_withoutPreview_returnsFalse() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        assertFalse(model.acceptPreviewedMeal(0, MealSlot.Lunch))
        assertNull(model.mealPlanAcceptUndo.value)
    }

    @Test
    fun acceptPreviewedMeal_twoQuickAccepts_applyBothSlots() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService()
        val model = nutritionScreenModel(repository, ai, scope = modelScope)
        model.runAiAssistant(
            NutritionAiMode.MealPlan,
            "vegetarian",
            MealPlanGenerationScope.FullWeek,
        )
        advanceUntilIdle()

        val preview = model.aiState.value as? NutritionAiState.MealPlanPreview
        assertNotNull(preview)
        val lunchSuggestion = preview.plan.days[0].lunch.trim()
        val dinnerSuggestion = preview.plan.days[0].dinner.trim()
        assertTrue(lunchSuggestion.isNotBlank())
        assertTrue(dinnerSuggestion.isNotBlank())

        // Two accepts in quick succession must not cancel each other's pending save.
        assertTrue(model.acceptPreviewedMeal(0, MealSlot.Lunch))
        assertTrue(model.acceptPreviewedMeal(0, MealSlot.Dinner))
        advanceUntilIdle()

        assertEquals(lunchSuggestion, repository.mealPlan.value.days[0].lunch)
        assertEquals(dinnerSuggestion, repository.mealPlan.value.days[0].dinner)
    }

    @Test
    fun resetAiState_clearsPendingAcceptUndo() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService()
        val model = nutritionScreenModel(repository, ai, scope = modelScope)
        model.runAiAssistant(
            NutritionAiMode.MealPlan,
            "vegetarian",
            MealPlanGenerationScope.FullWeek,
        )
        advanceUntilIdle()

        assertTrue(model.acceptPreviewedMeal(0, MealSlot.Lunch))
        advanceUntilIdle()
        assertNotNull(model.mealPlanAcceptUndo.value)

        // Closing the sheet calls resetAiState(); it must drop the pending undo so a
        // later reopen cannot offer an Undo that overwrites newer edits.
        model.resetAiState()
        assertNull(model.mealPlanAcceptUndo.value)
    }

    @Test
    fun toggleFavorite_addsThenRemovesFavorite() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val favorites = FakeFavoriteDishesRepository()
        val model = nutritionScreenModel(repository, favoriteRepository = favorites, scope = modelScope)
        advanceUntilIdle()

        model.toggleFavorite("Lentil Soup")
        advanceUntilIdle()
        assertEquals(1, favorites.mutableFavorites.value.size)
        assertEquals("Lentil Soup", favorites.mutableFavorites.value[0].label)
        assertEquals(FavoriteFeedback.Saved("Lentil Soup"), model.favoriteFeedback.value)

        model.consumeFavoriteFeedback()
        model.toggleFavorite("Lentil Soup")
        advanceUntilIdle()
        assertTrue(favorites.mutableFavorites.value.isEmpty())
        assertEquals(FavoriteFeedback.Removed("Lentil Soup"), model.favoriteFeedback.value)
    }

    @Test
    fun toggleFavorite_atCap_emitsCapReachedWithoutOptimisticWrite() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ten = (1..10).map { FavoriteDish(label = "Dish $it", normalisedLabel = "dish $it") }
        val favorites = FakeFavoriteDishesRepository(initial = ten)
        val model = nutritionScreenModel(repository, favoriteRepository = favorites, scope = modelScope)
        advanceUntilIdle()

        model.toggleFavorite("New Dish")
        advanceUntilIdle()

        assertEquals(FavoriteFeedback.CapReached("New Dish"), model.favoriteFeedback.value)
        assertEquals(10, favorites.mutableFavorites.value.size)
    }

    @Test
    fun replaceFavorite_replacesSelectedOnly() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ten = (1..10).map { FavoriteDish(label = "Dish $it", normalisedLabel = "dish $it") }
        val favorites = FakeFavoriteDishesRepository(initial = ten)
        val model = nutritionScreenModel(repository, favoriteRepository = favorites, scope = modelScope)
        advanceUntilIdle()

        model.replaceFavorite("dish 1", "New Dish")
        advanceUntilIdle()

        assertEquals(FavoriteFeedback.Replaced("New Dish"), model.favoriteFeedback.value)
        assertTrue(favorites.mutableFavorites.value.any { it.normalisedLabel == "new dish" })
        assertFalse(favorites.mutableFavorites.value.any { it.normalisedLabel == "dish 1" })
    }

    @Test
    fun toggleFavorite_offline_emitsOfflineErrorAndKeepsState() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val favorites = FakeFavoriteDishesRepository(
            failKind = FavoriteMutationException.Kind.OFFLINE,
        )
        val model = nutritionScreenModel(repository, favoriteRepository = favorites, scope = modelScope)
        advanceUntilIdle()

        model.toggleFavorite("Lentil Soup")
        advanceUntilIdle()

        assertEquals(FavoriteFeedback.OfflineError, model.favoriteFeedback.value)
        assertTrue(favorites.mutableFavorites.value.isEmpty())
    }

    @Test
    fun viewerRole_blocksGroceryWrites() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val householdRepository = FakeHouseholdRepository(role = HouseholdMemberRole.Viewer)
        val model = nutritionScreenModel(
            repository = repository,
            householdRepository = householdRepository,
            scope = modelScope,
        ) { "item-1" }
        advanceUntilIdle()

        assertFalse(model.canWriteHouseholdData.value)
        assertFalse(model.addGroceryItem("Milk"))
        advanceUntilIdle()
        assertTrue(repository.grocery.value.isEmpty())
    }
    @Test
    fun viewerRole_blocksGenerateGroceryForMeal() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.mealPlan.value = repository.mealPlan.value.copy(
            days = repository.mealPlan.value.days.toMutableList().also {
                it[0] = it[0].copy(lunch = "Pasta carbonara")
            },
        )
        val householdRepository = FakeHouseholdRepository(role = HouseholdMemberRole.Viewer)
        val model = nutritionScreenModel(
            repository = repository,
            householdRepository = householdRepository,
            scope = modelScope,
        )
        advanceUntilIdle()

        assertFalse(model.canWriteHouseholdData.value)
        assertNull(model.mealGroceryLoading.value)

        model.generateGroceryForMeal(0, MealSlot.Lunch, "Monday")
        advanceUntilIdle()

        // Viewer guard prevents any publication: no loading, no review, no result, no network call
        assertNull(model.mealGroceryLoading.value)
        assertNull(model.mealGroceryReview.value)
        assertNull(model.mealGroceryResult.value)
        assertTrue(repository.grocery.value.isEmpty())
    }



    @Test
    fun activateHousehold_delegatesToSessionCoordinatorAndRefreshesMembers() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val session = nutritionSession(repository)
        val collaborationRepository = FakeHouseholdCollaborationRepository()
        val model = NutritionScreenModel(
            session = session,
            householdRepository = FakeHouseholdRepository(),
            collaborationRepository = collaborationRepository,
            aiAssistant = FakeNutritionAdviceService(),
            favoriteDishesRepository = FakeFavoriteDishesRepository(),
            ghostPairingDismissStore = GroceryGhostPairingDismissStore(MapSettings()),
            logger = AppLogger(NoOpCrashReporter(), DiagnosticsContext(sessionId = "test")),
            scope = modelScope,
        )
        val household = HouseholdContext(
            id = "household-99",
            name = "Cornano",
            ownerId = "owner-carola",
            ownerDisplayName = "Carola Zeno",
        )

        model.activateHousehold(household)
        advanceUntilIdle()

        assertEquals("household-99", session.activatedHouseholdId)
        assertEquals(1, collaborationRepository.refreshMembersCalls)
    }

    @Test
    fun showGroceryPartnerNudge_trueWhenTwoMembersAreLoaded() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val collaborationRepository = FakeHouseholdCollaborationRepository()
        collaborationRepository.seedMember(
            householdId = "test-household",
            member = HouseholdMember(
                id = "member-2",
                householdId = "test-household",
                kind = HouseholdMemberKind.Person,
                displayName = "Partner",
                role = HouseholdMemberRole.Editor,
                referenceId = "partner-1",
            ),
            ownerId = "owner-1",
            ownerDisplayName = "Owner",
        )
        val model = nutritionScreenModel(
            repository = repository,
            collaborationRepository = collaborationRepository,
            scope = modelScope,
        )
        val showGroceryNudge = async { model.showGroceryPartnerNudge.first { it } }
        val showMealPlanNudge = async { model.showMealPlanPartnerNudge.first { it } }
        advanceUntilIdle()

        assertTrue(showGroceryNudge.await())
        assertTrue(showMealPlanNudge.await())
    }

    @Test
    fun generateGroceryForMeal_showsReviewInsteadOfAppending() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(mealGroceryLabels = listOf("Chicken", "Pasta"))
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "meal-g1" }

        model.updateMeal(0, lunch = "Pasta carbonara")
        advanceUntilIdle()
        model.generateGroceryForMeal(0, MealSlot.Lunch, "Monday")
        advanceUntilIdle()

        // Grocery list is UNCHANGED after generateGroceryForMeal
        assertTrue(repository.grocery.value.isEmpty())
        // Review is published instead
        val review = model.mealGroceryReview.value
        assertNotNull(review)
        assertEquals("Monday", review.dayLabel)
        assertEquals(MealSlot.Lunch, review.slot)
        assertEquals("Pasta carbonara", review.dishText)
        // Both are non-staples → TO_BUY, selected by default
        assertEquals(setOf("Chicken", "Pasta"), review.selected)
        assertNull(model.mealGroceryResult.value)
    }

    @Test
    fun generateGroceryForMeal_secondRequestWhileReviewPendingDoesNotReplaceReview() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(mealGroceryLabels = listOf("Chicken", "Pasta"))
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "meal-g-guard" }

        model.updateMeal(0, lunch = "Pasta carbonara", dinner = "Soup")
        advanceUntilIdle()
        model.generateGroceryForMeal(0, MealSlot.Lunch, "Monday")
        advanceUntilIdle()
        model.toggleMealGroceryReviewLine("Chicken")
        val first = model.mealGroceryReview.value
        assertNotNull(first)

        // A second request while the first review is open is ignored.
        model.generateGroceryForMeal(0, MealSlot.Dinner, "Monday")
        advanceUntilIdle()

        assertEquals(first, model.mealGroceryReview.value)
        assertEquals(MealSlot.Lunch, model.mealGroceryReview.value?.slot)
    }

    @Test
    fun generateGroceryForMeal_duplicateGroceryLabelsMarkedAlreadyOnList() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(GroceryItem("g-1", "Pasta"))
        val ai = FakeNutritionAdviceService(mealGroceryLabels = listOf("Chicken", "Pasta"))
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "meal-g2" }

        model.updateMeal(0, lunch = "Pasta carbonara")
        advanceUntilIdle()
        model.generateGroceryForMeal(0, MealSlot.Lunch, "Monday")
        advanceUntilIdle()

        val review = model.mealGroceryReview.value
        assertNotNull(review)
        // "Pasta" is already on the list → ALREADY_ON_LIST
        val pastaLine = review.lines.first { it.label == "Pasta" }
        assertEquals(MealGroceryReview.Kind.ALREADY_ON_LIST, pastaLine.kind)
        assertTrue("Pasta" !in review.selected)
        // "Chicken" is new → TO_BUY
        val chickenLine = review.lines.first { it.label == "Chicken" }
        assertEquals(MealGroceryReview.Kind.TO_BUY, chickenLine.kind)
        assertTrue("Chicken" in review.selected)
        // Grocery list is unchanged
        assertEquals(1, repository.grocery.value.size)
        assertNull(model.mealGroceryResult.value)
    }

    @Test
    fun confirmMealGroceryReview_appendsSelectedItems() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(mealGroceryLabels = listOf("Chicken", "Pasta"))
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "meal-g3" }

        model.updateMeal(0, lunch = "Pasta carbonara")
        advanceUntilIdle()
        model.generateGroceryForMeal(0, MealSlot.Lunch, "Monday")
        advanceUntilIdle()

        // Deselect "Pasta", confirm only "Chicken"
        model.toggleMealGroceryReviewLine("Pasta")
        model.confirmMealGroceryReview()
        advanceUntilIdle()

        assertEquals(setOf("Chicken"), repository.grocery.value.map { it.label }.toSet())
        assertEquals(1, model.mealGroceryResult.value?.itemCount)
        assertNull(model.mealGroceryReview.value)
    }

    @Test
    fun dismissMealGroceryReview_addsNothing() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(mealGroceryLabels = listOf("Chicken", "Pasta"))
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "meal-g4" }

        model.updateMeal(0, lunch = "Pasta carbonara")
        advanceUntilIdle()
        model.generateGroceryForMeal(0, MealSlot.Lunch, "Monday")
        advanceUntilIdle()

        assertNotNull(model.mealGroceryReview.value)

        model.dismissMealGroceryReview()
        advanceUntilIdle()

        assertTrue(repository.grocery.value.isEmpty())
        assertNull(model.mealGroceryReview.value)
        assertNull(model.mealGroceryResult.value)
    }

    @Test
    fun confirmMealGroceryReview_addsAllSelected() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(mealGroceryLabels = listOf("Chicken", "Pasta", "Salt"))
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "meal-g5" }

        model.updateMeal(0, lunch = "Pasta carbonara")
        advanceUntilIdle()
        model.generateGroceryForMeal(0, MealSlot.Lunch, "Monday")
        advanceUntilIdle()

        val review = model.mealGroceryReview.value
        assertNotNull(review)
        // Salt is a pantry staple → unselected by default
        val saltLine = review.lines.first { it.label == "Salt" }
        assertEquals(MealGroceryReview.Kind.PANTRY_STAPLE, saltLine.kind)
        assertTrue("Salt" !in review.selected)

        // Confirm without selecting salt
        model.confirmMealGroceryReview()
        advanceUntilIdle()

        assertEquals(setOf("Chicken", "Pasta"), repository.grocery.value.map { it.label }.toSet())
        assertEquals(2, model.mealGroceryResult.value?.itemCount)
    }

    @Test
    fun generateGroceryForMeal_localizedDishName_producesLocalizedIngredients() = runTest(testDispatcher) {
        // End-to-end: Italian dish stored in plan → generateGroceryForMeal → review shows
        // localized labels → confirm adds them.
        // "Pollo alla cacciatora con olive e capperi" is an Italian regional protein lunch.
        val repository = FakeNutritionRepository(weekKey)
        repository.mealPlan.value = repository.mealPlan.value.copy(
            days = repository.mealPlan.value.days.toMutableList().also {
                it[0] = it[0].copy(lunch = "Pollo alla cacciatora con olive e capperi")
            },
        )
        val ai = LocalNutritionAiAssistantService(
            responseDelayMs = 0,
            currentLanguageCode = { "it" },
        )
        val model = nutritionScreenModel(repository, ai, scope = modelScope) { "meal-it-1" }
        advanceUntilIdle()

        model.generateGroceryForMeal(0, MealSlot.Lunch, "Lunedì")
        advanceUntilIdle()

        // Review is published with the Italian dish name
        val review = model.mealGroceryReview.value
        assertNotNull(review)
        assertEquals("Pollo alla cacciatora con olive e capperi", review.dishText)
        assertEquals("Lunedì", review.dayLabel)
        assertEquals(MealSlot.Lunch, review.slot)
        // Labels are localized (Italian, not English)
        assertTrue(review.lines.isNotEmpty())
        assertTrue(review.lines.any { it.label.contains("pollo", ignoreCase = true) || it.label.contains("Petto", ignoreCase = true) })
        assertTrue(review.lines.none { it.label == "Chicken breast" })

        // Confirm adds the selected labels
        model.confirmMealGroceryReview()
        advanceUntilIdle()

        assertTrue(repository.grocery.value.isNotEmpty())
        assertNull(model.mealGroceryReview.value)
    }



    @Test
    fun adoptAllAiGrocerySuggestions_leavesPantryStaplesSeparate() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.aiGrocery.value = listOf(
            GroceryItem("ai-1", "Milk"),
            GroceryItem("ai-2", "Salt", isPantryCheck = true),
        )
        val model = nutritionScreenModel(repository, scope = modelScope) { "grocery-1" }
        advanceUntilIdle()

        model.adoptAllAiGrocerySuggestions()
        advanceUntilIdle()

        assertEquals(1, repository.grocery.value.size)
        assertEquals("Milk", repository.grocery.value.single().label)
        assertEquals(listOf("Salt"), repository.aiGrocery.value.map { it.label })
    }

    @Test
    fun adoptAllAiGrocerySuggestions_movesDistinctItemsToEditableList() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.aiGrocery.value = listOf(
            GroceryItem("ai-1", "Milk"),
            GroceryItem("ai-2", "Eggs"),
        )
        val model = nutritionScreenModel(repository, scope = modelScope) {
            if (repository.grocery.value.isEmpty()) "grocery-1" else "grocery-2"
        }
        advanceUntilIdle()

        model.adoptAllAiGrocerySuggestions()
        advanceUntilIdle()

        assertEquals(setOf("Milk", "Eggs"), repository.grocery.value.map { it.label }.toSet())
        assertTrue(repository.aiGrocery.value.isEmpty())
        assertEquals(2, model.adoptAllGroceryResult.value)
    }

    @Test
    fun adoptAllAiGrocerySuggestions_whenAllDuplicates_reportsZeroAdopted() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        repository.grocery.value = listOf(
            GroceryItem("g-1", "Milk"),
            GroceryItem("g-2", "Eggs"),
        )
        repository.aiGrocery.value = listOf(
            GroceryItem("ai-1", "Milk"),
            GroceryItem("ai-2", "Eggs"),
        )
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.adoptAllAiGrocerySuggestions()
        advanceUntilIdle()

        assertEquals(2, repository.grocery.value.size)
        assertTrue(repository.aiGrocery.value.isEmpty())
        assertEquals(0, model.adoptAllGroceryResult.value)
    }

    @Test
    fun copyDinnerToTomorrowLunch_copiesTextToNextDay() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope)
        advanceUntilIdle()

        model.updateMeal(1, dinner = "Leftover stew")
        advanceUntilIdle()
        model.copyDinnerToTomorrowLunch(1)
        advanceUntilIdle()

        assertEquals("Leftover stew", repository.mealPlan.value.days[2].lunch)
    }

    @Test
    fun clearMealPlanWeek_resetsAllDays() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope)
        model.updateMeal(0, lunch = "Soup")
        advanceUntilIdle()

        model.clearMealPlanWeek()
        advanceUntilIdle()

        assertTrue(repository.mealPlan.value.days.all { it.lunch.isBlank() && it.dinner.isBlank() })
    }

    @Test
    fun generateGroceryForAllPlannedMeals_appendsDistinctGroceryItems() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(mealGroceryLabels = listOf("Garlic", "Pasta"))
        val model = nutritionScreenModel(repository, ai, scope = modelScope)
        model.updateMeal(0, lunch = "Pasta")
        model.updateMeal(0, dinner = "Salad")
        advanceUntilIdle()

        model.generateGroceryForAllPlannedMeals()
        advanceUntilIdle()

        assertTrue(repository.aiGrocery.value.isEmpty())
        assertEquals(setOf("Garlic", "Pasta"), repository.grocery.value.map { it.label }.toSet())
        assertIs<NutritionScreenModel.BulkMealGroceryResult>(model.bulkMealGroceryResult.value)
    }

    @Test
    fun addGroceryItem_showsGhostPairingOfferForTortillas() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope) { "new-item" }
        model.addGroceryItem("Tortillas")
        advanceUntilIdle()

        val offer = model.ghostPairingOffer.value
        assertNotNull(offer)
        assertEquals(3, offer.suggestions.size)
    }

    @Test
    fun acceptGhostPairing_addsSuggestedItems() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val model = nutritionScreenModel(repository, scope = modelScope) { "new-item" }
        model.addGroceryItem("Tortillas")
        advanceUntilIdle()

        model.acceptGhostPairing(listOf("Salsa", "Cheese", "Sour cream"))
        advanceUntilIdle()

        assertNull(model.ghostPairingOffer.value)
        val labels = repository.grocery.value.map { it.label }
        assertTrue(labels.contains("Tortillas"))
        assertTrue(labels.contains("Salsa"))
        assertTrue(labels.contains("Cheese"))
        assertTrue(labels.contains("Sour cream"))
    }

    @Test
    fun dismissGhostPairing_preventsRepeatOffer() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val dismissStore = GroceryGhostPairingDismissStore(MapSettings())
        val model = nutritionScreenModel(
            repository,
            scope = modelScope,
            ghostPairingDismissStore = dismissStore,
        ) { "new-item" }

        model.addGroceryItem("Tortillas")
        advanceUntilIdle()
        assertNotNull(model.ghostPairingOffer.value)

        model.dismissGhostPairing()
        advanceUntilIdle()
        assertNull(model.ghostPairingOffer.value)

        model.addGroceryItem("Tacos")
        advanceUntilIdle()
        assertNull(model.ghostPairingOffer.value)
    }

    @Test
    fun nudgePartnersToUpdateGroceryList_emitsSuccessWhenRepositorySucceeds() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val collaborationRepository = FakeHouseholdCollaborationRepository()
        collaborationRepository.seedMember(
            householdId = "test-household",
            member = HouseholdMember(
                id = "member-2",
                householdId = "test-household",
                kind = HouseholdMemberKind.Person,
                displayName = "Partner",
                role = HouseholdMemberRole.Editor,
                referenceId = "partner-1",
            ),
            ownerId = "owner-1",
            ownerDisplayName = "Owner",
        )
        val model = nutritionScreenModel(
            repository = repository,
            collaborationRepository = collaborationRepository,
            scope = modelScope,
        )
        advanceUntilIdle()

        model.nudgePartnersToUpdateGroceryList()
        advanceUntilIdle()

        assertEquals(1, collaborationRepository.nudgePartnersCalls)
        assertEquals("test-household", collaborationRepository.lastNudgeHouseholdId)
        assertEquals(weekKey, collaborationRepository.lastNudgeWeekKey)
        assertEquals(NutritionScreenModel.GroceryPartnerNudgeResult.Success, model.groceryPartnerNudgeResult.value)
    }

    @Test
    fun nudgePartnersToUpdateGroceryList_mapsCooldownError() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val collaborationRepository = FakeHouseholdCollaborationRepository().apply {
            nudgePartnersResult = Result.failure(IllegalStateException("grocery_nudge_cooldown"))
        }
        val model = nutritionScreenModel(
            repository = repository,
            collaborationRepository = collaborationRepository,
            scope = modelScope,
        )

        model.nudgePartnersToUpdateGroceryList()
        advanceUntilIdle()

        assertEquals(NutritionScreenModel.GroceryPartnerNudgeResult.Cooldown, model.groceryPartnerNudgeResult.value)
    }

    @Test
    fun nudgePartnersToUpdateMealPlan_emitsSuccessWhenRepositorySucceeds() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val collaborationRepository = FakeHouseholdCollaborationRepository()
        collaborationRepository.seedMember(
            householdId = "test-household",
            member = HouseholdMember(
                id = "member-2",
                householdId = "test-household",
                kind = HouseholdMemberKind.Person,
                displayName = "Partner",
                role = HouseholdMemberRole.Editor,
                referenceId = "partner-1",
            ),
            ownerId = "owner-1",
            ownerDisplayName = "Owner",
        )
        val model = nutritionScreenModel(
            repository = repository,
            collaborationRepository = collaborationRepository,
            scope = modelScope,
        )
        advanceUntilIdle()

        model.nudgePartnersToUpdateMealPlan()
        advanceUntilIdle()

        assertEquals(1, collaborationRepository.nudgeMealPlanPartnersCalls)
        assertEquals("test-household", collaborationRepository.lastNudgeHouseholdId)
        assertEquals(weekKey, collaborationRepository.lastNudgeWeekKey)
        assertEquals(NutritionScreenModel.MealPlanPartnerNudgeResult.Success, model.mealPlanPartnerNudgeResult.value)
    }

    @Test
    fun nudgePartnersToUpdateMealPlan_mapsCooldownError() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val collaborationRepository = FakeHouseholdCollaborationRepository().apply {
            nudgeMealPlanPartnersResult = Result.failure(IllegalStateException("meal_plan_nudge_cooldown"))
        }
        val model = nutritionScreenModel(
            repository = repository,
            collaborationRepository = collaborationRepository,
            scope = modelScope,
        )

        model.nudgePartnersToUpdateMealPlan()
        advanceUntilIdle()

        assertEquals(NutritionScreenModel.MealPlanPartnerNudgeResult.Cooldown, model.mealPlanPartnerNudgeResult.value)
    }

    // ── AI error classification ───────────────────────────────────────────────
    //
    // The app holds no Gemini key: every request goes through the ai-generate proxy.
    // A rejected request therefore means the SESSION is bad, the daily allowance is
    // spent, or the service is down — never "the user must paste an API key".

    @Test
    fun runAiAssistant_adviceMode_reportsServiceUnavailableWhenTheServiceHasNoKey() =
        runTest(testDispatcher) {
            val repository = FakeNutritionRepository(weekKey)
            val ai = FakeNutritionAdviceService(keyMissing = true)
            val model = nutritionScreenModel(repository, ai, scope = modelScope)

            model.runAiAssistant(NutritionAiMode.Advice, "What should I eat?")
            advanceUntilIdle()

            val state = model.aiState.value
            assertIs<NutritionAiState.Error>(state)
            assertEquals(AiErrorKind.ServiceUnavailable, state.kind)
        }

    @Test
    fun runAiAssistant_groceryMode_reportsServiceUnavailableWhenTheServiceHasNoKey() =
        runTest(testDispatcher) {
            val repository = FakeNutritionRepository(weekKey)
            val ai = FakeNutritionAdviceService(keyMissing = true)
            val model = nutritionScreenModel(repository, ai, scope = modelScope)

            model.runAiAssistant(NutritionAiMode.GroceryList, "high protein week")
            advanceUntilIdle()

            val state = model.aiState.value
            assertIs<NutritionAiState.Error>(state)
            assertEquals(AiErrorKind.ServiceUnavailable, state.kind)
        }

    /**
     * Regression: a rejected session token used to render an inline "paste your Gemini
     * API key" form. The key moved server-side, so nothing read what the user pasted and
     * the retry failed identically. 401/403 must ask the user to sign in again.
     */
    @Test
    fun runAiAssistant_mealPlanMode_authFailureAsksForSignIn_notAnApiKey() =
        runTest(testDispatcher) {
            val repository = FakeNutritionRepository(weekKey)
            val ai = FakeNutritionAdviceService(
                mealPlanFailure = GeminiApiException(
                    GeminiApiException.Reason.AUTH_ERROR,
                    httpStatus = 401,
                ),
            )
            val model = nutritionScreenModel(repository, ai, scope = modelScope)

            model.runAiAssistant(NutritionAiMode.MealPlan, "protein with rice")
            advanceUntilIdle()

            val state = model.aiState.value
            assertIs<NutritionAiState.Error>(state)
            assertEquals(AiErrorKind.SignInRequired, state.kind)
            assertEquals("gemini_auth_error", state.message)
        }

    @Test
    fun runAiAssistant_mealPlanMode_forbiddenAlsoAsksForSignIn() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(
            mealPlanFailure = GeminiApiException(
                GeminiApiException.Reason.AUTH_ERROR,
                httpStatus = 403,
            ),
        )
        val model = nutritionScreenModel(repository, ai, scope = modelScope)

        model.runAiAssistant(NutritionAiMode.MealPlan, "protein with rice")
        advanceUntilIdle()

        val state = model.aiState.value
        assertIs<NutritionAiState.Error>(state)
        assertEquals(AiErrorKind.SignInRequired, state.kind)
    }

    /** The daily quota shipped with the proxy: 429 must say so, not "try again". */
    @Test
    fun runAiAssistant_mealPlanMode_quotaExceededReportsTheDailyLimit() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(
            mealPlanFailure = GeminiApiException(
                GeminiApiException.Reason.HTTP_ERROR,
                httpStatus = 429,
            ),
        )
        val model = nutritionScreenModel(repository, ai, scope = modelScope)

        model.runAiAssistant(NutritionAiMode.MealPlan, "seasonal week")
        advanceUntilIdle()

        val state = model.aiState.value
        assertIs<NutritionAiState.Error>(state)
        assertEquals(AiErrorKind.DailyLimitReached, state.kind)
    }

    @Test
    fun runAiAssistant_mealPlanMode_serverKeyMissingReportsUnavailable() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(
            mealPlanFailure = GeminiApiException(
                GeminiApiException.Reason.HTTP_ERROR,
                httpStatus = 503,
            ),
        )
        val model = nutritionScreenModel(repository, ai, scope = modelScope)

        model.runAiAssistant(NutritionAiMode.MealPlan, "seasonal week")
        advanceUntilIdle()

        val state = model.aiState.value
        assertIs<NutritionAiState.Error>(state)
        assertEquals(AiErrorKind.ServiceUnavailable, state.kind)
    }

    @Test
    fun runAiAssistant_mealPlanMode_surfacesGeminiNetworkError() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(
            mealPlanFailure = GeminiApiException(GeminiApiException.Reason.NETWORK),
        )
        val model = nutritionScreenModel(repository, ai, scope = modelScope)

        model.runAiAssistant(NutritionAiMode.MealPlan, "protein with rice")
        advanceUntilIdle()

        val state = model.aiState.value
        assertIs<NutritionAiState.Error>(state)
        assertEquals(AiErrorKind.Network, state.kind)
        assertEquals("gemini_network_error", state.message)
    }

    @Test
    fun generateGroceryForMeal_reportsTheErrorKindInsteadOfPromptingForAKey() =
        runTest(testDispatcher) {
            val repository = FakeNutritionRepository(weekKey)
            repository.mealPlan.value = repository.mealPlan.value.copy(
                days = repository.mealPlan.value.days.toMutableList().also {
                    it[0] = it[0].copy(lunch = "Pasta carbonara")
                },
            )
            val ai = FakeNutritionAdviceService(keyMissing = true)
            val model = nutritionScreenModel(repository, ai, scope = modelScope)
            // Let the model collect the initial mealPlan state before generating.
            advanceUntilIdle()

            model.generateGroceryForMeal(0, MealSlot.Lunch, "Monday")
            advanceUntilIdle()

            val result = model.mealGroceryResult.value
            assertNotNull(result)
            assertTrue(result.isError)
            assertEquals(AiErrorKind.ServiceUnavailable, result.errorKind)
            assertNull(model.mealGroceryLoading.value)
            // Failure must not publish a review
            assertNull(model.mealGroceryReview.value)
        }

    // ── applying a generated plan ─────────────────────────────────────────────

    @Test
    fun applyPreviewedMealPlan_confirmsTheSaveOnceThePlanIsWritten() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService()
        val model = nutritionScreenModel(repository, ai, scope = modelScope)

        model.runAiAssistant(NutritionAiMode.MealPlan, "a full week")
        advanceUntilIdle()
        val preview = model.aiState.value
        assertIs<NutritionAiState.MealPlanPreview>(preview)
        assertNull(model.mealPlanAppliedFeedback.value)

        model.applyPreviewedMealPlan()
        advanceUntilIdle()

        assertEquals(preview.plan.days, repository.mealPlan.value.days)
        // Solo account: saved, but nobody else sees it.
        assertEquals(false, model.mealPlanAppliedFeedback.value)

        model.consumeMealPlanAppliedFeedback()
        assertNull(model.mealPlanAppliedFeedback.value)
    }


    // ── seasonal week (S4) ─────────────────────────────────────────────────────

    @Test
    fun suggestSeasonalWeek_showsTheWeekInTheMealPlanPreview() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val days = (1..7).map { DayMeals(lunch = "Lunch $it", dinner = "Dinner $it") }
        val suggester = object : SeasonalWeekSuggester {
            override suspend fun suggestWeek(currentPlan: WeeklyMealPlan) =
                Result.success(NutritionAiPlanner.MealPlanGeneration(days, "In season"))
        }
        val model = nutritionScreenModel(repository, scope = modelScope, seasonalWeekSuggester = suggester)
        advanceUntilIdle()

        model.suggestSeasonalWeek()
        advanceUntilIdle()

        val preview = assertIs<NutritionAiState.MealPlanPreview>(model.aiState.value)
        assertEquals(days, preview.plan.days)
        assertEquals("In season", preview.summary)
        assertEquals(MealPlanGenerationScope.FullWeek, preview.scope)
    }

    @Test
    fun suggestSeasonalWeek_failure_showsTheAiError() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val suggester = object : SeasonalWeekSuggester {
            override suspend fun suggestWeek(currentPlan: WeeklyMealPlan): Result<NutritionAiPlanner.MealPlanGeneration> =
                Result.failure(GeminiApiException(GeminiApiException.Reason.NETWORK))
        }
        val model = nutritionScreenModel(repository, scope = modelScope, seasonalWeekSuggester = suggester)
        advanceUntilIdle()

        model.suggestSeasonalWeek()
        advanceUntilIdle()

        assertIs<NutritionAiState.Error>(model.aiState.value)
    }

    // ── concurrent runAiAssistant cancellation ────────────────────────────────

    @Test
    fun runAiAssistant_secondCallCancelsPreviousAndReachesNewResult() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService(answer = "First answer")
        val model = nutritionScreenModel(repository, ai, scope = modelScope)

        // Launch first call — will be cancelled before completing
        model.runAiAssistant(NutritionAiMode.Advice, "First question")
        // Immediately launch second call (cancels first)
        model.runAiAssistant(NutritionAiMode.Advice, "Second question")
        advanceUntilIdle()

        // Final state must be Advice (not Loading or Idle from stale cancel)
        assertIs<NutritionAiState.Advice>(model.aiState.value)
    }

    @Test
    fun runAiAssistant_aiStateNeverLeftInLoadingAfterCompletion() = runTest(testDispatcher) {
        val repository = FakeNutritionRepository(weekKey)
        val ai = FakeNutritionAdviceService()
        val model = nutritionScreenModel(repository, ai, scope = modelScope)

        model.runAiAssistant(NutritionAiMode.Advice, "Any question")
        advanceUntilIdle()

        assertTrue(model.aiState.value !is NutritionAiState.Loading)
    }
}

private class FakeNutritionRepository(
    override val weekKey: String,
) : NutritionRepository {
    override val householdId: String? = "test-household"
    val grocery = MutableStateFlow<List<GroceryItem>>(emptyList())
    val aiGrocery = MutableStateFlow<List<GroceryItem>>(emptyList())
    val mealPlan = MutableStateFlow(WeeklyMealPlan(weekKey = weekKey))

    override fun observeGroceryItems(): Flow<List<GroceryItem>> = grocery

    override fun observeAiGroceryItems(): Flow<List<GroceryItem>> = aiGrocery

    override fun observeMealPlan(): Flow<WeeklyMealPlan> = mealPlan

    override suspend fun refreshFromRemote() {}

    override suspend fun saveGroceryItems(items: List<GroceryItem>) {
        grocery.value = items
    }

    override suspend fun saveAiGroceryItems(items: List<GroceryItem>) {
        aiGrocery.value = items
    }

    override suspend fun saveMealPlan(plan: WeeklyMealPlan) {
        mealPlan.value = plan
    }
}

private class FakeFavoriteDishesRepository(
    initial: List<FavoriteDish> = emptyList(),
    private var failKind: FavoriteMutationException.Kind? = null,
) : FavoriteDishesRepository {
    val mutableFavorites = MutableStateFlow(initial)
    override val favorites: StateFlow<List<FavoriteDish>> = mutableFavorites.asStateFlow()
    private val _remoteAvailable =
        MutableStateFlow(failKind != FavoriteMutationException.Kind.OFFLINE)
    override val remoteAvailable: StateFlow<Boolean> = _remoteAvailable.asStateFlow()

    override suspend fun refresh(): Result<Unit> = Result.success(Unit)

    override suspend fun addFavorite(label: String): Result<Unit> {
        failKind?.let { return Result.failure(FavoriteMutationException(it)) }
        val key = favoriteKeyFor(label)
        if (mutableFavorites.value.size >= 10) {
            return Result.failure(FavoriteMutationException(FavoriteMutationException.Kind.CAP_EXCEEDED))
        }
        mutableFavorites.value = mutableFavorites.value.filterNot { it.normalisedLabel == key } +
            FavoriteDish(label = label.trim(), normalisedLabel = key)
        return Result.success(Unit)
    }

    override suspend fun removeFavorite(normalisedLabel: String): Result<Unit> {
        failKind?.let { return Result.failure(FavoriteMutationException(it)) }
        mutableFavorites.value = mutableFavorites.value.filterNot { it.normalisedLabel == normalisedLabel }
        return Result.success(Unit)
    }

    override suspend fun replaceFavorite(removeNormalisedLabel: String, newLabel: String): Result<Unit> {
        failKind?.let { return Result.failure(FavoriteMutationException(it)) }
        val key = favoriteKeyFor(newLabel)
        mutableFavorites.value = mutableFavorites.value
            .filterNot { it.normalisedLabel == removeNormalisedLabel } +
            FavoriteDish(label = newLabel.trim(), normalisedLabel = key)
        return Result.success(Unit)
    }
}

private fun nutritionSession(
    repository: FakeNutritionRepository,
): FakeNutritionSessionCoordinator =
    FakeNutritionSessionCoordinator(repository)

private fun nutritionScreenModel(
    repository: FakeNutritionRepository,
    advice: NutritionAiAssistantService = FakeNutritionAdviceService(),
    householdRepository: FakeHouseholdRepository = FakeHouseholdRepository(),
    collaborationRepository: FakeHouseholdCollaborationRepository = FakeHouseholdCollaborationRepository(),
    favoriteRepository: FavoriteDishesRepository = FakeFavoriteDishesRepository(),
    ghostPairingDismissStore: GroceryGhostPairingDismissStore = GroceryGhostPairingDismissStore(MapSettings()),
    seasonalWeekSuggester: SeasonalWeekSuggester? = null,
    scope: CoroutineScope,
    newItemId: () -> String = { "item-1" },
): NutritionScreenModel =
    NutritionScreenModel(
        session = nutritionSession(repository),
        householdRepository = householdRepository,
        collaborationRepository = collaborationRepository,
        aiAssistant = advice,
        favoriteDishesRepository = favoriteRepository,
        ghostPairingDismissStore = ghostPairingDismissStore,
        logger = AppLogger(NoOpCrashReporter(), DiagnosticsContext(sessionId = "test")),
        scope = scope,
        newItemId = newItemId,
        seasonalWeekSuggester = seasonalWeekSuggester,
    )

private class FakeNutritionAdviceService(
    private val answer: String = "Advice",
    private val groceryLabels: List<String> = listOf("Oats", "Bananas"),
    private val mealGroceryLabels: List<String> = listOf("Lemon", "Herbs"),
    private val shouldFail: Boolean = false,
    private val failureMessage: String = "error",
    /** When true, all methods return [AiKeyNotConfiguredException] (simulates unconfigured key). */
    private val keyMissing: Boolean = false,
    private val mealPlanFailure: Throwable? = null,
    /** Simulates a configured Gemini key (non-blank) so the init-block observer fires. */
    configuredKey: String = "",
) : NutritionAiAssistantService {
    private val _geminiApiKey = MutableStateFlow(configuredKey)
    override val geminiApiKey: StateFlow<String> = _geminiApiKey

    override suspend fun askAdvice(question: String): Result<String> {
        if (keyMissing) return Result.failure(AiKeyNotConfiguredException())
        return if (shouldFail) {
            Result.failure(IllegalArgumentException(failureMessage))
        } else {
            Result.success(answer)
        }
    }

    override suspend fun generateGroceryList(criteria: String): Result<List<String>> {
        if (keyMissing) return Result.failure(AiKeyNotConfiguredException())
        return if (criteria.isBlank()) {
            Result.failure(IllegalArgumentException("empty_criteria"))
        } else {
            Result.success(groceryLabels)
        }
    }

    override suspend fun generateGroceryForMeal(mealDescription: String): Result<List<String>> {
        if (keyMissing) return Result.failure(AiKeyNotConfiguredException())
        return if (mealDescription.isBlank()) {
            Result.failure(IllegalArgumentException("empty_meal"))
        } else {
            Result.success(mealGroceryLabels)
        }
    }

    override suspend fun generateMealPlan(
        criteria: String,
        scope: MealPlanGenerationScope,
        currentPlan: WeeklyMealPlan,
    ): Result<NutritionAiPlanner.MealPlanGeneration> {
        if (keyMissing) return Result.failure(AiKeyNotConfiguredException())
        mealPlanFailure?.let { return Result.failure(it) }
        return if (criteria.isBlank()) {
            Result.failure(IllegalArgumentException("empty_criteria"))
        } else {
            Result.success(
                NutritionAiPlanner.generateMealPlan(criteria, scope, currentPlan),
            )
        }
    }
}
