package app.mymultiverse.ammo.presentation.di

import app.mymultiverse.ammo.data.location.LocationLanguageSuggestionBootstrapper
import app.mymultiverse.ammo.data.observability.AppLogger
import app.mymultiverse.ammo.data.local.nutrition.NutritionSyncOutbox
import app.mymultiverse.ammo.data.remote.nutrition.NutritionRemoteApi
import app.mymultiverse.ammo.data.repository.GreetingRepositoryImpl
import app.mymultiverse.ammo.data.repository.NutritionRepositoryImpl
import app.mymultiverse.ammo.data.manager.SettingsThemeManager
import app.mymultiverse.ammo.data.home.HomeFirstWinChecklistStore
import app.mymultiverse.ammo.data.home.HomeWeekPlanNudgeStore
import app.mymultiverse.ammo.data.nutrition.GroceryGhostPairingDismissStore
import app.mymultiverse.ammo.data.invite.InviteSessionStore
import app.mymultiverse.ammo.data.seasonal.GeminiSeasonalWeekSuggester
import app.mymultiverse.ammo.data.seasonal.SeasonalCatalogRepository
import app.mymultiverse.ammo.data.seasonal.SeasonalCatalogStore
import app.mymultiverse.ammo.data.tour.ProductTourStore
import app.mymultiverse.ammo.domain.nutrition.SeasonalWeekSuggester
import app.mymultiverse.ammo.presentation.screens.tour.ProductTourScreenModel
import app.mymultiverse.ammo.data.repository.SettingsNutritionHouseholdSelectionStore
import app.mymultiverse.ammo.data.manager.SettingsAiAssistantSettings
import app.mymultiverse.ammo.data.manager.SyncedAiAssistantSettings
import app.mymultiverse.ammo.data.supabase.FavoritesDeviceCache
import app.mymultiverse.ammo.data.supabase.SupabaseAiSettingsRepository
import app.mymultiverse.ammo.data.supabase.SupabaseMinimumVersionSource
import app.mymultiverse.ammo.data.supabase.UnconfiguredMinimumVersionSource
import app.mymultiverse.ammo.domain.repository.MinimumVersionSource
import app.mymultiverse.ammo.data.supabase.UnconfiguredAiSettingsRepository
import app.mymultiverse.ammo.data.supabase.SupabaseFavoriteDishesRepository
import app.mymultiverse.ammo.data.supabase.UnconfiguredFavoriteDishesRepository
import app.mymultiverse.ammo.domain.repository.AiSettingsRemoteRepository
import app.mymultiverse.ammo.data.service.AiProxyGeminiRoute
import app.mymultiverse.ammo.data.service.GeminiApiClient
import app.mymultiverse.ammo.data.service.GeminiDishIngredientClient
import app.mymultiverse.ammo.data.service.GeminiRoute
import app.mymultiverse.ammo.data.service.GeminiTextClient
import app.mymultiverse.ammo.data.service.LocalNutritionAiAssistantService
import app.mymultiverse.ammo.data.service.RemoteNutritionAiAssistantService
import app.mymultiverse.ammo.domain.settings.AiAssistantSettings
import app.mymultiverse.ammo.data.supabase.SupabaseAuthRepository
import app.mymultiverse.ammo.data.supabase.SupabaseClientHolder
import app.mymultiverse.ammo.data.supabase.SupabaseSecrets
import app.mymultiverse.ammo.domain.service.GeminiApiException
import io.github.jan.supabase.auth.auth
import app.mymultiverse.ammo.data.supabase.SupabaseHouseholdRepository
import app.mymultiverse.ammo.data.supabase.SupabaseHouseholdCollaborationRepository
import app.mymultiverse.ammo.data.supabase.UnconfiguredAuthRepository
import app.mymultiverse.ammo.data.supabase.UnconfiguredHouseholdRepository
import app.mymultiverse.ammo.data.supabase.UnconfiguredHouseholdCollaborationRepository
import app.mymultiverse.ammo.data.sync.NutritionSessionCoordinatorImpl
import app.mymultiverse.ammo.data.sync.SupabaseNutritionHouseholdRealtimeSync
import app.mymultiverse.ammo.domain.observability.DiagnosticsContext
import app.mymultiverse.ammo.domain.repository.AuthRepository
import app.mymultiverse.ammo.domain.repository.GreetingRepository
import app.mymultiverse.ammo.domain.repository.HouseholdRepository
import app.mymultiverse.ammo.domain.repository.FavoriteDishesRepository
import app.mymultiverse.ammo.domain.repository.NutritionRepository
import app.mymultiverse.ammo.domain.repository.NutritionSessionCoordinator
import app.mymultiverse.ammo.domain.repository.NutritionHouseholdSelectionStore
import app.mymultiverse.ammo.domain.repository.HouseholdCollaborationRepository
import app.mymultiverse.ammo.domain.service.NutritionAiAssistantService
import app.mymultiverse.ammo.domain.location.DeviceRegionService
import app.mymultiverse.ammo.domain.manager.LanguageManager
import app.mymultiverse.ammo.domain.manager.ThemeManager
import app.mymultiverse.ammo.domain.usecase.GetGreetingUseCase
import app.mymultiverse.ammo.presentation.registration.RegistrationData
import app.mymultiverse.ammo.presentation.screens.auth.LoginScreenModel
import app.mymultiverse.ammo.presentation.screens.onboarding.OnboardingScreenModel
import app.mymultiverse.ammo.presentation.screens.householdsetup.HouseholdSetupScreenModel
import app.mymultiverse.ammo.presentation.screens.home.HomeScreenModel
import app.mymultiverse.ammo.presentation.screens.nutrition.NutritionEntryScreenModel
import app.mymultiverse.ammo.presentation.screens.nutrition.NutritionScreenModel
import app.mymultiverse.ammo.presentation.screens.household.HouseholdMembersEntryScreenModel
import app.mymultiverse.ammo.presentation.screens.household.HouseholdMembersScreenModel
import app.mymultiverse.ammo.presentation.screens.invite.JoinHouseholdScreenModel
import app.mymultiverse.ammo.presentation.invite.InviteJoinFlowCoordinator
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

