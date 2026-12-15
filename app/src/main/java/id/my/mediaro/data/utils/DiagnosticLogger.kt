package id.my.mediaro.data.utils

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object DiagnosticLogger {
    private const val FILE_NAME = "mediaro_log.txt"
    private const val MAX_READ_CHARS = 200_000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val timestampFormat =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    @Volatile
    private var applicationContext: Context? = null

    fun install(context: Context) {
        applicationContext = context.applicationContext
    }

    fun log(tag: String, message: String) {
        val context = applicationContext ?: return
        val line = "${LocalDateTime.now().format(timestampFormat)} [$tag] $message"
        scope.launch {
            runCatching { file(context).appendText("$line\n") }
        }
    }

    suspend fun read(context: Context): String = withContext(Dispatchers.IO) {
        runCatching {
            val logFile = file(context)
            if (!logFile.exists()) return@runCatching ""
            logFile.readText().takeLast(MAX_READ_CHARS)
        }.getOrDefault("")
    }

    suspend fun clear(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching { file(context).delete() }.getOrDefault(false)
    }

    fun file(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, FILE_NAME)
}
