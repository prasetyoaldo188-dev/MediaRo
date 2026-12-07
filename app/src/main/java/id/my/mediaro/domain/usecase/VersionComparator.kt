package id.my.mediaro.domain.usecase

/**
 * Compares dotted release versions such as `v0.3.1` or `0.3.2`.
 * Non-numeric pre-release suffixes are ignored, so `1.2.0-beta` still compares as `1.2.0`.
 */
object VersionComparator {
    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0

    fun compare(left: String, right: String): Int {
        val leftParts = parse(left)
        val rightParts = parse(right)
        val size = maxOf(leftParts.size, rightParts.size)
        for (index in 0 until size) {
            val difference = leftParts.getOrElse(index) { 0 }
                .compareTo(rightParts.getOrElse(index) { 0 })
            if (difference != 0) return difference
        }
        return 0
    }

    private fun parse(value: String): List<Int> {
        val core = value.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (core.isBlank()) return listOf(0)
        return core.split('.').map { part ->
            part.takeWhile(Char::isDigit).toIntOrNull() ?: 0
        }
    }
}