private val observabilityModule = module {
    single { DiagnosticsContext() }
    single { AppLogger(get(), get()) }
}

private val domainModule = module {
    factoryOf(::GetGreetingUseCase)
}

private val dataModule = module {
    single<CoroutineScope> { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    single { SupabaseClientHolder.create(get()) }
    single<AuthRepository> {
        val client = get<SupabaseClientHolder>().client
        if (client != null) {
            SupabaseAuthRepository(client, get())
        } else {
            UnconfiguredAuthRepository()
        }
    }
    single<HouseholdRepository> {
        val client = get<SupabaseClientHolder>().client
        if (client != null) {
            SupabaseHouseholdRepository(client, get())
        } else {
            UnconfiguredHouseholdRepository()
        }
    }
    single<HouseholdCollaborationRepository> {
        val client = get<SupabaseClientHolder>().client
        if (client != null) {
            SupabaseHouseholdCollaborationRepository(client, get())
        } else {
            UnconfiguredHouseholdCollaborationRepository()
        }
    }
    single<NutritionHouseholdSelectionStore> { SettingsNutritionHouseholdSelectionStore(get()) }
    single { InviteSessionStore(get()) }
    single { HomeFirstWinChecklistStore(get()) }
    single { HomeWeekPlanNudgeStore(get()) }
    single { GroceryGhostPairingDismissStore(get()) }
    single { ProductTourStore(get()) }
    single<ThemeManager> { SettingsThemeManager(get()) }
    single<GreetingRepository> { GreetingRepositoryImpl(get()) }
    single<NutritionRepository> { NutritionRepositoryImpl(get()) }
    single { NutritionSyncOutbox(get()) }
    single<NutritionSessionCoordinator> {
        val settings = get<com.russhwolf.settings.Settings>()
        val client = get<SupabaseClientHolder>().client
        NutritionSessionCoordinatorImpl.create(
            settings = settings,
            remoteApi = client?.let { NutritionRemoteApi(it) },
            outbox = get(),
            realtimeSync = client?.let { SupabaseNutritionHouseholdRealtimeSync(it, get()) },
            logger = get(),
            diagnostics = get(),
        )
    }
    single<MinimumVersionSource> {
        val client = get<SupabaseClientHolder>().client
        if (client != null) SupabaseMinimumVersionSource(client)
        else UnconfiguredMinimumVersionSource()
    }
    single<AiSettingsRemoteRepository> {
        val client = get<SupabaseClientHolder>().client
        if (client != null) SupabaseAiSettingsRepository(client)
        else UnconfiguredAiSettingsRepository()
    }
    single<FavoriteDishesRepository> {
        val client = get<SupabaseClientHolder>().client
        if (client != null) {
            SupabaseFavoriteDishesRepository(
                client = client,
                cache = FavoritesDeviceCache(settings = get()),
                authRepository = get(),
                scope = get(),
            )
        } else {
            UnconfiguredFavoriteDishesRepository()
        }
    }
    single<AiAssistantSettings>(createdAtStart = true) {
        SyncedAiAssistantSettings(
            local = SettingsAiAssistantSettings(
                settings = get(),
            ),
            remote = get(),
            authRepository = get(),
            scope = get(),
            appLogger = get(),
        )
    }
    single<GeminiRoute> {
        val supabase = get<SupabaseClientHolder>().client
        if (supabase != null) {
            AiProxyGeminiRoute(SupabaseSecrets.URL, SupabaseSecrets.ANON_KEY) {
                supabase.auth.awaitInitialization()
                supabase.auth.currentAccessTokenOrNull()
            }
        } else {
            GeminiRoute { throw GeminiApiException(GeminiApiException.Reason.AUTH_ERROR) }
        }
    }
    single<SeasonalWeekSuggester> {
        val languageManager = get<LanguageManager>()
        // A 14-meal week takes longer than other AI calls, so only this path waits up to 30 s.
        val seasonalClient = GeminiApiClient(
            route = get(),
            httpClient = HttpClient { install(HttpTimeout) { requestTimeoutMillis = 30_000 } },
        )
        GeminiSeasonalWeekSuggester(
            textClient = seasonalClient,
            catalogs = SeasonalCatalogRepository(seasonalClient, SeasonalCatalogStore(get())),
            regionService = get(),
            favorites = get(),
            currentLanguageCode = { languageManager.currentLanguage.value },
            currentMonth = { Clock.System.todayIn(TimeZone.currentSystemDefault()).monthNumber },
        )
    }
    single<NutritionAiAssistantService> {
        val languageManager = get<LanguageManager>()
        val aiSettings = get<AiAssistantSettings>()
        val local = LocalNutritionAiAssistantService(
            currentLanguageCode = { languageManager.currentLanguage.value },
        )
        val geminiRoute: GeminiRoute = get()
        val geminiApi: GeminiTextClient = GeminiApiClient(route = geminiRoute)
        RemoteNutritionAiAssistantService(
            local = local,
            geminiClient = GeminiDishIngredientClient(route = geminiRoute),
            geminiApi = geminiApi,
            currentLanguageCode = { languageManager.currentLanguage.value },
            aiSettings = aiSettings,
            appLogger = get(),
        )
    }
}

private val presentationModule = module {
    single { RegistrationData() }
    singleOf(::ProductTourScreenModel)
    singleOf(::HomeScreenModel)
    singleOf(::LoginScreenModel)
    singleOf(::OnboardingScreenModel)
    singleOf(::HouseholdSetupScreenModel)
    singleOf(::JoinHouseholdScreenModel)
    singleOf(::InviteJoinFlowCoordinator)
    singleOf(::NutritionEntryScreenModel)
    singleOf(::HouseholdMembersEntryScreenModel)
    singleOf(::HouseholdMembersScreenModel)
    single {
        NutritionScreenModel(
            session = get(),
            householdRepository = get(),
            collaborationRepository = get(),
            aiAssistant = get(),
            favoriteDishesRepository = get(),
            ghostPairingDismissStore = get(),
            logger = get(),
            seasonalWeekSuggester = get(),
        )
    }
}

/** Core modules without platform bindings; used by unit tests with a test platform module. */
internal fun coreKoinModules() = listOf(observabilityModule, domainModule, dataModule, presentationModule)

val appModule = module {
    includes(coreKoinModules())
    includes(platformModule())
    single {
        LocationLanguageSuggestionBootstrapper(
            settings = get(),
            languageManager = get(),
            deviceRegionService = get<DeviceRegionService>(),
            scope = get(),
        )
    }
}
