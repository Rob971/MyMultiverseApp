package app.mymultiverse.ammo.presentation.screens.nutrition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import app.mymultiverse.ammo.presentation.components.JourneyIcon
import app.mymultiverse.ammo.presentation.components.JourneyIconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.key
import app.mymultiverse.ammo.domain.manager.LanguageManager
import app.mymultiverse.ammo.domain.nutrition.MealPlanDayEntry
import app.mymultiverse.ammo.domain.nutrition.MealPlanDayOrdering
import app.mymultiverse.ammo.domain.nutrition.MealPlanGenerationScope
import app.mymultiverse.ammo.domain.nutrition.MealPlanPresentation
import app.mymultiverse.ammo.domain.nutrition.MealSlot
import app.mymultiverse.ammo.domain.nutrition.NutritionAiMode
import app.mymultiverse.ammo.domain.nutrition.NutritionHubSummary
import app.mymultiverse.ammo.domain.nutrition.WeekCalendar
import app.mymultiverse.ammo.presentation.components.FamilyLogisticsSectionHeader
import app.mymultiverse.ammo.presentation.components.HouseholdViewerReadOnlyNotice
import app.mymultiverse.ammo.presentation.components.JourneyEmptyState
import app.mymultiverse.ammo.presentation.components.NutritionFeatureKind
import app.mymultiverse.ammo.presentation.components.JourneySnackbarHost
import app.mymultiverse.ammo.presentation.components.MealPlanDayCard
import app.mymultiverse.ammo.presentation.components.MealPlanEmptyStateTestTags
import app.mymultiverse.ammo.presentation.components.MealPlanPartnerNudgeTestTags
import app.mymultiverse.ammo.presentation.components.PartnerNudgeCard
import app.mymultiverse.ammo.presentation.components.NutritionProgressChip
import app.mymultiverse.ammo.presentation.components.NutritionScaffold
import app.mymultiverse.ammo.presentation.components.NutritionSyncStatusBanner
import app.mymultiverse.ammo.domain.sync.NutritionSyncStatus
import app.mymultiverse.ammo.presentation.components.ScreenLayout
import app.mymultiverse.ammo.presentation.components.WeekSelectorBanner
import app.mymultiverse.ammo.presentation.components.nutritionDayLabel
import app.mymultiverse.ammo.presentation.components.screenContentAreaScrollable
import app.mymultiverse.ammo.presentation.components.screenListPadding
import app.mymultiverse.ammo.presentation.navigation.NutritionSection
import app.mymultiverse.ammo.presentation.theme.AppIconRole
import app.mymultiverse.ammo.presentation.theme.AppIcons
import app.mymultiverse.ammo.presentation.components.MealPlanTestTags
import app.mymultiverse.ammo.presentation.theme.JourneySemanticColors
import app.mymultiverse.ammo.presentation.theme.SharedJourneyColors
import ammo.composeapp.generated.resources.Res
import ammo.composeapp.generated.resources.nutrition_ai_error_daily_limit
import ammo.composeapp.generated.resources.nutrition_ai_error_network
import ammo.composeapp.generated.resources.nutrition_ai_error_sign_in
import ammo.composeapp.generated.resources.nutrition_ai_error_unavailable
import ammo.composeapp.generated.resources.nutrition_ai_saved_household
import ammo.composeapp.generated.resources.nutrition_ai_saved_personal
import ammo.composeapp.generated.resources.nutrition_grocery_cancel_edit
import ammo.composeapp.generated.resources.nutrition_meal_clear_field
import ammo.composeapp.generated.resources.nutrition_meal_clear_week
import ammo.composeapp.generated.resources.nutrition_meal_clear_week_confirm_body
import ammo.composeapp.generated.resources.nutrition_meal_clear_week_confirm_title
import ammo.composeapp.generated.resources.nutrition_meal_copy_to_lunch
import ammo.composeapp.generated.resources.nutrition_meal_dinner
import ammo.composeapp.generated.resources.nutrition_meal_generate_grocery
import ammo.composeapp.generated.resources.nutrition_meal_grocery_added
import ammo.composeapp.generated.resources.nutrition_meal_grocery_error
import ammo.composeapp.generated.resources.nutrition_meal_grocery_none_new
import ammo.composeapp.generated.resources.nutrition_meal_lunch
import ammo.composeapp.generated.resources.nutrition_meal_plan_collapse_day
import ammo.composeapp.generated.resources.nutrition_meal_plan_daily_hint
import ammo.composeapp.generated.resources.nutrition_meal_plan_empty_body
import ammo.composeapp.generated.resources.nutrition_meal_plan_empty_cta_manual
import ammo.composeapp.generated.resources.nutrition_meal_plan_empty_title
import ammo.composeapp.generated.resources.nutrition_meal_plan_expand_day
import ammo.composeapp.generated.resources.nutrition_meal_plan_not_planned
import ammo.composeapp.generated.resources.nutrition_meal_plan_partner_nudge_action
import ammo.composeapp.generated.resources.nutrition_meal_plan_partner_nudge_body
import ammo.composeapp.generated.resources.nutrition_meal_plan_partner_nudge_cooldown
import ammo.composeapp.generated.resources.nutrition_meal_plan_partner_nudge_error
import ammo.composeapp.generated.resources.nutrition_meal_plan_partner_nudge_success
import ammo.composeapp.generated.resources.nutrition_meal_plan_partner_nudge_title
import ammo.composeapp.generated.resources.nutrition_meal_plan_partner_nudge_toolbar
import ammo.composeapp.generated.resources.nutrition_meal_plan_progress
import ammo.composeapp.generated.resources.nutrition_meal_plan_section_daily
import ammo.composeapp.generated.resources.nutrition_meal_plan_section_days
import ammo.composeapp.generated.resources.nutrition_meal_plan_section_today
import ammo.composeapp.generated.resources.nutrition_meal_plan_section_week
import ammo.composeapp.generated.resources.nutrition_meal_plan_title
import ammo.composeapp.generated.resources.nutrition_meal_slot_unplanned
import ammo.composeapp.generated.resources.nutrition_meal_suggest_quick_ai
import ammo.composeapp.generated.resources.nutrition_ai_criteria_quick_meal
import ammo.composeapp.generated.resources.nutrition_today
import ammo.composeapp.generated.resources.nutrition_week_label
import ammo.composeapp.generated.resources.nutrition_favorite_cancel
import ammo.composeapp.generated.resources.nutrition_favorite_cap_body
import ammo.composeapp.generated.resources.nutrition_favorite_cap_title
import ammo.composeapp.generated.resources.nutrition_favorite_error
import ammo.composeapp.generated.resources.nutrition_favorite_offline
import ammo.composeapp.generated.resources.nutrition_favorite_removed
import ammo.composeapp.generated.resources.nutrition_favorite_replace
import ammo.composeapp.generated.resources.nutrition_favorite_replaced
import ammo.composeapp.generated.resources.nutrition_favorite_saved
import ammo.composeapp.generated.resources.nutrition_week_next
import ammo.composeapp.generated.resources.nutrition_week_previous
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_title
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_section_to_buy
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_section_staples
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_section_already
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_select_all
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_clear_all
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_selected_count
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_add_selected
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_not_now
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_checked
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_unchecked
import ammo.composeapp.generated.resources.nutrition_meal_grocery_review_disabled

