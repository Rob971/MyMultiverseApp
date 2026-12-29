package app.mymultiverse.ammo.presentation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import app.mymultiverse.ammo.data.observability.AppLogger
import app.mymultiverse.ammo.domain.model.auth.AuthState
import app.mymultiverse.ammo.domain.manager.AppThemePreferences
import app.mymultiverse.ammo.domain.manager.LanguageManager
import app.mymultiverse.ammo.domain.manager.ThemeManager
import app.mymultiverse.ammo.domain.repository.AuthRepository
import app.mymultiverse.ammo.presentation.components.NapolitanBackground
import app.mymultiverse.ammo.presentation.navigation.AppNavigator
import app.mymultiverse.ammo.data.invite.HouseholdPushEvents
import app.mymultiverse.ammo.presentation.navigation.AppRoute
import app.mymultiverse.ammo.presentation.navigation.AppMainTab
import app.mymultiverse.ammo.presentation.navigation.HouseholdContext
import app.mymultiverse.ammo.presentation.navigation.MainTabShell
import app.mymultiverse.ammo.presentation.navigation.NutritionSection
import app.mymultiverse.ammo.presentation.navigation.rememberAppNavigator
import app.mymultiverse.ammo.presentation.platform.ConfigureSystemBars
import app.mymultiverse.ammo.presentation.PlatformPushSetup
import app.mymultiverse.ammo.domain.AppBuildInfo
import app.mymultiverse.ammo.domain.platform.AppStoreLauncher
import app.mymultiverse.ammo.domain.platform.ReleaseChannel
import app.mymultiverse.ammo.domain.AppVersionPolicy
import app.mymultiverse.ammo.domain.repository.MinimumVersionSource
import app.mymultiverse.ammo.presentation.components.UpdateRequiredScreen
import app.mymultiverse.ammo.domain.model.sharing.HouseholdMembershipStatus
import app.mymultiverse.ammo.domain.model.sharing.HouseholdGateError
import app.mymultiverse.ammo.presentation.components.JourneyErrorContent
import app.mymultiverse.ammo.presentation.components.JourneyLoadingContent
import app.mymultiverse.ammo.presentation.navigation.resolvePostAuthRoute
import app.mymultiverse.ammo.presentation.navigation.shouldBlockAuthenticatedShell
import app.mymultiverse.ammo.presentation.screens.onboarding.AuthScreen
import app.mymultiverse.ammo.presentation.screens.auth.LoginScreen
import app.mymultiverse.ammo.presentation.screens.householdsetup.HouseholdCreationScreen
import app.mymultiverse.ammo.presentation.screens.home.HomePhase
import app.mymultiverse.ammo.presentation.screens.home.HomeScreen
import app.mymultiverse.ammo.presentation.screens.home.HomeScreenModel
import app.mymultiverse.ammo.presentation.screens.home.PostCreateFocusTarget
import app.mymultiverse.ammo.presentation.screens.household.HouseholdMembersFlow
import app.mymultiverse.ammo.presentation.invite.InviteJoinAcceptError
import app.mymultiverse.ammo.presentation.invite.InviteJoinAcceptState
import app.mymultiverse.ammo.presentation.invite.InviteJoinFlowCoordinator
import app.mymultiverse.ammo.presentation.screens.invite.InviteEmailMismatchScreen
import app.mymultiverse.ammo.domain.repository.HouseholdRepository
import app.mymultiverse.ammo.presentation.screens.nutrition.NutritionFlow
import app.mymultiverse.ammo.presentation.screens.tour.ProductTourCatalog
import app.mymultiverse.ammo.presentation.screens.tour.ProductTourScreenModel
import app.mymultiverse.ammo.presentation.screens.tour.ProductTourUiState
import app.mymultiverse.ammo.presentation.screens.tour.SpotlightTourOverlay
import app.mymultiverse.ammo.presentation.theme.AppTheme
import org.jetbrains.compose.resources.stringResource
import ammo.composeapp.generated.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import app.mymultiverse.ammo.presentation.theme.ProvideAppDarkTheme
import org.koin.compose.koinInject

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun App() {
    val themeManager = koinInject<ThemeManager>()
    val themePreference by themeManager.currentPreference.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val darkTheme = AppThemePreferences.resolveDarkTheme(themePreference, systemDark)

    ProvideAppDarkTheme(darkTheme) {
        AppTheme(darkTheme = darkTheme) {
            ConfigureSystemBars(darkTheme = darkTheme)
        val authRepository = koinInject<AuthRepository>()
        val inviteFlow = koinInject<InviteJoinFlowCoordinator>()
        val logger = koinInject<AppLogger>()
        val languageManager = koinInject<LanguageManager>()
        val appStoreLauncher = koinInject<AppStoreLauncher>()
        val currentLanguage by languageManager.currentLanguage.collectAsState()
        val authState by authRepository.authState.collectAsState(initial = AuthState.Loading)
        val pendingInviteToken by inviteFlow.pendingInviteToken.collectAsState()

        val navigator = rememberAppNavigator(startDestination = AppRoute.Onboarding)

        // Forced-update gate: below the server's minimum version the app is unusable until updated.
        val minimumVersionSource = koinInject<MinimumVersionSource>()
        var updateRequired by remember { mutableStateOf(false) }
        LaunchedEffect(minimumVersionSource) {
            updateRequired = AppVersionPolicy.isBelowMinimum(
                current = AppBuildInfo.VERSION_NAME,
                minimum = minimumVersionSource.fetchMinimumVersion(),
            )
        }

        LaunchedEffect(Unit) {
            logger.startSession()
            inviteFlow.start()
            val updateChannel = ReleaseChannel.fromVersionName(AppBuildInfo.VERSION_NAME)
            appStoreLauncher.requestUpdate(updateChannel)
        }

        // Track locale in diagnostics context so every Crashlytics event carries the user's language.
        LaunchedEffect(currentLanguage) {
            logger.setLocale(currentLanguage)
        }

        // Requests location permission for Italian users (first launch only) and
        // then applies the locale/region-based default language.
        PlatformLocationPermissionSetup()
        PlatformPushSetup()

        LaunchedEffect(authState) {
            logger.onAuthStateChanged(authState)
        }

        LaunchedEffect(authRepository) {
            authRepository.restoreSession()
        }

        NapolitanBackground {
            if (updateRequired) {
                UpdateRequiredScreen(
                    onUpdate = {
                        // Always open the store page: requestUpdate() reports "started" even when Play
                        // cannot actually offer an update (sideloaded build), which would leave a dead button.
                        appStoreLauncher.openStoreListing(
                            ReleaseChannel.fromVersionName(AppBuildInfo.VERSION_NAME),
                        )
                    },
                )
                return@NapolitanBackground
            }
            when (val state = authState) {
                AuthState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                AuthState.Unauthenticated,
                AuthState.ConfigurationMissing,
                -> {
                    var showEmailAuth by rememberSaveable { mutableStateOf(false) }
                    LaunchedEffect(state) {
                        showEmailAuth = false
                        navigator.replaceCurrent(AppRoute.Onboarding)
                    }
                    if (showEmailAuth) {
                        LoginScreen(
                            showConfigMissing = state is AuthState.ConfigurationMissing,
                            showBackToSso = true,
                            onBackToSso = { showEmailAuth = false },
                        )
                    } else {
                        AuthScreen(
                            pendingInviteToken = pendingInviteToken,
                            showConfigMissing = state is AuthState.ConfigurationMissing,
                            onContinueWithEmail = { showEmailAuth = true },
                        )
                    }
                }

                is AuthState.Authenticated -> {
                    AuthenticatedApp(
                        navigator = navigator,
                    )
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AuthenticatedApp(
    navigator: AppNavigator,
) {
    val authRepository = koinInject<AuthRepository>()
    val householdRepository = koinInject<HouseholdRepository>()
    val inviteFlow = koinInject<InviteJoinFlowCoordinator>()
    val pendingInviteToken by inviteFlow.pendingInviteToken.collectAsState()
    val acceptState by inviteFlow.acceptState.collectAsState()
    val authState by authRepository.authState.collectAsState()
    val membership by householdRepository.observeMembershipStatus().collectAsState(
        initial = HouseholdMembershipStatus.Loading,
    )
    val retryScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        householdRepository.refreshMembership()
    }

    LaunchedEffect(pendingInviteToken) {
        if (!pendingInviteToken.isNullOrBlank()) {
            inviteFlow.acceptPendingInviteIfNeeded()
        }
    }

    LaunchedEffect(membership, pendingInviteToken, acceptState) {
        resolvePostAuthRoute(
            membership = membership,
            pendingInviteToken = pendingInviteToken,
            acceptState = acceptState,
        )?.let { route ->
            navigator.replaceCurrent(route)
        }
    }

    val emailMismatch = acceptState as? InviteJoinAcceptState.Failed
    if (emailMismatch?.error == InviteJoinAcceptError.EmailMismatch) {
        val mismatchContext = emailMismatch.mismatchContext
        if (mismatchContext != null) {
            InviteEmailMismatchScreen(
                invitedEmail = mismatchContext.invitedEmail,
                sessionEmail = (authState as? AuthState.Authenticated)?.user?.email.orEmpty(),
                onSignOutRetry = {
                    inviteFlow.retryAfterEmailMismatch { authRepository.signOut() }
                },
            )
            return
        }
    }

    if (shouldBlockAuthenticatedShell(membership, pendingInviteToken, acceptState)) {
        InviteRecoveryGate(
            membership = membership,
            pendingInviteToken = pendingInviteToken,
            acceptState = acceptState,
            householdRepository = householdRepository,
            onRetryAccept = inviteFlow::acceptPendingInviteIfNeeded,
            onExitInvite = inviteFlow::clearPendingInvite,
            retryScope = retryScope,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    when (val route = navigator.current) {
        AppRoute.HouseholdSetup -> {
            HouseholdCreationScreen(
                onHouseholdCreated = { householdId ->
                    navigator.replaceCurrent(AppRoute.Dashboard(householdId = householdId))
                },
            )
        }

        is AppRoute.Dashboard -> {
            AuthenticatedMainApp()
        }

        AppRoute.Onboarding,
        AppRoute.Home,
        is AppRoute.HouseholdMembers,
        is AppRoute.Nutrition,
        -> {
            AuthenticatedMainApp()
        }
    }
}

@Composable
fun InviteRecoveryGate(
    membership: HouseholdMembershipStatus,
    pendingInviteToken: String?,
    acceptState: InviteJoinAcceptState,
    householdRepository: HouseholdRepository,
    onRetryAccept: () -> Unit,
    onExitInvite: () -> Unit,
    retryScope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    val acceptFailed = acceptState as? InviteJoinAcceptState.Failed

    if (membership is HouseholdMembershipStatus.Error || acceptFailed != null) {
        val cause = (membership as? HouseholdMembershipStatus.Error)?.cause
        val message = when (cause) {
            is HouseholdGateError.NotConfigured ->
                stringResource(Res.string.household_gate_error_not_configured)
            is HouseholdGateError.AlreadyActive ->
                stringResource(Res.string.household_gate_error_already_active)
            else -> stringResource(Res.string.household_gate_error_generic)
        }
        val hasExit = !pendingInviteToken.isNullOrBlank()
        JourneyErrorContent(
            message = message,
            retryLabel = stringResource(Res.string.household_gate_retry),
            onRetry = {
                if (membership is HouseholdMembershipStatus.Error) {
                    retryScope.launch { householdRepository.refreshMembership() }
                } else {
                    onRetryAccept()
                }
            },
            secondaryActionLabel = if (hasExit) stringResource(Res.string.action_cancel) else null,
            onSecondaryAction = if (hasExit) { { onExitInvite() } } else null,
            modifier = modifier,
            retryButtonTestTag = InviteRecoveryGateTestTags.RETRY,
            secondaryActionTestTag = InviteRecoveryGateTestTags.CANCEL,
        )
    } else {
        JourneyLoadingContent(
            message = stringResource(Res.string.household_gate_loading),
            modifier = modifier,
        )
    }
}

object InviteRecoveryGateTestTags {
    const val RETRY = "invite_recovery_retry"
    const val CANCEL = "invite_recovery_cancel"
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AuthenticatedMainApp() {
    val navigator = rememberAppNavigator()
    val route = navigator.current
    val homeScreenModel = koinInject<HomeScreenModel>()
    val homePhase by homeScreenModel.homePhase.collectAsState()
    var selectedTab by rememberSaveable { mutableStateOf(AppMainTab.Home) }
    var nutritionHousehold by remember { mutableStateOf<HouseholdContext?>(null) }

    val tourScreenModel = koinInject<ProductTourScreenModel>()
    val tourSteps = remember { ProductTourCatalog.defaultSteps() }
    val tourState by tourScreenModel.uiState.collectAsState()
    val isTourActive = tourState is ProductTourUiState.Active

    // Wait for HomePhase.Welcome so hub + bottom-nav spotlight targets are composed
    // before the tour advances past the welcome step.
    LaunchedEffect(homePhase) {
        if (homePhase is HomePhase.Welcome) {
            tourScreenModel.maybeShowTour(
                versionKey = ProductTourCatalog.TOUR_ID,
                steps = tourSteps,
            )
        }
    }

    // Keep the user on Today while the tour is active so all four step targets stay
    // registered and the walkthrough can complete successfully.
    LaunchedEffect(isTourActive) {
        if (isTourActive && selectedTab != AppMainTab.Home) {
            selectedTab = AppMainTab.Home
        }
    }

    val logger = koinInject<AppLogger>()
    LaunchedEffect(selectedTab) {
        logger.breadcrumb("main_tab_selected tab=${selectedTab.name.lowercase()}")
    }
    val nutritionContext by homeScreenModel.nutritionHouseholdContext.collectAsState()
    val resolvedHousehold = nutritionHousehold ?: nutritionContext

    LaunchedEffect(nutritionContext?.id) {
        if (nutritionContext != null) {
            nutritionHousehold = nutritionContext
        }
    }

    LaunchedEffect(Unit) {
        HouseholdPushEvents.consumePendingMemberJoinedHouseholdId()?.let { householdId ->
            if (nutritionContext?.id == householdId || resolvedHousehold?.id == householdId) {
                navigator.navigateTo(
                    AppRoute.HouseholdMembers(household = resolvedHousehold ?: nutritionContext),
                )
            }
        }
        HouseholdPushEvents.consumePendingGroceryListNudge()?.let {
            selectedTab = AppMainTab.Grocery
        }
        HouseholdPushEvents.consumePendingGroceryItemAdded()?.let {
            selectedTab = AppMainTab.Grocery
        }
        HouseholdPushEvents.consumePendingMealPlanItemAdded()?.let {
            selectedTab = AppMainTab.MealPlan
        }
    }

    LaunchedEffect(Unit) {
        HouseholdPushEvents.memberJoinedHouseholdIds.collect { householdId ->
            if (nutritionContext?.id == householdId || resolvedHousehold?.id == householdId) {
                navigator.navigateTo(
                    AppRoute.HouseholdMembers(household = resolvedHousehold ?: nutritionContext),
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        HouseholdPushEvents.groceryListNudges.collect {
            selectedTab = AppMainTab.Grocery
        }
    }

    LaunchedEffect(Unit) {
        HouseholdPushEvents.groceryItemAdded.collect {
            selectedTab = AppMainTab.Grocery
        }
    }

    LaunchedEffect(Unit) {
        HouseholdPushEvents.mealPlanItemAdded.collect {
            selectedTab = AppMainTab.MealPlan
        }
    }

    BackHandler(enabled = navigator.canGoBack) {
        navigator.navigateBack()
    }

    when (val overlayRoute = route) {
        is AppRoute.HouseholdMembers -> {
            val routeHousehold = overlayRoute.household
            val liveHousehold = when {
                routeHousehold != null && nutritionContext?.id == routeHousehold.id -> nutritionContext
                else -> routeHousehold
            } ?: nutritionContext
            HouseholdMembersFlow(
                household = liveHousehold,
                onBack = navigator::navigateBack,
                onHouseholdReady = { household ->
                    navigator.replaceCurrent(AppRoute.HouseholdMembers(household = household))
                },
            )
            return
        }

        is AppRoute.Nutrition -> {
            NutritionFlow(
                household = overlayRoute.household ?: resolvedHousehold,
                section = overlayRoute.section,
                initialAiMode = overlayRoute.initialAiMode,
                onBack = navigator::navigateBack,
                onOpenSection = { section, initialAiMode ->
                    navigator.navigateTo(
                        AppRoute.Nutrition(
                            household = overlayRoute.household ?: resolvedHousehold,
                            section = section,
                            initialAiMode = initialAiMode,
                        ),
                    )
                },
                onHouseholdSelected = { household ->
                    navigator.replaceCurrent(
                        AppRoute.Nutrition(
                            household = household,
                            section = NutritionSection.Hub,
                        ),
                    )
                },
            )
            return
        }

        AppRoute.Home,
        AppRoute.Onboarding,
        AppRoute.HouseholdSetup,
        is AppRoute.Dashboard,
        -> Unit
    }

    val showBottomBar = when (selectedTab) {
        AppMainTab.Home -> homePhase is HomePhase.Welcome
        else -> true
    }

    val postCreateFocus by homeScreenModel.postCreateFocus.collectAsState()
    LaunchedEffect(postCreateFocus) {
        when (postCreateFocus) {
            PostCreateFocusTarget.Grocery -> {
                selectedTab = AppMainTab.Grocery
                homeScreenModel.consumePostCreateFocus()
            }
            null -> Unit
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        MainTabShell(
            selectedTab = selectedTab,
            onTabSelected = { tab ->
                // Absorb tab switches during the tour — Next/Done is the only exit path
                // (plus Skip). Prevents leaving mid-walkthrough without completing once.
                if (!isTourActive) {
                    selectedTab = tab
                }
            },
            showBottomBar = showBottomBar,
            modifier = Modifier.fillMaxSize(),
        ) { contentModifier ->
            when (selectedTab) {
                AppMainTab.Home -> HomeScreen(
                    onOpenMealPlan = { selectedTab = AppMainTab.MealPlan },
                    onOpenGrocery = { selectedTab = AppMainTab.Grocery },
                    onOpenHouseholdMembers = {
                        navigator.navigateTo(AppRoute.HouseholdMembers(household = resolvedHousehold))
                    },
                    embeddedInMainTabs = showBottomBar,
                    modifier = contentModifier,
                )

                AppMainTab.MealPlan -> NutritionFlow(
                    household = resolvedHousehold,
                    section = NutritionSection.MealPlan,
                    onBack = { selectedTab = AppMainTab.Home },
                    onOpenSection = { section, initialAiMode ->
                        navigator.navigateTo(
                            AppRoute.Nutrition(
                                household = resolvedHousehold,
                                section = section,
                                initialAiMode = initialAiMode,
                            ),
                        )
                    },
                    onHouseholdSelected = { nutritionHousehold = it },
                    embeddedInTabs = true,
                    modifier = contentModifier,
                )

                AppMainTab.Grocery -> NutritionFlow(
                    household = resolvedHousehold,
                    section = NutritionSection.Grocery,
                    onBack = { selectedTab = AppMainTab.Home },
                    onOpenSection = { _, _ -> },
                    onHouseholdSelected = { nutritionHousehold = it },
                    embeddedInTabs = true,
                    modifier = contentModifier,
                )
            }
        }

        // Product tour spotlight overlay — renders above the tab shell and all screens.
        SpotlightTourOverlay(screenModel = tourScreenModel)
    }
}
