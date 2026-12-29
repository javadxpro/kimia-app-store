package com.kimia.appstore.catalog

object VersionComparator {
    /** Compares dotted versions, ignoring a leading v and build metadata. */
    fun compare(left: String, right: String): Int {
        val a = normalize(left)
        val b = normalize(right)
        val aParts = a.first.split('.')
        val bParts = b.first.split('.')
        val count = maxOf(aParts.size, bParts.size)
        for (index in 0 until count) {
            val x = aParts.getOrNull(index) ?: "0"
            val y = bParts.getOrNull(index) ?: "0"
            val result = comparePart(x, y)
            if (result != 0) return result
        }
        val aPre = a.second
        val bPre = b.second
        if (aPre == bPre) return 0
        if (aPre.isEmpty()) return 1
        if (bPre.isEmpty()) return -1
        val aIdentifiers = aPre.split('.')
        val bIdentifiers = bPre.split('.')
        for (index in 0 until maxOf(aIdentifiers.size, bIdentifiers.size)) {
            val x = aIdentifiers.getOrNull(index) ?: break
            val y = bIdentifiers.getOrNull(index) ?: return 1
            val result = comparePart(x, y)
            if (result != 0) return result
        }
        return aIdentifiers.size.compareTo(bIdentifiers.size)
    }

    fun isNewer(candidate: String, installed: String): Boolean = compare(candidate, installed) > 0

    private fun normalize(value: String): Pair<String, String> {
        val withoutBuild = value.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        val separator = withoutBuild.indexOf('-')
        return if (separator >= 0) {
            withoutBuild.substring(0, separator) to withoutBuild.substring(separator + 1)
        } else {
            withoutBuild to ""
        }
    }

    private fun comparePart(left: String, right: String): Int {
        val x = left.toBigIntegerOrNull()
        val y = right.toBigIntegerOrNull()
        if (x != null && y != null) return x.compareTo(y)
        if (x != null) return -1
        if (y != null) return 1
        return left.compareTo(right, ignoreCase = true)
    }
}

private fun String.toBigIntegerOrNull() = runCatching { java.math.BigInteger(this) }.getOrNull()
