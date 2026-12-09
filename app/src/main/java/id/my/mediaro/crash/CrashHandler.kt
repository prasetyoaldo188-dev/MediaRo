package id.my.mediaro.crash

import android.content.Context
import android.content.Intent
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Last-resort handler. The friendly screen lives in a separate process so the main
 * process can still be terminated without taking the recovery UI down with it.
 */
object CrashHandler {
    const val EXTRA_LOG_PATH = "mediaro.extra.crash_log_path"
    const val EXTRA_SUMMARY = "mediaro.extra.crash_summary"
    private const val MAX_LOG_CHARS = 64_000
    private const val ANR_LOG_FILE_NAME = "last-anr.txt"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val launched = runCatching {
                val logFile = writeLog(appContext, thread, throwable)
                launchCrashScreen(appContext, logFile, throwable)
                true
            }.getOrDefault(false)
            if (launched) {
                Process.killProcess(Process.myPid())
                @Suppress("DEPRECATION")
                System.exit(10)
            } else {
                previous?.uncaughtException(thread, throwable)
                    ?: run {
                        Process.killProcess(Process.myPid())
                        @Suppress("DEPRECATION")
                        System.exit(10)
                    }
            }
        }
    }

    fun readLog(path: String?): String? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            File(path).takeIf { it.isFile }?.readText()?.take(MAX_LOG_CHARS)
        }.getOrNull()
    }

    fun writeAnrSummary(context: Context, summary: String) {
        val directory = File(context.filesDir, "crash").apply { mkdirs() }
        val report = buildString {
            appendLine("MediaRo ANR report")
            appendLine("main=$summary")
        }
        File(directory, ANR_LOG_FILE_NAME).writeText(report.take(MAX_LOG_CHARS))
    }

    private fun writeLog(context: Context, thread: Thread, throwable: Throwable): File {
        val directory = File(context.filesDir, "crash").apply { mkdirs() }
        val file = File(directory, "last-crash.txt")
        val writer = StringWriter()
        PrintWriter(writer).use { printer ->
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
                .format(Date())
            printer.println("MediaRo crash report")
            printer.println("time=$timestamp")
            printer.println("thread=${thread.name}")
            printer.println("device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
            printer.println("android=${android.os.Build.VERSION.RELEASE} (${android.os.Build.VERSION.SDK_INT})")
            printer.println()
            throwable.printStackTrace(printer)
        }
        file.writeText(writer.toString().take(MAX_LOG_CHARS))
        return file
    }

    private fun launchCrashScreen(context: Context, logFile: File, throwable: Throwable) {
        val summary = throwable.message
            ?.takeIf { it.isNotBlank() }
            ?: throwable::class.java.simpleName
        val intent = Intent(context, CrashActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
            )
            putExtra(EXTRA_LOG_PATH, logFile.absolutePath)
            putExtra(EXTRA_SUMMARY, summary.take(240))
        }
        context.startActivity(intent)
    }
}
