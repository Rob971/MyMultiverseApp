package app.mymultiverse.ammo.domain.platform

/**
 * Whether the Google Play In-App Updates flow applies to this build.
 *
 * Alpha builds and debuggable builds come from Firebase App Distribution, which has its
 * own updater; Play only offers updates to builds it installed. Beta and Production
 * builds are Play builds, so they check Play for a newer version on launch.
 */
fun usesPlayInAppUpdate(channel: ReleaseChannel, isDebuggable: Boolean): Boolean =
    !isDebuggable && channel != ReleaseChannel.Alpha
