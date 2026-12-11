package app.mymultiverse.ammo.domain.platform

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InAppUpdatePolicyTest {
    @Test
    fun playBuildsCheckPlayForUpdates() {
        assertTrue(usesPlayInAppUpdate(ReleaseChannel.Beta, isDebuggable = false))
        assertTrue(usesPlayInAppUpdate(ReleaseChannel.Production, isDebuggable = false))
    }

    @Test
    fun firebaseAndDebugBuildsLeaveUpdatesToFirebase() {
        assertFalse(usesPlayInAppUpdate(ReleaseChannel.Alpha, isDebuggable = false))
        assertFalse(usesPlayInAppUpdate(ReleaseChannel.Alpha, isDebuggable = true))
        assertFalse(usesPlayInAppUpdate(ReleaseChannel.Production, isDebuggable = true))
    }
}
