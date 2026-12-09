package id.my.mediaro.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi

object AnrExitReporter {
    fun reportIfNeeded(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val appContext = context.applicationContext
        Thread(
            {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching { reportBlocking(appContext) }
                }
            },
            "mediaro-anr-report",
        ).apply { isDaemon = true }.start()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun reportBlocking(context: Context) {
        val activityManager = context.getSystemService(ActivityManager::class.java) ?: return
        val exit = activityManager
            .getHistoricalProcessExitReasons(context.packageName, 0, 1)
            .firstOrNull()
            ?: return
        if (exit.reason != ApplicationExitInfo.REASON_ANR) return
        val trace = exit.traceInputStream
            ?.bufferedReader()
            ?.use { it.readText().take(MAX_ANR_TRACE_CHARS) }
        val summary = formatMainThreadTopFrame(trace) ?: return
        CrashHandler.writeAnrSummary(context, summary)
    }

    private const val MAX_ANR_TRACE_CHARS = 64_000
}

internal fun formatMainThreadTopFrame(trace: String?): String? {
    if (trace.isNullOrBlank()) return null
    var inMainThread = false
    for (rawLine in trace.lineSequence()) {
        val line = rawLine.trim()
        if (!inMainThread) {
            if (line.startsWith("\"main\"")) inMainThread = true
            continue
        }
        if (line.startsWith("\"")) return null
        if (line.startsWith("at ")) {
            return URL_PATTERN.replace(line, "<url>").take(MAX_SUMMARY_CHARS)
        }
    }
    return null
}

private val URL_PATTERN = Regex("""[a-zA-Z][a-zA-Z0-9+.-]*://[^\s)]+""")
private const val MAX_SUMMARY_CHARS = 240
