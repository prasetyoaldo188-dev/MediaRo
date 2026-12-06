package id.my.mediaro.util

import java.util.Locale

object ByteSizeFormatter {

    fun format(bytes: Long): String = when {
        bytes >= GIBIBYTE -> String.format(Locale.ROOT, "%.1f GB", bytes / GIBIBYTE.toDouble())
        bytes >= MEBIBYTE -> String.format(Locale.ROOT, "%.1f MB", bytes / MEBIBYTE.toDouble())
        bytes >= KIBIBYTE -> String.format(Locale.ROOT, "%.0f KB", bytes / KIBIBYTE.toDouble())
        else -> "$bytes B"
    }

    private const val KIBIBYTE = 1_024L
    private const val MEBIBYTE = 1_048_576L
    private const val GIBIBYTE = 1_073_741_824L
}
