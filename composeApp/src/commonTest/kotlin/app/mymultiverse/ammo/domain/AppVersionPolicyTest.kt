package app.mymultiverse.ammo.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppVersionPolicyTest {
    @Test
    fun olderBuildIsBelowMinimum() {
        assertTrue(AppVersionPolicy.isBelowMinimum("1.6.14", "1.6.15"))
        assertTrue(AppVersionPolicy.isBelowMinimum("1.6.14", "1.7.0"))
        assertTrue(AppVersionPolicy.isBelowMinimum("1.9.9", "2.0.0"))
        assertTrue(AppVersionPolicy.isBelowMinimum("1.6.9", "1.6.10"))
    }

    @Test
    fun sameOrNewerBuildIsNotBlocked() {
        assertFalse(AppVersionPolicy.isBelowMinimum("1.6.15", "1.6.15"))
        assertFalse(AppVersionPolicy.isBelowMinimum("1.6.16", "1.6.15"))
        assertFalse(AppVersionPolicy.isBelowMinimum("1.10.0", "1.9.0"))
    }

    @Test
    fun prereleaseSuffixIsIgnored() {
        assertTrue(AppVersionPolicy.isBelowMinimum("1.6.14-alpha.848", "1.6.15"))
        assertFalse(AppVersionPolicy.isBelowMinimum("1.6.15-beta.3", "1.6.15"))
    }

    @Test
    fun unknownOrMalformedNeverBlocks() {
        assertFalse(AppVersionPolicy.isBelowMinimum("1.6.14", null))
        assertFalse(AppVersionPolicy.isBelowMinimum("1.6.14", ""))
        assertFalse(AppVersionPolicy.isBelowMinimum("1.6.14", "abc"))
        assertFalse(AppVersionPolicy.isBelowMinimum("1.6.14", "1.6"))
        assertFalse(AppVersionPolicy.isBelowMinimum("garbage", "1.6.15"))
        assertFalse(AppVersionPolicy.isBelowMinimum("1.6.14", "-1.0.0"))
    }
}