import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import app.mymultiverse.ammo.domain.nutrition.MealGroceryReview
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun WeeklyMealPlanScreen(
    onBack: () -> Unit,
    onOpenSection: (NutritionSection, NutritionAiMode?) -> Unit,
    onOpenAiSheet: (AiHelperLaunchContext) -> Unit = {},
    showBackButton: Boolean = true,
    embeddedInTabs: Boolean = false,
    modifier: Modifier = Modifier,
    screenModel: NutritionScreenModel = koinInject(),
) {
    val languageManager = koinInject<LanguageManager>()
    val currentLanguage by languageManager.currentLanguage.collectAsState()

    key(currentLanguage) {
        WeeklyMealPlanScreenContent(
            onBack = onBack,
            onOpenSection = onOpenSection,
            onOpenAiSheet = onOpenAiSheet,
            showBackButton = showBackButton,
            embeddedInTabs = embeddedInTabs,
            modifier = modifier,
            screenModel = screenModel,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeeklyMealPlanScreenContent(
    onBack: () -> Unit,
    onOpenSection: (NutritionSection, NutritionAiMode?) -> Unit,
    onOpenAiSheet: (AiHelperLaunchContext) -> Unit,
    showBackButton: Boolean,
    embeddedInTabs: Boolean,
    modifier: Modifier,
    screenModel: NutritionScreenModel,
) {
    val mealPlan by screenModel.mealPlan.collectAsState()
    val syncStatus by screenModel.syncStatus.collectAsState()
    val canWrite by screenModel.canWriteHouseholdData.collectAsState()
    val isRefreshing by screenModel.isRefreshing.collectAsState()
    val showPartnerNudge by screenModel.showMealPlanPartnerNudge.collectAsState()
    val isNudgingMealPlanPartners by screenModel.isNudgingMealPlanPartners.collectAsState()
    val mealPlanPartnerNudgeResult by screenModel.mealPlanPartnerNudgeResult.collectAsState()
    val mealGroceryLoading by screenModel.mealGroceryLoading.collectAsState()
    val mealGroceryResult by screenModel.mealGroceryResult.collectAsState()
    val mealGroceryReview by screenModel.mealGroceryReview.collectAsState()
    val weekOffset by screenModel.weekOffset.collectAsState()
    val favoriteDishes by screenModel.favoriteDishes.collectAsState()
    val favoritesRemoteAvailable by screenModel.favoritesRemoteAvailable.collectAsState()
    val favoriteFeedback by screenModel.favoriteFeedback.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pullRefreshState = rememberPullToRefreshState()
    var showClearWeekDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var capDialogLabel by remember { mutableStateOf<String?>(null) }

    val todayIndex = remember(screenModel.weekKey) { WeekCalendar.todayIndexInWeek(screenModel.weekKey) }
    val orderedDays = remember(mealPlan, todayIndex) {
        MealPlanDayOrdering.orderDaysForDisplay(mealPlan.days, todayIndex)
    }
    val mealProgress = remember(mealPlan.days) { NutritionHubSummary.mealPlanProgress(mealPlan.days) }
    val weekLabel = stringResource(
        Res.string.nutrition_week_label,
        WeekCalendar.formatWeekRange(screenModel.weekKey),
    )
    val previousWeekLabel = stringResource(Res.string.nutrition_week_previous)
    val nextWeekLabel = stringResource(Res.string.nutrition_week_next)
    val todayLabel = stringResource(Res.string.nutrition_today)
    val progressLabel = stringResource(
        Res.string.nutrition_meal_plan_progress,
        mealProgress.plannedSlots,
        mealProgress.totalSlots,
    )
    val dailySectionTitle = stringResource(Res.string.nutrition_meal_plan_section_daily)
    val dailySectionHint = stringResource(Res.string.nutrition_meal_plan_daily_hint)

    val generateGroceryLabel = stringResource(Res.string.nutrition_meal_generate_grocery)
    val lunchLabel = stringResource(Res.string.nutrition_meal_lunch)
    val dinnerLabel = stringResource(Res.string.nutrition_meal_dinner)
    val suggestQuickMealLabel = stringResource(Res.string.nutrition_meal_suggest_quick_ai)
    val groceryNoneNew = stringResource(Res.string.nutrition_meal_grocery_none_new)
    val groceryError = stringResource(Res.string.nutrition_meal_grocery_error)

    val partnerNudgeTitle = stringResource(Res.string.nutrition_meal_plan_partner_nudge_title)
    val partnerNudgeBody = stringResource(Res.string.nutrition_meal_plan_partner_nudge_body)
    val partnerNudgeAction = stringResource(Res.string.nutrition_meal_plan_partner_nudge_action)
    val partnerNudgeToolbar = stringResource(Res.string.nutrition_meal_plan_partner_nudge_toolbar)
    val partnerNudgeSuccess = stringResource(Res.string.nutrition_meal_plan_partner_nudge_success)
    val partnerNudgeCooldown = stringResource(Res.string.nutrition_meal_plan_partner_nudge_cooldown)
    val partnerNudgeError = stringResource(Res.string.nutrition_meal_plan_partner_nudge_error)

    val partnerNudgeSnackbarMessage = when (mealPlanPartnerNudgeResult) {
        NutritionScreenModel.MealPlanPartnerNudgeResult.Success -> partnerNudgeSuccess
        NutritionScreenModel.MealPlanPartnerNudgeResult.Cooldown -> partnerNudgeCooldown
        NutritionScreenModel.MealPlanPartnerNudgeResult.Error -> partnerNudgeError
        null -> null
    }

    val favoriteKeys = remember(favoriteDishes) { favoriteDishes.map { it.normalisedLabel }.toSet() }
    val favoriteSavedMessage = stringResource(Res.string.nutrition_favorite_saved)
    val favoriteRemovedMessage = stringResource(Res.string.nutrition_favorite_removed)
    val favoriteReplacedMessage = stringResource(Res.string.nutrition_favorite_replaced)
    val favoriteOfflineMessage = stringResource(Res.string.nutrition_favorite_offline)
    val favoriteErrorMessage = stringResource(Res.string.nutrition_favorite_error)

    LaunchedEffect(favoriteFeedback) {
        when (val feedback = favoriteFeedback) {
            is FavoriteFeedback.Saved ->
                snackbarHostState.showSnackbar(favoriteSavedMessage)
            is FavoriteFeedback.Removed ->
                snackbarHostState.showSnackbar(favoriteRemovedMessage)
            is FavoriteFeedback.Replaced ->
                snackbarHostState.showSnackbar(favoriteReplacedMessage)
            is FavoriteFeedback.OfflineError ->
                snackbarHostState.showSnackbar(favoriteOfflineMessage)
            is FavoriteFeedback.Error ->
                snackbarHostState.showSnackbar(favoriteErrorMessage)
            is FavoriteFeedback.CapReached ->
                capDialogLabel = feedback.requestedLabel
            null -> Unit
        }
        screenModel.consumeFavoriteFeedback()
    }

    // The AI sheet closes the moment a plan is applied, so the confirmation belongs here.
    // It names the household when there is one, which is the only signal the user gets
    // that the week they just generated is now shared.
    val mealPlanApplied by screenModel.mealPlanAppliedFeedback.collectAsState()
    val appliedHouseholdMessage = stringResource(Res.string.nutrition_ai_saved_household)
    val appliedPersonalMessage = stringResource(Res.string.nutrition_ai_saved_personal)
    LaunchedEffect(mealPlanApplied) {
        val shared = mealPlanApplied ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            if (shared) appliedHouseholdMessage else appliedPersonalMessage,
        )
        screenModel.consumeMealPlanAppliedFeedback()
    }

    val aiSignInMessage = stringResource(Res.string.nutrition_ai_error_sign_in)
    val aiDailyLimitMessage = stringResource(Res.string.nutrition_ai_error_daily_limit)
    val aiUnavailableMessage = stringResource(Res.string.nutrition_ai_error_unavailable)
    val aiNetworkMessage = stringResource(Res.string.nutrition_ai_error_network)
    val mealGrocerySnackbarMessage = mealGroceryResult?.let { result ->
        val slotLabel = when (result.slot) {
            MealSlot.Lunch -> lunchLabel
            MealSlot.Dinner -> dinnerLabel
        }
        when {
            // Say what actually went wrong. This used to open a sheet asking for a
            // Gemini API key, which the app no longer uses for anything.
            result.errorKind == AiErrorKind.SignInRequired -> aiSignInMessage
            result.errorKind == AiErrorKind.DailyLimitReached -> aiDailyLimitMessage
            result.errorKind == AiErrorKind.ServiceUnavailable -> aiUnavailableMessage
            result.errorKind == AiErrorKind.Network -> aiNetworkMessage
            result.isError -> groceryError
            result.itemCount == 0 -> groceryNoneNew
            else -> stringResource(
                Res.string.nutrition_meal_grocery_added,
                result.itemCount,
                result.dayLabel,
                slotLabel,
            )
        }
    }

    LaunchedEffect(mealGrocerySnackbarMessage) {
        val message = mealGrocerySnackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        screenModel.consumeMealGroceryResult()
    }

    LaunchedEffect(partnerNudgeSnackbarMessage) {
        val message = partnerNudgeSnackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        screenModel.consumeMealPlanPartnerNudgeResult()
    }

    val todayEntry = todayIndex?.let { index -> orderedDays.firstOrNull { it.index == index } }
    val upcomingEntries = if (todayIndex != null) {
        orderedDays.filter { it.index != todayIndex }
    } else {
        orderedDays
    }
    val daysSectionTitle = if (todayIndex != null) {
        stringResource(Res.string.nutrition_meal_plan_section_week)
    } else {
        stringResource(Res.string.nutrition_meal_plan_section_days)
    }
    val isEmptyWeek = mealProgress.plannedSlots == 0
    // Computed once so the item builder and scrollToDailySection's index share
    // the exact same values: a shown optional item both renders and shifts the
    // scroll target by one slot, so a mismatch lands the scroll one item early.
    val hasSyncBanner = shouldShowSyncBannerOnListScreen(syncStatus)
    val hasPartnerNudge = showPartnerNudge
    val hasViewerNotice = !canWrite
    val hasEmptyWeek = isEmptyWeek

    fun loadingSlotFor(dayIndex: Int): MealSlot? {
        val request = mealGroceryLoading ?: return null
        return if (request.dayIndex == dayIndex) request.slot else null
    }

    fun openSuggestQuickMeal(dayIndex: Int, criteria: String, slot: MealSlot) {
        onOpenAiSheet(
            AiHelperLaunchContext(
                mode = NutritionAiMode.MealPlan,
                mealPlanScope = MealPlanGenerationScope.SingleMeal(dayIndex, slot),
                initialCriteria = criteria,
                targetMealSlot = slot,
                offerIngredientsAfterApply = true,
            ),
        )
    }

    fun scrollToDailySection() {
        scope.launch {
            val targetIndex = mealPlanActiveItemListIndex(
                syncStatus = syncStatus,
                hasPartnerNudge = hasPartnerNudge,
                hasViewerNotice = hasViewerNotice,
                hasEmptyWeek = hasEmptyWeek,
            )
            listState.animateScrollToItem(targetIndex.coerceAtMost(listState.layoutInfo.totalItemsCount - 1))
        }
    }

    @Composable
    fun dayCard(entry: MealPlanDayEntry, isToday: Boolean, initiallyExpanded: Boolean) {
        val entryDayLabel = nutritionDayLabel(entry.index)
        val quickLunchCriteria = stringResource(
            Res.string.nutrition_ai_criteria_quick_meal,
            lunchLabel,
        )
        val quickDinnerCriteria = stringResource(
            Res.string.nutrition_ai_criteria_quick_meal,
            dinnerLabel,
        )
        val canCopyToTomorrow = MealPlanPresentation.tomorrowIndex(entry.index) != null &&
            entry.day.dinner.isNotBlank()
        MealPlanDayCard(
            dayIndex = entry.index,
            dayLabel = entryDayLabel,
            day = entry.day,
            weekDays = mealPlan.days,
            isToday = isToday,
            todayLabel = stringResource(Res.string.nutrition_today),
            lunchLabel = lunchLabel,
            dinnerLabel = dinnerLabel,
            notPlannedLabel = stringResource(Res.string.nutrition_meal_plan_not_planned),
            unplannedSlotLabel = stringResource(Res.string.nutrition_meal_slot_unplanned),
            expandDayLabel = stringResource(Res.string.nutrition_meal_plan_expand_day),
            collapseDayLabel = stringResource(Res.string.nutrition_meal_plan_collapse_day),
            generateGroceryLabel = generateGroceryLabel,
            copyToTomorrowLabel = stringResource(Res.string.nutrition_meal_copy_to_lunch),
            clearFieldLabel = stringResource(Res.string.nutrition_meal_clear_field),
            onLunchChange = { lunch -> screenModel.updateMeal(entry.index, lunch = lunch) },
            onDinnerChange = { dinner -> screenModel.updateMeal(entry.index, dinner = dinner) },
            onGenerateGroceryForMeal = { slot ->
                screenModel.generateGroceryForMeal(
                    dayIndex = entry.index,
                    slot = slot,
                    dayLabel = entryDayLabel,
                )
            },
            onCopyToTomorrowLunch = if (canCopyToTomorrow && canWrite) {
                { screenModel.copyDinnerToTomorrowLunch(entry.index) }
            } else {
                null
            },
            onClearLunch = if (canWrite) {
                { screenModel.clearMealSlot(entry.index, MealSlot.Lunch) }
            } else {
                null
            },
            onClearDinner = if (canWrite) {
                { screenModel.clearMealSlot(entry.index, MealSlot.Dinner) }
            } else {
                null
            },
            loadingMeal = loadingSlotFor(entry.index),
            readOnly = !canWrite,
            initiallyExpanded = initiallyExpanded,
            suggestQuickMealLabel = if (canWrite) suggestQuickMealLabel else null,
            onSuggestQuickMeal = if (canWrite) {
                { slot ->
                    val criteria = when (slot) {
                        MealSlot.Lunch -> quickLunchCriteria
                        MealSlot.Dinner -> quickDinnerCriteria
                    }
                    openSuggestQuickMeal(entry.index, criteria, slot)
                }
            } else {
                null
            },
            favoriteKeys = favoriteKeys,
            onToggleFavorite = { label -> screenModel.toggleFavorite(label) },
            favoriteEnabled = favoritesRemoteAvailable,
        )
    }

    if (showClearWeekDialog) {
        AlertDialog(
            onDismissRequest = { showClearWeekDialog = false },
            title = { Text(stringResource(Res.string.nutrition_meal_clear_week_confirm_title)) },
            text = { Text(stringResource(Res.string.nutrition_meal_clear_week_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        screenModel.clearMealPlanWeek()
                        showClearWeekDialog = false
                    },
                ) {
                    Text(stringResource(Res.string.nutrition_meal_clear_week))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearWeekDialog = false }) {
                    Text(stringResource(Res.string.nutrition_grocery_cancel_edit))
                }
            },
        )
    }

    if (capDialogLabel != null) {
        var selectedNormalised by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { capDialogLabel = null },
            title = { Text(stringResource(Res.string.nutrition_favorite_cap_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(Res.string.nutrition_favorite_cap_body))
                    favoriteDishes.forEach { fav ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selectedNormalised == fav.normalisedLabel,
                                    role = Role.RadioButton,
                                    onClick = { selectedNormalised = fav.normalisedLabel },
                                )
                                .padding(vertical = 8.dp),
                        ) {
                            RadioButton(
                                selected = selectedNormalised == fav.normalisedLabel,
                                onClick = null,
                            )
                            Text(
                                text = fav.label,
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .weight(1f),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val remove = selectedNormalised
                        val newLabel = capDialogLabel
                        capDialogLabel = null
                        if (remove != null && newLabel != null) {
                            screenModel.replaceFavorite(remove, newLabel)
                        }
                    },
                    enabled = selectedNormalised != null,
                ) {
                    Text(stringResource(Res.string.nutrition_favorite_replace))
                }
            },
            dismissButton = {
                TextButton(onClick = { capDialogLabel = null }) {
                    Text(stringResource(Res.string.nutrition_favorite_cancel))
                }
            },
        )
    }

    NutritionScaffold(
        title = stringResource(Res.string.nutrition_meal_plan_title),
        onBack = onBack,
        showBackButton = showBackButton,
        modifier = modifier.fillMaxSize(),
        snackbarHost = { JourneySnackbarHost(hostState = snackbarHostState) },
        actions = {
            if (showPartnerNudge) {
                JourneyIconButton(
                    onClick = screenModel::nudgePartnersToUpdateMealPlan,
                    enabled = !isNudgingMealPlanPartners,
                    modifier = Modifier.testTag(MealPlanPartnerNudgeTestTags.TOOLBAR),
                ) {
                    JourneyIcon(
                        role = AppIconRole.NotifyPartners,
                        contentDescription = partnerNudgeToolbar,
                    )
                }
            }
            if (canWrite) {
                JourneyIconButton(onClick = { showOverflowMenu = true }) {
                    JourneyIcon(
                        role = AppIconRole.ChromeOverflow,
                        contentDescription = stringResource(Res.string.nutrition_meal_clear_week),
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.nutrition_meal_clear_week)) },
                        onClick = {
                            showOverflowMenu = false
                            showClearWeekDialog = true
                        },
                        modifier = Modifier.testTag(MealPlanTestTags.CLEAR_WEEK),
                    )
                }
            }
        },
    ) { padding ->
        BoxWithConstraints(modifier = Modifier.screenContentAreaScrollable(padding)) {
            val isWideLayout = maxWidth >= ScreenLayout.expandedMinWidth

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = screenModel::refresh,
                state = pullRefreshState,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MealPlanTestTags.SCROLL_LIST),
                    state = listState,
                    contentPadding = screenListPadding(
                        extraBottom = if (embeddedInTabs) {
                            ScreenLayout.sectionSpacing
                        } else {
                            ScreenLayout.contentBottomPadding
                        },
                    ),
                    verticalArrangement = Arrangement.spacedBy(ScreenLayout.listItemSpacing),
                ) {
                    item(key = "week-selector") {
                        WeekSelectorBanner(
                            weekLabel = weekLabel,
                            canGoToPreviousWeek = screenModel.canGoToPreviousWeek,
                            canGoToNextWeek = screenModel.canGoToNextWeek,
                            previousWeekLabel = previousWeekLabel,
                            nextWeekLabel = nextWeekLabel,
                            onPreviousWeek = { screenModel.selectWeekOffset(weekOffset - 1) },
                            onNextWeek = { screenModel.selectWeekOffset(weekOffset + 1) },
                            todayLabel = if (weekOffset > 0) todayLabel else null,
                            onToday = if (weekOffset > 0) { { screenModel.selectWeekOffset(0) } } else null,
                        )
                    }

                    if (hasSyncBanner) {
                        item(key = "sync-banner") {
                            NutritionSyncStatusBanner(status = syncStatus)
                        }
                    }

                    item(key = "week-overview") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(MealPlanTestTags.WEEK_OVERVIEW),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NutritionProgressChip(
                                label = progressLabel,
                                progress = mealProgress.plannedSlots.toFloat() / mealProgress.totalSlots,
                                accentColor = JourneySemanticColors.brandTerracotta(),
                            )
                        }
                    }

                    if (hasPartnerNudge) {
                        item(key = "partner-nudge") {
                            PartnerNudgeCard(
                                title = partnerNudgeTitle,
                                body = partnerNudgeBody,
                                actionLabel = partnerNudgeAction,
                                onNudgePartners = screenModel::nudgePartnersToUpdateMealPlan,
                                loading = isNudgingMealPlanPartners,
                                accentColor = JourneySemanticColors.brandTerracotta(),
                                rootTestTag = MealPlanPartnerNudgeTestTags.ROOT,
                                actionTestTag = MealPlanPartnerNudgeTestTags.ACTION,
                            )
                        }
                    }

                    if (hasViewerNotice) {
                        item(key = "viewer-notice") {
                            HouseholdViewerReadOnlyNotice()
                        }
                    }

                    if (hasEmptyWeek) {
                        item(key = "empty-state") {
                            JourneyEmptyState(
                                title = stringResource(Res.string.nutrition_meal_plan_empty_title),
                                body = stringResource(Res.string.nutrition_meal_plan_empty_body),
                                nutritionFeature = NutritionFeatureKind.MealPlan,
                                primaryActionLabel = stringResource(
                                    Res.string.nutrition_meal_plan_empty_cta_manual,
                                ),
                                onPrimaryAction = ::scrollToDailySection,
                                testTag = MealPlanEmptyStateTestTags.ROOT,
                                primaryActionTestTag = MealPlanEmptyStateTestTags.ADD_MANUALLY,
                            )
                        }
                    }

                    item(key = "daily-section-header") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FamilyLogisticsSectionHeader(
                                title = dailySectionTitle,
                                titleModifier = Modifier.testTag(MealPlanTestTags.DAILY_SECTION),
                            )
                            Text(
                                text = dailySectionHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = JourneySemanticColors.inkMuted(),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }

                    if (isWideLayout && todayEntry != null && upcomingEntries.isNotEmpty()) {
                        item(key = "wide-days") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(MealPlanTestTags.WIDE_DAYS_ROW),
                                horizontalArrangement = Arrangement.spacedBy(ScreenLayout.horizontalPadding),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(ScreenLayout.listItemSpacing),
                                ) {
                                    FamilyLogisticsSectionHeader(
                                        title = stringResource(Res.string.nutrition_meal_plan_section_today),
                                    )
                                    dayCard(todayEntry, isToday = true, initiallyExpanded = true)
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(ScreenLayout.listItemSpacing),
                                ) {
                                    FamilyLogisticsSectionHeader(title = daysSectionTitle)
                                    upcomingEntries.forEach { entry ->
                                        dayCard(entry, isToday = false, initiallyExpanded = false)
                                    }
                                }
                            }
                        }
                    } else {
                        if (todayEntry != null) {
                            item(key = "today-header") {
                                FamilyLogisticsSectionHeader(
                                    title = stringResource(Res.string.nutrition_meal_plan_section_today),
                                )
                            }
                            item(key = "today-card") {
                                dayCard(todayEntry, isToday = true, initiallyExpanded = true)
                            }
                        }

                        if (upcomingEntries.isNotEmpty()) {
                            item(key = "upcoming-header") {
                                FamilyLogisticsSectionHeader(title = daysSectionTitle)
                            }
                            items(upcomingEntries, key = { it.index }, contentType = { "day" }) { entry ->
                                dayCard(entry, isToday = false, initiallyExpanded = false)
                            }
                        }
                    }
                }
            }
        }
    }

    // Meal grocery review bottom sheet
    val review = mealGroceryReview
    if (review != null) {
        MealGroceryReviewSheetContent(
            review = review,
            onToggle = { label: String -> screenModel.toggleMealGroceryReviewLine(label) },
            onSetAllSelected = { selected: Boolean -> screenModel.setAllMealGroceryReviewSelected(selected) },
            onConfirm = screenModel::confirmMealGroceryReview,
            onDismiss = screenModel::dismissMealGroceryReview,
        )
    }
}
// ── Meal grocery review sheet ──────────────────────────────────────────────────────

