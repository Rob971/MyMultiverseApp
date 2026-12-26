package app.mymultiverse.ammo.presentation.screens.nutrition

import app.mymultiverse.ammo.data.nutrition.GroceryGhostPairingDismissStore
import app.mymultiverse.ammo.domain.model.nutrition.DayMeals
import app.mymultiverse.ammo.domain.model.nutrition.FavoriteDish
import app.mymultiverse.ammo.domain.model.nutrition.favoriteKeyFor
import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import app.mymultiverse.ammo.domain.model.nutrition.GroceryItem
import app.mymultiverse.ammo.domain.model.nutrition.WeeklyMealPlan
import app.mymultiverse.ammo.domain.nutrition.GroceryGhostPairing
import app.mymultiverse.ammo.domain.nutrition.GroceryListPresentation
import app.mymultiverse.ammo.domain.nutrition.GroceryPartnerNudge
import app.mymultiverse.ammo.domain.nutrition.MealGroceryReview
import app.mymultiverse.ammo.domain.nutrition.NutritionPartnerNudge
import app.mymultiverse.ammo.domain.nutrition.MealPlanGenerationScope
import app.mymultiverse.ammo.domain.nutrition.SeasonalWeekSuggester
import app.mymultiverse.ammo.domain.nutrition.MealPlanPresentation
import app.mymultiverse.ammo.domain.nutrition.MealSlot
import app.mymultiverse.ammo.domain.nutrition.NutritionAiMode
import app.mymultiverse.ammo.domain.model.sharing.HouseholdMember
import app.mymultiverse.ammo.domain.model.sharing.HouseholdMemberKind
import app.mymultiverse.ammo.domain.model.sharing.HouseholdMembershipStatus
import app.mymultiverse.ammo.domain.repository.HouseholdCollaborationRepository
import app.mymultiverse.ammo.domain.repository.HouseholdRepository
import app.mymultiverse.ammo.domain.repository.FavoriteDishesRepository
import app.mymultiverse.ammo.domain.repository.FavoriteMutationException
import app.mymultiverse.ammo.domain.repository.NutritionSessionCoordinator
import app.mymultiverse.ammo.domain.repository.NutritionRepository
import app.mymultiverse.ammo.domain.service.AiKeyNotConfiguredException
import app.mymultiverse.ammo.domain.service.GeminiApiException
import app.mymultiverse.ammo.domain.service.NutritionAiAssistantService
import app.mymultiverse.ammo.domain.sharing.CollaborationErrorCodes
import app.mymultiverse.ammo.domain.sharing.canWriteHouseholdData
import app.mymultiverse.ammo.domain.sync.NutritionSyncStatus
import app.mymultiverse.ammo.domain.nutrition.NutritionCollaborationActivityKind
import app.mymultiverse.ammo.domain.nutrition.WeekCalendar
import app.mymultiverse.ammo.presentation.navigation.HouseholdContext
import app.mymultiverse.ammo.presentation.navigation.toNavigationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

sealed class NutritionAiState {
    data object Idle : NutritionAiState()
    data object Loading : NutritionAiState()
    data class Advice(val text: String) : NutritionAiState()
    data class GroceryList(val itemCount: Int) : NutritionAiState()
    data class MealPlanPreview(
        val plan: WeeklyMealPlan,
        val summary: String,
        val scope: MealPlanGenerationScope,
    ) : NutritionAiState()
    data class Error(
        val message: String,
        val kind: AiErrorKind = AiErrorKind.Generic,
    ) : NutritionAiState()
}

/**
 * What the user can actually do about a failed AI request.
 *
 * The app holds no Gemini key — every request goes through the `ai-generate` Edge
 * Function — so a rejected request means the *session* is bad, the daily allowance is
 * spent, or the service is down. Each kind maps to one specific, actionable message.
 */
enum class AiErrorKind {
    /** The proxy rejected the session token (401/403). Signing in again fixes it. */
    SignInRequired,

    /** The daily AI allowance is spent. Retrying today will not help. */
    DailyLimitReached,

    /** The AI service is down or misconfigured server-side. Retrying shortly may help. */
    ServiceUnavailable,

    /** No connectivity, or the request timed out. */
    Network,

    /** The user submitted nothing to work with. */
    EmptyInput,

    Generic,
}

/** Captures the pre-accept value of one meal slot so an accept can be undone. */
data class MealPlanAcceptUndo(
    val dayIndex: Int,
    val slot: MealSlot,
    val previousLabel: String,
)

/** One-shot feedback surfaced to the meal-plan UI after a favorite mutation. */
sealed interface FavoriteFeedback {
    data class Saved(val label: String) : FavoriteFeedback
    data class Removed(val label: String) : FavoriteFeedback
    data class Replaced(val label: String) : FavoriteFeedback
    /** The add was rejected: 10 favorites already saved. [requestedLabel] to re-attempt. */
    data class CapReached(val requestedLabel: String) : FavoriteFeedback
    data object OfflineError : FavoriteFeedback
    data object Error : FavoriteFeedback
}

