package app.mymultiverse.ammo.domain

/**
 * Decides whether an installed build is older than the server's minimum version.
 *
 * Both sides are compared as `major.minor.patch`; a prerelease suffix on [current]
 * ("1.6.14-alpha.848") is ignored. Anything malformed returns false, so a bad server value or
 * an odd version name can never lock users out.
 */
object AppVersionPolicy {
    fun isBelowMinimum(current: String, minimum: String?): Boolean {
        val min = parse(minimum ?: return false) ?: return false
        val cur = parse(current) ?: return false
        for (i in 0..2) {
            if (cur[i] != min[i]) return cur[i] < min[i]
        }
        return false
    }

    private fun parse(version: String): List<Int>? {
        val core = version.trim().substringBefore('-').substringBefore('+')
        val parts = core.split('.')
        if (parts.size != 3) return null
        return parts.map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return null }
    }
}
