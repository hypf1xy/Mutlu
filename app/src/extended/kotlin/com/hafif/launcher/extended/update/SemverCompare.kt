package com.hafif.launcher.extended.update

internal data class Semver(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val prerelease: List<String> = emptyList(),
) : Comparable<Semver> {
    override fun compareTo(other: Semver): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) return 0
        if (prerelease.isEmpty()) return 1
        if (other.prerelease.isEmpty()) return -1
        val count = minOf(prerelease.size, other.prerelease.size)
        for (i in 0 until count) {
            val a = prerelease[i]
            val b = other.prerelease[i]
            if (a == b) continue
            val aNum = a.toLongOrNull()
            val bNum = b.toLongOrNull()
            return when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1
                bNum != null -> 1
                else -> a.compareTo(b)
            }
        }
        return prerelease.size.compareTo(other.prerelease.size)
    }

    companion object {
        fun parse(raw: String): Semver? {
            val trimmed = raw.trim().removePrefix("v").removePrefix("V")
            if (trimmed.isEmpty()) return null
            val withoutBuild = trimmed.substringBefore('+')
            val preSplit = withoutBuild.split('-', limit = 2)
            val coreParts = preSplit[0].split('.')
            if (coreParts.isEmpty() || coreParts.size > 3) return null
            val major = coreParts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val minor = coreParts.getOrNull(1)?.toIntOrNull()?.takeIf { it >= 0 } ?: 0
            val patch = coreParts.getOrNull(2)?.toIntOrNull()?.takeIf { it >= 0 } ?: 0
            val pre = if (preSplit.size == 2 && preSplit[1].isNotEmpty()) {
                preSplit[1].split('.').filter { it.isNotEmpty() }
            } else {
                emptyList()
            }
            return Semver(major, minor, patch, pre)
        }

        fun isNewer(candidateTag: String, currentVersion: String): Boolean {
            val cand = parse(candidateTag) ?: return false
            val curr = parse(currentVersion) ?: return false
            return cand > curr
        }
    }
}