class NutritionScreenModel(
    private val session: NutritionSessionCoordinator,
    private val householdRepository: HouseholdRepository,
    private val collaborationRepository: HouseholdCollaborationRepository,
    private val aiAssistant: NutritionAiAssistantService,
    private val favoriteDishesRepository: FavoriteDishesRepository,
    private val ghostPairingDismissStore: GroceryGhostPairingDismissStore,
    private val logger: app.mymultiverse.ammo.data.observability.AppLogger,
    private val seasonalWeekSuggester: SeasonalWeekSuggester? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val newItemId: () -> String = { "${Random.nextLong()}_${Random.nextInt()}" },
) {
    companion object {
        const val MAX_WEEK_OFFSET = 1
        private const val SYNCED_PULSE_MS = 2_500L
        private const val COLLABORATION_DEBOUNCE_MS = 2_000L
        private const val MEAL_PLAN_SAVE_DEBOUNCE_MS = 300L

        /** `ai-generate` returns this once a daily user or global limit is spent. */
        private const val HTTP_TOO_MANY_REQUESTS = 429

        /** Missing server key (503), upstream failure (502) and upstream timeout (504). */
        private val UPSTREAM_UNAVAILABLE_STATUSES = setOf(502, 503, 504)

        private val EMPTY_INPUT_MESSAGES = setOf("empty_question", "empty_criteria")
    }

    // Serializes all grocery and meal-plan writes to prevent read-modify-write races
    // when multiple concurrent coroutines each read the current list then overwrite it.
    private val groceryMutex = Mutex()
    private val mealPlanMutex = Mutex()
    private var mealPlanSaveJob: Job? = null

    private val repository: NutritionRepository
        get() = session.nutrition.value

    val weekKey: String
        get() = repository.weekKey

    // Declared here (before the init block below) so that the coroutine launched in init
    // can safely reference _aiState.  With Dispatchers.Main.immediate the coroutine body
    // executes synchronously during construction; accessing a MutableStateFlow declared
    // after the init block would cause a NullPointerException.
    private val _aiState = MutableStateFlow<NutritionAiState>(NutritionAiState.Idle)
    val aiState: StateFlow<NutritionAiState> = _aiState.asStateFlow()

    init {
        seasonalWeekSuggester?.let { suggester -> scope.launch { suggester.prefetchCatalog() } }
    }

    private val _weekOffset = MutableStateFlow(0)
    val weekOffset: StateFlow<Int> = _weekOffset.asStateFlow()

    val canGoToPreviousWeek: Boolean
        get() = _weekOffset.value > 0

    val canGoToNextWeek: Boolean
        get() = _weekOffset.value < MAX_WEEK_OFFSET

    val groceryItems: StateFlow<List<GroceryItem>> = session.nutrition
        .flatMapLatest { it.observeGroceryItems() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val aiGroceryItems: StateFlow<List<GroceryItem>> = session.nutrition
        .flatMapLatest { it.observeAiGroceryItems() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val mealPlan: StateFlow<WeeklyMealPlan> = session.nutrition
        .flatMapLatest { it.observeMealPlan() }
        .stateIn(
            scope,
            SharingStarted.Eagerly,
            WeeklyMealPlan(weekKey = WeekCalendar.currentWeekKey()),
        )

    private val _displaySyncStatus = MutableStateFlow<NutritionSyncStatus>(NutritionSyncStatus.Idle)
    private var syncPulseJob: Job? = null
    private var cachedHouseholdMembers: List<HouseholdMember> = emptyList()
    private val _householdMembers = MutableStateFlow<List<HouseholdMember>>(emptyList())

    /**
     * One-shot confirmation that a generated plan was written, and whether anyone else
     * will see it. The AI sheet closes on apply, so the host screen shows this, not the
     * sheet. `true` means the household sees it too.
     */
    private val _mealPlanAppliedFeedback = MutableStateFlow<Boolean?>(null)
    val mealPlanAppliedFeedback: StateFlow<Boolean?> = _mealPlanAppliedFeedback.asStateFlow()

    fun consumeMealPlanAppliedFeedback() {
        _mealPlanAppliedFeedback.value = null
    }
    private val pendingCollaborationActivities = mutableListOf<app.mymultiverse.ammo.domain.nutrition.NutritionCollaborationActivity>()
    private var collaborationDebounceJob: Job? = null

    val syncStatus: StateFlow<NutritionSyncStatus> = _displaySyncStatus.asStateFlow()

    data class CollaborationSnackbarEvent(
        val actorName: String,
        val kind: NutritionCollaborationActivityKind,
        val itemLabel: String,
        val batchedCount: Int,
        /** Set for a single removal, so the host screen can offer Undo. Null otherwise. */
        val removedItem: GroceryItem? = null,
    )

    private val _collaborationSnackbar = MutableStateFlow<CollaborationSnackbarEvent?>(null)
    val collaborationSnackbar: StateFlow<CollaborationSnackbarEvent?> = _collaborationSnackbar.asStateFlow()

    sealed class GroceryPartnerNudgeResult {
        data object Success : GroceryPartnerNudgeResult()
        data object Cooldown : GroceryPartnerNudgeResult()
        data object Error : GroceryPartnerNudgeResult()
    }

    sealed class MealPlanPartnerNudgeResult {
        data object Success : MealPlanPartnerNudgeResult()
        data object Cooldown : MealPlanPartnerNudgeResult()
        data object Error : MealPlanPartnerNudgeResult()
    }

    private val _groceryPartnerNudgeResult = MutableStateFlow<GroceryPartnerNudgeResult?>(null)
    val groceryPartnerNudgeResult: StateFlow<GroceryPartnerNudgeResult?> =
        _groceryPartnerNudgeResult.asStateFlow()

    private val _mealPlanPartnerNudgeResult = MutableStateFlow<MealPlanPartnerNudgeResult?>(null)
    val mealPlanPartnerNudgeResult: StateFlow<MealPlanPartnerNudgeResult?> =
        _mealPlanPartnerNudgeResult.asStateFlow()

    private val _isNudgingGroceryPartners = MutableStateFlow(false)
    val isNudgingGroceryPartners: StateFlow<Boolean> = _isNudgingGroceryPartners.asStateFlow()

    private val _isNudgingMealPlanPartners = MutableStateFlow(false)
    val isNudgingMealPlanPartners: StateFlow<Boolean> = _isNudgingMealPlanPartners.asStateFlow()

    private val _ghostPairingOffer = MutableStateFlow<GroceryGhostPairing.Offer?>(null)
    val ghostPairingOffer: StateFlow<GroceryGhostPairing.Offer?> = _ghostPairingOffer.asStateFlow()

    init {
        scope.launch {
            session.nutrition
                .flatMapLatest { repository ->
                    val householdId = repository.householdId
                    if (householdId.isNullOrBlank()) {
                        emptyFlow()
                    } else {
                        collaborationRepository.observeMembers(householdId)
                    }
                }
                .collect { members ->
                    cachedHouseholdMembers = members
                    _householdMembers.value = members
                }
        }
        scope.launch {
            session.observeCollaborationActivity().collect(::onCollaborationActivity)
        }
        scope.launch {
            session.observeSyncStatus().collect { raw ->
                when {
                    raw == NutritionSyncStatus.Idle &&
                        (_displaySyncStatus.value == NutritionSyncStatus.Syncing ||
                            _displaySyncStatus.value is NutritionSyncStatus.PendingPush) -> {
                        _displaySyncStatus.value = NutritionSyncStatus.Synced
                        syncPulseJob?.cancel()
                        syncPulseJob = launch {
                            delay(SYNCED_PULSE_MS)
                            if (_displaySyncStatus.value == NutritionSyncStatus.Synced) {
                                _displaySyncStatus.value = NutritionSyncStatus.Idle
                            }
                        }
                    }
                    raw != NutritionSyncStatus.Idle -> {
                        syncPulseJob?.cancel()
                        _displaySyncStatus.value = raw
                    }
                    _displaySyncStatus.value != NutritionSyncStatus.Synced -> {
                        _displaySyncStatus.value = raw
                    }
                }
            }
        }
    }

    val canWriteHouseholdData: StateFlow<Boolean> = householdRepository
        .observeMembershipStatus()
        .map { status ->
            when (status) {
                is HouseholdMembershipStatus.Active -> status.role.canWriteHouseholdData()
                else -> true
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, true)

    val showGroceryPartnerNudge: StateFlow<Boolean> = combine(
        canWriteHouseholdData,
        _weekOffset,
        _householdMembers,
    ) { canWrite, weekOffset, members ->
        GroceryPartnerNudge.canShow(
            members = members,
            canWrite = canWrite,
            weekOffset = weekOffset,
        )
    }.stateIn(scope, SharingStarted.Eagerly, false)

    val showMealPlanPartnerNudge: StateFlow<Boolean> = combine(
        canWriteHouseholdData,
        _weekOffset,
        _householdMembers,
    ) { canWrite, weekOffset, members ->
        NutritionPartnerNudge.canShow(
            members = members,
            canWrite = canWrite,
            weekOffset = weekOffset,
        )
    }.stateIn(scope, SharingStarted.Eagerly, false)

    suspend fun activateHousehold(household: HouseholdContext) {
        _weekOffset.value = 0
        session.activateHousehold(household.id)
        refreshHouseholdMembers(household)
        refreshFavorites()
    }

    private suspend fun refreshHouseholdMembers(household: HouseholdContext) {
        runCatching {
            collaborationRepository.refreshMembers(
                householdId = household.id,
                ownerId = household.ownerId,
                ownerDisplayName = household.ownerDisplayName.orEmpty(),
            )
        }
    }

    fun selectWeekOffset(offset: Int) {
        if (offset !in 0..MAX_WEEK_OFFSET) return
        if (offset == _weekOffset.value) return
        scope.launch {
            _weekOffset.value = offset
            session.selectWeek(WeekCalendar.weekKeyForOffset(offset = offset))
        }
    }

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun refresh() {
        if (_isRefreshing.value) return
        scope.launch {
            _isRefreshing.value = true
            try {
                repository.refreshFromRemote()
                householdRepository.refreshMembership()
                    .getOrNull()
                    ?.let { status ->
                        if (status is HouseholdMembershipStatus.Active) {
                            refreshHouseholdMembers(status.household.toNavigationContext())
                        }
                    }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    data class MealGroceryRequest(val dayIndex: Int, val slot: MealSlot)

    data class MealGroceryResult(
        val itemCount: Int,
        val dayLabel: String,
        val slot: MealSlot,
        val isError: Boolean = false,
        /** Set when [isError]; tells the UI which message to show. */
        val errorKind: AiErrorKind? = null,
    )

    private val _mealGroceryLoading = MutableStateFlow<MealGroceryRequest?>(null)
    val mealGroceryLoading: StateFlow<MealGroceryRequest?> = _mealGroceryLoading.asStateFlow()

    private val _mealGroceryResult = MutableStateFlow<MealGroceryResult?>(null)
    val mealGroceryResult: StateFlow<MealGroceryResult?> = _mealGroceryResult.asStateFlow()

    private val _mealGroceryReview = MutableStateFlow<MealGroceryReview.Review?>(null)
    val mealGroceryReview: StateFlow<MealGroceryReview.Review?> = _mealGroceryReview.asStateFlow()

    private val _mealPlanAcceptUndo = MutableStateFlow<MealPlanAcceptUndo?>(null)
    val mealPlanAcceptUndo: StateFlow<MealPlanAcceptUndo?> = _mealPlanAcceptUndo.asStateFlow()

    // Favorites (F2) — personal dishes, read-only cache, server-authoritative.
    val favoriteDishes: StateFlow<List<FavoriteDish>> = favoriteDishesRepository.favorites
    val favoritesRemoteAvailable: StateFlow<Boolean> = favoriteDishesRepository.remoteAvailable

    private val _favoriteFeedback = MutableStateFlow<FavoriteFeedback?>(null)
    val favoriteFeedback: StateFlow<FavoriteFeedback?> = _favoriteFeedback.asStateFlow()

    fun consumeFavoriteFeedback() {
        _favoriteFeedback.value = null
    }

    data class BulkMealGroceryResult(
        val addedCount: Int,
        val mealsProcessed: Int,
        val isError: Boolean = false,
    )

    private val _bulkMealGroceryLoading = MutableStateFlow(false)
    val bulkMealGroceryLoading: StateFlow<Boolean> = _bulkMealGroceryLoading.asStateFlow()

    private val _bulkMealGroceryResult = MutableStateFlow<BulkMealGroceryResult?>(null)
    val bulkMealGroceryResult: StateFlow<BulkMealGroceryResult?> = _bulkMealGroceryResult.asStateFlow()

    private val _adoptAllGroceryResult = MutableStateFlow<Int?>(null)
    val adoptAllGroceryResult: StateFlow<Int?> = _adoptAllGroceryResult.asStateFlow()

    fun addGroceryItem(label: String, skipPairingPrompt: Boolean = false): Boolean {
        if (!canWriteHouseholdData.value) return false
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return false
        if (GroceryListPresentation.findItemByNormalizedLabel(groceryItems.value, trimmed) != null) {
            return true
        }
        scope.launch {
            groceryMutex.withLock {
                // Re-check for duplicate inside the lock (another launch may have added it).
                if (GroceryListPresentation.findItemByNormalizedLabel(groceryItems.value, trimmed) == null) {
                    val updated = listOf(GroceryItem(id = newId(), label = trimmed)) + groceryItems.value
                    repository.saveGroceryItems(updated)
                    logger.breadcrumb("grocery_add total=${updated.size}")
                    if (!skipPairingPrompt) maybeShowGhostPairing(trimmed, updated)
                }
            }
        }
        return true
    }

    fun dismissGhostPairing() {
        val offer = _ghostPairingOffer.value ?: return
        repository.householdId?.let { householdId ->
            ghostPairingDismissStore.dismiss(householdId, offer.id)
        }
        _ghostPairingOffer.value = null
    }

    fun acceptGhostPairing(localizedLabels: List<String>) {
        if (!canWriteHouseholdData.value) return
        if (_ghostPairingOffer.value == null) return
        _ghostPairingOffer.value = null
        scope.launch {
            groceryMutex.withLock {
                var current = groceryItems.value
                localizedLabels.forEach { label ->
                    val trimmed = label.trim()
                    if (trimmed.isEmpty()) return@forEach
                    if (GroceryListPresentation.findItemByNormalizedLabel(current, trimmed) == null) {
                        current = listOf(GroceryItem(id = newId(), label = trimmed)) + current
                    }
                }
                if (current != groceryItems.value) repository.saveGroceryItems(current)
            }
        }
    }

    private fun maybeShowGhostPairing(triggerLabel: String, itemsAfterAdd: List<GroceryItem>) {
        val householdId = repository.householdId ?: return
        val dismissed = ghostPairingDismissStore.dismissedIds(householdId)
        _ghostPairingOffer.value = GroceryGhostPairing.findOffer(
            triggerLabel = triggerLabel,
            existingItems = itemsAfterAdd,
            dismissedPairingIds = dismissed,
        )
    }

    fun updateGroceryItemLabel(id: String, label: String): Boolean {
        if (!canWriteHouseholdData.value) return false
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return false
        if (GroceryListPresentation.isDuplicateLabel(groceryItems.value, trimmed, excludingId = id)) {
            return false
        }
        scope.launch {
            groceryMutex.withLock {
                val updated = groceryItems.value.map { item ->
                    if (item.id == id) item.copy(label = trimmed) else item
                }
                repository.saveGroceryItems(updated)
            }
        }
        return true
    }

    fun restoreGroceryItem(item: GroceryItem, index: Int) {
        if (!canWriteHouseholdData.value) return
        scope.launch {
            groceryMutex.withLock {
                val current = groceryItems.value.toMutableList()
                val insertAt = index.coerceIn(0, current.size)
                if (current.none { it.id == item.id }) {
                    current.add(insertAt, item)
                    repository.saveGroceryItems(current)
                }
            }
        }
    }

    /**
     * Undoes a partner's removal: re-adds the item with its ORIGINAL id, label and
     * checked state through the normal save path, at the END of the list, and does
     * nothing if that id is already present (the S1 merge then treats the re-add as
     * a genuine add rather than resurrecting a deleted item).
     */
    fun restoreRemovedGroceryItem(item: GroceryItem) {
        if (!canWriteHouseholdData.value) return
        scope.launch {
            groceryMutex.withLock {
                val current = groceryItems.value
                if (current.none { it.id == item.id }) {
                    repository.saveGroceryItems(current + item)
                    logger.breadcrumb("grocery_restore_removed id=${item.id}")
                }
            }
        }
    }

    fun clearCheckedGroceryItems(): List<GroceryItem> {
        if (!canWriteHouseholdData.value) return emptyList()
        // Snapshot before launch for the undo payload; actual save is serialized inside the lock.
        val undoSnapshot = groceryItems.value
        scope.launch {
            groceryMutex.withLock {
                val current = groceryItems.value
                val updated = current.filterNot { it.isChecked }
                if (updated.size < current.size) repository.saveGroceryItems(updated)
            }
        }
        return undoSnapshot
    }

    fun restoreGroceryItemsSnapshot(items: List<GroceryItem>) {
        if (!canWriteHouseholdData.value || items.isEmpty()) return
        scope.launch {
            groceryMutex.withLock {
                val current = groceryItems.value
                val currentById = current.associateBy { it.id }
                val restoredIds = items.map { it.id }.toSet()
                val restored = items.map { item -> currentById[item.id] ?: item }
                val newItems = current.filterNot { it.id in restoredIds }
                repository.saveGroceryItems(restored + newItems)
            }
        }
    }

    fun toggleGroceryItem(id: String) {
        if (!canWriteHouseholdData.value) return
        scope.launch {
            groceryMutex.withLock {
                val updated = groceryItems.value.map { item ->
                    if (item.id == id) item.copy(isChecked = !item.isChecked) else item
                }
                val checked = updated.count { it.isChecked }
                logger.breadcrumb("grocery_toggle checked=$checked total=${updated.size}")
                repository.saveGroceryItems(updated)
            }
        }
    }

    fun removeGroceryItem(id: String) {
        if (!canWriteHouseholdData.value) return
        scope.launch {
            groceryMutex.withLock {
                val updated = groceryItems.value.filterNot { it.id == id }
                repository.saveGroceryItems(updated)
                logger.breadcrumb("grocery_remove total=${updated.size}")
            }
        }
    }

    fun moveActiveGroceryItem(itemId: String, direction: Int) {
        if (!canWriteHouseholdData.value || direction == 0) return
        scope.launch {
            groceryMutex.withLock {
                val current = groceryItems.value
                val updated = GroceryListPresentation.moveActiveItem(current, itemId, direction)
                if (updated != current) repository.saveGroceryItems(updated)
            }
        }
    }

    /**
     * Moves an item within its current category group only.
     * Used when a category filter is active to prevent moving items across categories.
     */
    fun moveActiveGroceryItemWithinCategory(itemId: String, direction: Int) {
        if (!canWriteHouseholdData.value || direction == 0) return
        scope.launch {
            groceryMutex.withLock {
                val current = groceryItems.value
                val updated = GroceryListPresentation.moveActiveItemWithinCategory(current, itemId, direction)
                if (updated != current) repository.saveGroceryItems(updated)
            }
        }
    }

    fun setGroceryItemCategoryOverride(itemId: String, category: GroceryCategory?) {
        if (!canWriteHouseholdData.value) return
        scope.launch {
            groceryMutex.withLock {
                val updated = groceryItems.value.map { item ->
                    if (item.id == itemId) item.copy(categoryOverride = category) else item
                }
                repository.saveGroceryItems(updated)
            }
        }
    }

    fun updateMeal(dayIndex: Int, lunch: String? = null, dinner: String? = null) {
        if (!canWriteHouseholdData.value) return
        if (dayIndex !in 0 until WeeklyMealPlan.DAYS_IN_WEEK) return
        mealPlanSaveJob?.cancel()
        mealPlanSaveJob = scope.launch {
            delay(MEAL_PLAN_SAVE_DEBOUNCE_MS)
            mealPlanMutex.withLock {
                val current = repository.observeMealPlan().first()
                val days = current.days.toMutableList()
                val existing = days[dayIndex]
                days[dayIndex] = existing.copy(
                    lunch = lunch ?: existing.lunch,
                    dinner = dinner ?: existing.dinner,
                )
                val slot = when {
                    lunch != null && dinner != null -> "both"
                    lunch != null -> "lunch"
                    else -> "dinner"
                }
                logger.breadcrumb("meal_update day=$dayIndex slot=$slot")
                repository.saveMealPlan(current.copy(days = days))
            }
        }
    }

    fun clearMealSlot(dayIndex: Int, slot: MealSlot) {
        when (slot) {
            MealSlot.Lunch -> updateMeal(dayIndex, lunch = "")
            MealSlot.Dinner -> updateMeal(dayIndex, dinner = "")
        }
    }

    fun clearMealsForDay(dayIndex: Int) {
        updateMeal(dayIndex, lunch = "", dinner = "")
    }

    fun clearMealPlanWeek() {
        if (!canWriteHouseholdData.value) return
        scope.launch {
            mealPlanMutex.withLock {
                repository.saveMealPlan(
                    repository.observeMealPlan().first().copy(days = List(WeeklyMealPlan.DAYS_IN_WEEK) { DayMeals() }),
                )
            }
        }
    }

    fun copyDinnerToTomorrowLunch(dayIndex: Int) {
        if (!canWriteHouseholdData.value) return
        val tomorrowIndex = MealPlanPresentation.tomorrowIndex(dayIndex) ?: return
        val dinner = mealPlan.value.days[dayIndex].dinner.trim()
        if (dinner.isEmpty()) return
        updateMeal(tomorrowIndex, lunch = dinner)
    }

    // Tracked so a new runAiAssistant call can cancel an in-flight request.
    private var aiAssistantJob: Job? = null
    private var aiAssistantJobGeneration = 0

    fun runAiAssistant(
        mode: NutritionAiMode,
        criteria: String,
        mealPlanScope: MealPlanGenerationScope = MealPlanGenerationScope.FullWeek,
    ) {
        if (!canWriteHouseholdData.value) return
        launchAiRequest {
            when (mode) {
                NutritionAiMode.Advice -> {
                    aiAssistant.askAdvice(criteria)
                        .onSuccess { answer -> _aiState.value = NutritionAiState.Advice(answer) }
                        .onFailure { error -> _aiState.value = error.toAiErrorState() }
                }

                NutritionAiMode.GroceryList -> {
                    aiAssistant.generateGroceryList(criteria)
                        .onSuccess { labels ->
                            val addedCount = appendAiGrocery(labels)
                            _aiState.value = NutritionAiState.GroceryList(itemCount = addedCount)
                        }
                        .onFailure { error -> _aiState.value = error.toAiErrorState() }
                }

                NutritionAiMode.MealPlan -> {
                    aiAssistant.generateMealPlan(criteria, mealPlanScope, mealPlan.value)
                        .onSuccess { generation ->
                            _aiState.value = NutritionAiState.MealPlanPreview(
                                plan = mealPlan.value.copy(days = generation.days),
                                summary = generation.summary,
                                scope = mealPlanScope,
                            )
                        }
                        .onFailure { error -> _aiState.value = error.toAiErrorState() }
                }
            }
        }
    }

    /** Suggests a week of in-season lunches and dinners, shown in the same preview as a generated plan. */
    fun suggestSeasonalWeek() {
        val suggester = seasonalWeekSuggester ?: return
        if (!canWriteHouseholdData.value) return
        launchAiRequest {
            suggester.suggestWeek(mealPlan.value)
                .onSuccess { generation ->
                    _aiState.value = NutritionAiState.MealPlanPreview(
                        plan = mealPlan.value.copy(days = generation.days),
                        summary = generation.summary,
                        scope = MealPlanGenerationScope.FullWeek,
                    )
                }
                .onFailure { error -> _aiState.value = error.toAiErrorState() }
        }
    }

    /** Runs one AI request: a new request cancels the previous one, and Loading is never left stuck. */
    private fun launchAiRequest(request: suspend () -> Unit) {
        aiAssistantJob?.cancel()
        val generation = ++aiAssistantJobGeneration
        aiAssistantJob = scope.launch {
            _aiState.value = NutritionAiState.Loading
            try {
                request()
            } catch (e: CancellationException) {
                // Intentional cancel (new request superseded this one) — reset only if still current.
                if (generation == aiAssistantJobGeneration) {
                    _aiState.value = NutritionAiState.Idle
                }
                throw e
            } finally {
                // Ensure Loading is never left stuck even on unexpected exit.
                if (generation == aiAssistantJobGeneration && _aiState.value is NutritionAiState.Loading) {
                    _aiState.value = NutritionAiState.Idle
                }
            }
        }
    }

    fun applyPreviewedMealPlan() {
        scope.launch { applyPreviewedMealPlanAndAwait() }
    }

    suspend fun applyPreviewedMealPlanAndAwait() {
        if (!canWriteHouseholdData.value) return
        val preview = _aiState.value as? NutritionAiState.MealPlanPreview ?: return
        repository.saveMealPlan(preview.plan)
        _mealPlanAppliedFeedback.value = _householdMembers.value.size > 1
        _aiState.value = NutritionAiState.Idle
    }

    /**
     * Accepts one meal-slot suggestion from the current preview into the live plan,
     * capturing the prior value so [undoMealPlanAccept] can restore it.
     * Returns false when there is no preview, the slot is empty, or writes are blocked.
     */
    fun acceptPreviewedMeal(dayIndex: Int, slot: MealSlot): Boolean {
        if (!canWriteHouseholdData.value) return false
        val preview = _aiState.value as? NutritionAiState.MealPlanPreview ?: return false
        val previewDay = preview.plan.days.getOrNull(dayIndex) ?: return false
        val suggested = when (slot) {
            MealSlot.Lunch -> previewDay.lunch
            MealSlot.Dinner -> previewDay.dinner
        }.trim()
        if (suggested.isEmpty()) return false

        scope.launch {
            mealPlanMutex.withLock {
                val current = repository.observeMealPlan().first()
                val existing = current.days.getOrNull(dayIndex) ?: return@withLock
                val previous = when (slot) {
                    MealSlot.Lunch -> existing.lunch
                    MealSlot.Dinner -> existing.dinner
                }
                val days = current.days.toMutableList()
                days[dayIndex] = existing.copy(
                    lunch = if (slot == MealSlot.Lunch) suggested else existing.lunch,
                    dinner = if (slot == MealSlot.Dinner) suggested else existing.dinner,
                )
                logger.breadcrumb("meal_accept day=$dayIndex slot=${slot.name.lowercase()}")
                repository.saveMealPlan(current.copy(days = days))
                _mealPlanAcceptUndo.value = MealPlanAcceptUndo(dayIndex, slot, previous)
            }
        }
        return true
    }

    /** Restores the value that was in place before the most recent accepted suggestion. */
    fun undoMealPlanAccept() {
        val undo = _mealPlanAcceptUndo.value ?: return
        _mealPlanAcceptUndo.value = null
        scope.launch {
            mealPlanMutex.withLock {
                val current = repository.observeMealPlan().first()
                val existing = current.days.getOrNull(undo.dayIndex) ?: return@withLock
                val days = current.days.toMutableList()
                days[undo.dayIndex] = existing.copy(
                    lunch = if (undo.slot == MealSlot.Lunch) undo.previousLabel else existing.lunch,
                    dinner = if (undo.slot == MealSlot.Dinner) undo.previousLabel else existing.dinner,
                )
                repository.saveMealPlan(current.copy(days = days))
            }
        }
    }

    /** Drops the pending accept-undo without restoring anything. */
    fun clearMealPlanAcceptUndo() {
        _mealPlanAcceptUndo.value = null
    }

    /**
     * Toggles a meal label in/out of the user's personal favorites. The favorite
     * state only advances after the remote mutation is confirmed; a failed write
     * surfaces [FavoriteFeedback] and never pretends to succeed.
     */
    fun toggleFavorite(label: String) {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return
        val key = favoriteKeyFor(trimmed)
        val alreadyFavorite = favoriteDishes.value.any { it.normalisedLabel == key }
        scope.launch {
            if (alreadyFavorite) {
                favoriteDishesRepository.removeFavorite(key)
                    .onSuccess { _favoriteFeedback.value = FavoriteFeedback.Removed(trimmed) }
                    .onFailure { emitFavoriteError(it, trimmed) }
            } else {
                favoriteDishesRepository.addFavorite(trimmed)
                    .onSuccess { _favoriteFeedback.value = FavoriteFeedback.Saved(trimmed) }
                    .onFailure { emitFavoriteError(it, trimmed) }
            }
        }
    }

    /** Replaces one saved favorite with a new label (used by the cap dialog). */
    fun replaceFavorite(removeNormalisedLabel: String, newLabel: String) {
        val trimmed = newLabel.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            favoriteDishesRepository.replaceFavorite(removeNormalisedLabel, trimmed)
                .onSuccess { _favoriteFeedback.value = FavoriteFeedback.Replaced(trimmed) }
                .onFailure { emitFavoriteError(it, trimmed) }
        }
    }

    private fun emitFavoriteError(error: Throwable, requestedLabel: String) {
        val kind = (error as? FavoriteMutationException)?.kind
        _favoriteFeedback.value = when (kind) {
            FavoriteMutationException.Kind.CAP_EXCEEDED -> FavoriteFeedback.CapReached(requestedLabel)
            FavoriteMutationException.Kind.OFFLINE -> FavoriteFeedback.OfflineError
            else -> FavoriteFeedback.Error
        }
    }

    private suspend fun refreshFavorites() {
        favoriteDishesRepository.refresh()
    }

    /**
     * Moves one AI suggestion into the editable grocery list and removes it from AI suggestions.
     * If the label is already on the list, only removes the AI chip (no snackbar).
     */
    fun adoptAiGrocerySuggestion(itemId: String): Boolean {
        if (!canWriteHouseholdData.value) return false
        val suggestion = aiGroceryItems.value.firstOrNull { it.id == itemId } ?: return false
        val trimmed = suggestion.label.trim()
        if (trimmed.isEmpty()) return false
        scope.launch {
            groceryMutex.withLock {
                val remainingAi = aiGroceryItems.value.filterNot { it.id == itemId }
                if (!GroceryListPresentation.isDuplicateLabel(groceryItems.value, trimmed)) {
                    val updated = listOf(GroceryItem(id = newId(), label = trimmed)) + groceryItems.value
                    repository.saveGroceryItems(updated)
                }
                repository.saveAiGroceryItems(remainingAi)
            }
        }
        return true
    }

    fun adoptAllAiGrocerySuggestions() {
        if (!canWriteHouseholdData.value) return
        val suggestions = aiGroceryItems.value.filterNot { it.isPantryCheck }
        if (suggestions.isEmpty()) return
        scope.launch {
            groceryMutex.withLock {
                var adoptedCount = 0
                var grocery = groceryItems.value
                suggestions.forEach { suggestion ->
                    val trimmed = suggestion.label.trim()
                    if (trimmed.isEmpty()) return@forEach
                    if (!GroceryListPresentation.isDuplicateLabel(grocery, trimmed)) {
                        grocery = listOf(GroceryItem(id = newId(), label = trimmed)) + grocery
                        adoptedCount++
                    }
                }
                repository.saveGroceryItems(grocery)
                val remainingPantry = aiGroceryItems.value.filter { it.isPantryCheck }
                repository.saveAiGroceryItems(remainingPantry)
                _adoptAllGroceryResult.value = adoptedCount
            }
        }
    }

    fun dismissPantryCheckItem(itemId: String) {
        if (!canWriteHouseholdData.value) return
        scope.launch {
            groceryMutex.withLock {
                repository.saveAiGroceryItems(aiGroceryItems.value.filterNot { it.id == itemId })
            }
        }
    }

    fun adoptRemainingPantryItems() {
        if (!canWriteHouseholdData.value) return
        val pantry = aiGroceryItems.value.filter { it.isPantryCheck }
        if (pantry.isEmpty()) return
        scope.launch {
            groceryMutex.withLock {
            var grocery = groceryItems.value
            pantry.forEach { item ->
                val trimmed = item.label.trim()
                if (trimmed.isNotEmpty() && !GroceryListPresentation.isDuplicateLabel(grocery, trimmed)) {
                    grocery = listOf(GroceryItem(id = newId(), label = trimmed)) + grocery
                }
            }
            repository.saveGroceryItems(grocery)
            repository.saveAiGroceryItems(aiGroceryItems.value.filterNot { it.isPantryCheck })
            }
        }
    }

    fun consumeAdoptAllGroceryResult() {
        _adoptAllGroceryResult.value = null
    }

    fun clearAiGrocery(): List<GroceryItem> {
        if (!canWriteHouseholdData.value) return emptyList()
        val snapshot = aiGroceryItems.value
        if (snapshot.isEmpty()) return emptyList()
        scope.launch {
            repository.saveAiGroceryItems(emptyList())
        }
        return snapshot
    }

    fun restoreAiGroceryItems(items: List<GroceryItem>) {
        if (!canWriteHouseholdData.value || items.isEmpty()) return
        scope.launch {
            val restoredIds = items.map { it.id }.toSet()
            repository.saveAiGroceryItems(items + aiGroceryItems.value.filterNot { it.id in restoredIds })
        }
    }

    suspend fun generateGroceryForMealSilent(dayIndex: Int, slot: MealSlot): Int {
        if (!canWriteHouseholdData.value) return 0
        if (dayIndex !in 0 until WeeklyMealPlan.DAYS_IN_WEEK) return 0
        val day = mealPlan.value.days[dayIndex]
        val mealText = when (slot) {
            MealSlot.Lunch -> day.lunch
            MealSlot.Dinner -> day.dinner
        }
        if (mealText.isBlank()) return 0

        _mealGroceryLoading.value = MealGroceryRequest(dayIndex, slot)
        return try {
            aiAssistant.generateGroceryForMeal(mealText)
                .onFailure { error -> _aiState.value = error.toAiErrorState() }
                .getOrElse { return 0 }
                .let { labels -> appendMealGroceryLabels(labels) }
        } finally {
            _mealGroceryLoading.value = null
        }
    }

    fun generateGroceryForMeal(dayIndex: Int, slot: MealSlot, dayLabel: String) {
        if (!canWriteHouseholdData.value) return
        if (dayIndex !in 0 until WeeklyMealPlan.DAYS_IN_WEEK) return
        val day = mealPlan.value.days[dayIndex]
        val mealText = when (slot) {
            MealSlot.Lunch -> day.lunch
            MealSlot.Dinner -> day.dinner
        }
        if (mealText.isBlank()) return
        // One request or review at a time: a second response must not replace a review the
        // user is reading. Set synchronously so two quick taps cannot both pass this guard.
        if (_mealGroceryLoading.value != null || _mealGroceryReview.value != null) return
        _mealGroceryLoading.value = MealGroceryRequest(dayIndex, slot)

        scope.launch {
            try {
                aiAssistant.generateGroceryForMeal(mealText)
                    .onSuccess { labels ->
                        if (labels.isEmpty()) {
                            _mealGroceryResult.value = MealGroceryResult(
                                itemCount = 0,
                                dayLabel = dayLabel,
                                slot = slot,
                            )
                        } else {
                            _mealGroceryReview.value = MealGroceryReview.build(
                                dayLabel = dayLabel,
                                slot = slot,
                                dishText = mealText,
                                labels = labels,
                                grocery = groceryItems.value,
                            )
                        }
                    }
                    .onFailure { error ->
                        _mealGroceryResult.value = MealGroceryResult(
                            itemCount = 0,
                            dayLabel = dayLabel,
                            slot = slot,
                            isError = true,
                            errorKind = error.toAiErrorKind(),
                        )
                    }
            } finally {
                _mealGroceryLoading.value = null  // Always clear — even on cancellation
            }
        }
    }

    fun toggleMealGroceryReviewLine(label: String) {
        if (!canWriteHouseholdData.value) return
        val review = _mealGroceryReview.value ?: return
        val line = review.lines.firstOrNull { it.label == label } ?: return
        if (line.kind == MealGroceryReview.Kind.ALREADY_ON_LIST) return
        val updated = review.selected.toMutableSet()
        if (label in updated) updated.remove(label) else updated.add(label)
        _mealGroceryReview.value = review.copy(selected = updated)
    }

    fun setAllMealGroceryReviewSelected(selected: Boolean) {
        if (!canWriteHouseholdData.value) return
        val review = _mealGroceryReview.value ?: return
        val updated = if (selected) {
            review.lines
                .filter { it.kind != MealGroceryReview.Kind.ALREADY_ON_LIST }
                .map { it.label }
                .toSet()
        } else {
            emptySet()
        }
        _mealGroceryReview.value = review.copy(selected = updated)
    }

    fun confirmMealGroceryReview() {
        if (!canWriteHouseholdData.value) return
        val review = _mealGroceryReview.value ?: return
        val selectedLabels = review.lines
            .filter { it.label in review.selected }
            .map { it.label }
        if (selectedLabels.isEmpty()) {
            dismissMealGroceryReview()
            _mealGroceryResult.value = MealGroceryResult(
                itemCount = 0,
                dayLabel = review.dayLabel,
                slot = review.slot,
            )
            return
        }
        _mealGroceryReview.value = null
        scope.launch {
            val addedCount = appendMealGroceryLabels(selectedLabels)
            _mealGroceryResult.value = MealGroceryResult(
                itemCount = addedCount,
                dayLabel = review.dayLabel,
                slot = review.slot,
            )
        }
    }

    fun dismissMealGroceryReview() {
        _mealGroceryReview.value = null
    }

    fun generateGroceryForAllPlannedMeals() {
        if (!canWriteHouseholdData.value) return
        val plannedMeals = MealPlanPresentation.plannedMeals(mealPlan.value.days)
        if (plannedMeals.isEmpty()) return

        scope.launch {
            _bulkMealGroceryLoading.value = true
            var totalAdded = 0
            var hadError = false
            try {
                plannedMeals.forEach { plannedMeal ->
                    _mealGroceryLoading.value = MealGroceryRequest(plannedMeal.dayIndex, plannedMeal.slot)
                    aiAssistant.generateGroceryForMeal(plannedMeal.text)
                        .onSuccess { labels -> totalAdded += appendMealGroceryLabels(labels) }
                        .onFailure { hadError = true }
                }
                _bulkMealGroceryResult.value = BulkMealGroceryResult(
                    addedCount = totalAdded,
                    mealsProcessed = plannedMeals.size,
                    isError = hadError,
                )
            } finally {
                _mealGroceryLoading.value = null
                _bulkMealGroceryLoading.value = false
            }
        }
    }

    fun consumeBulkMealGroceryResult() {
        _bulkMealGroceryResult.value = null
    }

    fun consumeMealGroceryResult() {
        _mealGroceryResult.value = null
    }

    fun resetAiState() {
        _aiState.value = NutritionAiState.Idle
        _mealPlanAcceptUndo.value = null
    }

    /** @deprecated Use [runAiAssistant] with [NutritionAiMode.Advice]. */
    fun askNutritionAdvice(question: String) {
        runAiAssistant(NutritionAiMode.Advice, question)
    }

    private suspend fun appendAiGrocery(labels: List<String>): Int {
        if (!canWriteHouseholdData.value) return 0
        return appendAiGroceryItems(labels, isPantryCheck = false)
    }

    /**
     * Meal-plan "Add to grocery list" writes directly to the editable list (all labels,
     * including pantry staples). AI adviser grocery mode still uses [appendLabeledAiGroceryItems].
     */
    private suspend fun appendMealGroceryLabels(labels: List<String>): Int {
        if (!canWriteHouseholdData.value) return 0
        return groceryMutex.withLock {
            var grocery = groceryItems.value
            val seenInBatch = mutableSetOf<String>()
            val newItems = buildList {
                labels.forEach { raw ->
                    val label = raw.trim()
                    val key = label.lowercase()
                    if (label.isEmpty() || key in seenInBatch) return@forEach
                    if (GroceryListPresentation.isDuplicateLabel(grocery, label)) return@forEach
                    seenInBatch += key
                    val item = GroceryItem(id = newId(), label = label)
                    add(item)
                    grocery = listOf(item) + grocery
                }
            }
            if (newItems.isEmpty()) return@withLock 0
            repository.saveGroceryItems(grocery)
            newItems.size
        }
    }

    private suspend fun appendAiGroceryItems(labels: List<String>, isPantryCheck: Boolean): Int {
        return appendLabeledAiGroceryItems(labels.map { it to isPantryCheck })
    }

    private suspend fun appendLabeledAiGroceryItems(labels: List<Pair<String, Boolean>>): Int {
        if (!canWriteHouseholdData.value) return 0
        return groceryMutex.withLock {
            val seen = aiGroceryItems.value
                .map { it.label.trim().lowercase() }
                .toMutableSet()
            val newItems = buildList {
                labels.forEach { (raw, isPantryCheck) ->
                    val label = raw.trim()
                    val key = label.lowercase()
                    if (label.isNotEmpty() && key !in seen) {
                        seen += key
                        add(GroceryItem(id = newId(), label = label, isPantryCheck = isPantryCheck))
                    }
                }
            }
            if (newItems.isEmpty()) return@withLock 0
            repository.saveAiGroceryItems(aiGroceryItems.value + newItems)
            newItems.size
        }
    }

    fun consumeCollaborationSnackbar() {
        _collaborationSnackbar.value = null
    }

    fun consumeGroceryPartnerNudgeResult() {
        _groceryPartnerNudgeResult.value = null
    }

    fun consumeMealPlanPartnerNudgeResult() {
        _mealPlanPartnerNudgeResult.value = null
    }

    fun nudgePartnersToUpdateGroceryList() {
        if (_isNudgingGroceryPartners.value) return
        val householdId = repository.householdId?.trim().orEmpty()
        if (householdId.isEmpty()) {
            _groceryPartnerNudgeResult.value = GroceryPartnerNudgeResult.Error
            return
        }
        scope.launch {
            _isNudgingGroceryPartners.value = true
            try {
                val result = collaborationRepository.nudgePartnersToUpdateGroceryList(
                    householdId = householdId,
                    weekKey = weekKey,
                )
                _groceryPartnerNudgeResult.value = result.fold(
                    onSuccess = { GroceryPartnerNudgeResult.Success },
                    onFailure = { error ->
                        when {
                            CollaborationErrorCodes.messageContains(
                                CollaborationErrorCodes.GROCERY_NUDGE_COOLDOWN,
                                error.message,
                            ) -> GroceryPartnerNudgeResult.Cooldown

                            else -> GroceryPartnerNudgeResult.Error
                        }
                    },
                )
            } finally {
                _isNudgingGroceryPartners.value = false
            }
        }
    }

    fun nudgePartnersToUpdateMealPlan() {
        if (_isNudgingMealPlanPartners.value) return
        val householdId = repository.householdId?.trim().orEmpty()
        if (householdId.isEmpty()) {
            _mealPlanPartnerNudgeResult.value = MealPlanPartnerNudgeResult.Error
            return
        }
        scope.launch {
            _isNudgingMealPlanPartners.value = true
            try {
                val result = collaborationRepository.nudgePartnersToUpdateMealPlan(
                    householdId = householdId,
                    weekKey = weekKey,
                )
                _mealPlanPartnerNudgeResult.value = result.fold(
                    onSuccess = { MealPlanPartnerNudgeResult.Success },
                    onFailure = { error ->
                        when {
                            CollaborationErrorCodes.messageContains(
                                CollaborationErrorCodes.MEAL_PLAN_NUDGE_COOLDOWN,
                                error.message,
                            ) -> MealPlanPartnerNudgeResult.Cooldown

                            else -> MealPlanPartnerNudgeResult.Error
                        }
                    },
                )
            } finally {
                _isNudgingMealPlanPartners.value = false
            }
        }
    }

    private fun onCollaborationActivity(
        activity: app.mymultiverse.ammo.domain.nutrition.NutritionCollaborationActivity,
    ) {
        pendingCollaborationActivities += activity
        collaborationDebounceJob?.cancel()
        collaborationDebounceJob = scope.launch {
            delay(COLLABORATION_DEBOUNCE_MS)
            val batch = pendingCollaborationActivities.toList()
            pendingCollaborationActivities.clear()
            emitCollaborationSnackbar(batch)
        }
    }

    private fun emitCollaborationSnackbar(
        batch: List<app.mymultiverse.ammo.domain.nutrition.NutritionCollaborationActivity>,
    ) {
        if (batch.isEmpty()) return
        val latest = batch.last()
        _collaborationSnackbar.value = CollaborationSnackbarEvent(
            actorName = resolveActorName(latest.actorUserId),
            kind = latest.kind,
            itemLabel = latest.itemLabel,
            batchedCount = batch.size,
            // Undo is offered only for a single removal, never for a batch.
            removedItem = if (batch.size == 1) latest.removedItem else null,
        )
    }

    private fun resolveActorName(userId: String?): String {
        if (userId.isNullOrBlank()) return ""
        return cachedHouseholdMembers
            .asSequence()
            .filter { it.kind == HouseholdMemberKind.Person }
            .firstOrNull { it.referenceId == userId }
            ?.displayName
            .orEmpty()
    }

    private fun Throwable.toAiMessage(): String = message ?: "unknown_error"

    private fun Throwable.toAiErrorState(): NutritionAiState.Error =
        NutritionAiState.Error(message = toAiMessage(), kind = toAiErrorKind())

    /**
     * Classifies a failure by the one thing the user can do about it. An auth failure is
     * NOT a missing key: since the key moved server-side, 401/403 means the session token
     * was rejected, and the fix is signing in again.
     */
    private fun Throwable.toAiErrorKind(): AiErrorKind = when {
        this is GeminiApiException -> when {
            isAuthError -> AiErrorKind.SignInRequired
            httpStatus == HTTP_TOO_MANY_REQUESTS -> AiErrorKind.DailyLimitReached
            httpStatus in UPSTREAM_UNAVAILABLE_STATUSES -> AiErrorKind.ServiceUnavailable
            reason == GeminiApiException.Reason.NETWORK -> AiErrorKind.Network
            else -> AiErrorKind.Generic
        }
        // Nothing throws this in production any more; treat it as a server-side outage.
        this is AiKeyNotConfiguredException -> AiErrorKind.ServiceUnavailable
        toAiMessage() in EMPTY_INPUT_MESSAGES -> AiErrorKind.EmptyInput
        else -> AiErrorKind.Generic
    }

    private fun newId(): String = newItemId()
}
