package app.mymultiverse.ammo.domain.repository

/** Where the app learns the lowest version it may still run (forced-update gate). */
interface MinimumVersionSource {
    /** The server's minimum `major.minor.patch`, or null when unknown (offline, not configured). */
    suspend fun fetchMinimumVersion(): String?
}