object ReviewTestTags {
    const val SHEET = "meal_grocery_review_sheet"
    const val SECTION_TO_BUY = "meal_grocery_review_section_to_buy"
    const val SECTION_STAPLES = "meal_grocery_review_section_staples"
    const val SECTION_ALREADY = "meal_grocery_review_section_already"
    const val ROW_PREFIX = "meal_grocery_review_row_"
    const val ADD_BUTTON = "meal_grocery_review_add_button"
    const val NOT_NOW_BUTTON = "meal_grocery_review_not_now_button"
    const val SELECT_ALL_BUTTON = "meal_grocery_review_select_all"
    const val CLEAR_ALL_BUTTON = "meal_grocery_review_clear_all"
    const val SELECTED_COUNT_LIVE_REGION = "meal_grocery_review_selected_count"
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealGroceryReviewSheetContent(
    review: MealGroceryReview.Review,
    onToggle: (String) -> Unit,
    onSetAllSelected: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedCount = review.selected.size
    val totalSelectable = review.lines.count { it.kind != MealGroceryReview.Kind.ALREADY_ON_LIST }
    val allSelected = selectedCount == totalSelectable && totalSelectable > 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = JourneySemanticColors.cardSurface(),
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 16.dp)
                .testTag(ReviewTestTags.SHEET),
        ) {
            Text(
                text = stringResource(Res.string.nutrition_meal_grocery_review_title, review.dishText),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics { heading() },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = { onSetAllSelected(true) },
                    enabled = !allSelected,
                    modifier = Modifier.testTag(ReviewTestTags.SELECT_ALL_BUTTON),
                ) {
                    Text(stringResource(Res.string.nutrition_meal_grocery_review_select_all))
                }
                TextButton(
                    onClick = { onSetAllSelected(false) },
                    enabled = selectedCount > 0,
                    modifier = Modifier.testTag(ReviewTestTags.CLEAR_ALL_BUTTON),
                ) {
                    Text(stringResource(Res.string.nutrition_meal_grocery_review_clear_all))
                }
            }

            Text(
                text = stringResource(Res.string.nutrition_meal_grocery_review_selected_count, selectedCount),
                style = MaterialTheme.typography.bodySmall,
                color = JourneySemanticColors.inkMuted(),
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .testTag(ReviewTestTags.SELECTED_COUNT_LIVE_REGION)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.5f),
            ) {
                val toBuy = review.lines.filter { it.kind == MealGroceryReview.Kind.TO_BUY }
                val staples = review.lines.filter { it.kind == MealGroceryReview.Kind.PANTRY_STAPLE }
                val already = review.lines.filter { it.kind == MealGroceryReview.Kind.ALREADY_ON_LIST }

                if (toBuy.isNotEmpty()) {
                    item(key = "header_to_buy") {
                        Text(
                            text = stringResource(Res.string.nutrition_meal_grocery_review_section_to_buy),
                            style = MaterialTheme.typography.titleSmall,
                            color = JourneySemanticColors.inkMuted(),
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag(ReviewTestTags.SECTION_TO_BUY)
                                .semantics { heading() },
                        )
                    }
                    itemsIndexed(toBuy, key = { _, line -> "to_buy_${line.label}" }) { _, line ->
                        ReviewRow(
                            label = line.label,
                            isSelected = line.label in review.selected,
                            isDisabled = false,
                            onToggle = { onToggle(line.label) },
                        )
                    }
                }

                if (staples.isNotEmpty()) {
                    item(key = "header_staples") {
                        Text(
                            text = stringResource(Res.string.nutrition_meal_grocery_review_section_staples),
                            style = MaterialTheme.typography.titleSmall,
                            color = JourneySemanticColors.inkMuted(),
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag(ReviewTestTags.SECTION_STAPLES)
                                .semantics { heading() },
                        )
                    }
                    itemsIndexed(staples, key = { _, line -> "staple_${line.label}" }) { _, line ->
                        ReviewRow(
                            label = line.label,
                            isSelected = line.label in review.selected,
                            isDisabled = false,
                            onToggle = { onToggle(line.label) },
                        )
                    }
                }

                if (already.isNotEmpty()) {
                    item(key = "header_already") {
                        Text(
                            text = stringResource(Res.string.nutrition_meal_grocery_review_section_already),
                            style = MaterialTheme.typography.titleSmall,
                            color = JourneySemanticColors.inkMuted(),
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag(ReviewTestTags.SECTION_ALREADY)
                                .semantics { heading() },
                        )
                    }
                    itemsIndexed(already, key = { _, line -> "already_${line.label}" }) { _, line ->
                        ReviewRow(
                            label = line.label,
                            isSelected = false,
                            isDisabled = true,
                            onToggle = {},
                        )
                    }
                }
            }
HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(ReviewTestTags.NOT_NOW_BUTTON),
                ) {
                    Text(stringResource(Res.string.nutrition_meal_grocery_review_not_now))
                }
                FilledTonalButton(
                    onClick = onConfirm,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(ReviewTestTags.ADD_BUTTON),
                ) {
                    Text(
                        stringResource(Res.string.nutrition_meal_grocery_review_add_selected, selectedCount),
                    )
                }
            }
        }
    }
}
@Composable
private fun ReviewRow(
    label: String,
    isSelected: Boolean,
    isDisabled: Boolean,
    onToggle: () -> Unit,
) {
    val checkedDescription = if (isSelected) {
        stringResource(Res.string.nutrition_meal_grocery_review_checked)
    } else {
        stringResource(Res.string.nutrition_meal_grocery_review_unchecked)
    }
    val disabledDescription = if (isDisabled) {
        stringResource(Res.string.nutrition_meal_grocery_review_disabled)
    } else {
        ""
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (isDisabled) Modifier else Modifier.clickable(
                    onClick = onToggle,
                    role = Role.Checkbox,
                )
            )
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("${ReviewTestTags.ROW_PREFIX}$label")
            .semantics {
                contentDescription = "$label, $checkedDescription"
                if (isDisabled && disabledDescription.isNotEmpty()) {
                    stateDescription = disabledDescription
                }
            },
    ) {
        Checkbox(
            checked = isSelected || isDisabled,
            onCheckedChange = if (isDisabled) null else { _: Boolean -> onToggle() },
            enabled = !isDisabled,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isDisabled) {
                JourneySemanticColors.inkMuted()
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.weight(1f),
        )
    }
}
