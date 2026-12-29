package app.mymultiverse.ammo.data.supabase

import app.mymultiverse.ammo.domain.repository.MinimumVersionSource
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class AppUpdatePolicyRow(@SerialName("min_version") val minVersion: String)

/** Reads the single `app_update_policy` row; any failure means "unknown", never "blocked". */
internal class SupabaseMinimumVersionSource(
    private val client: SupabaseClient,
) : MinimumVersionSource {
    override suspend fun fetchMinimumVersion(): String? = runCatching {
        client.postgrest.from("app_update_policy").select().decodeSingleOrNull<AppUpdatePolicyRow>()?.minVersion
    }.getOrNull()
}

internal class UnconfiguredMinimumVersionSource : MinimumVersionSource {
    override suspend fun fetchMinimumVersion(): String? = null
}
