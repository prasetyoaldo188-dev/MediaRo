package id.my.mediaro.crash

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.my.mediaro.MainActivity
import id.my.mediaro.R
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTheme

class CrashActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val summary = intent.getStringExtra(CrashHandler.EXTRA_SUMMARY)
        val log = CrashHandler.readLog(intent.getStringExtra(CrashHandler.EXTRA_LOG_PATH))
        setContent {
            MediaRoTheme {
                CrashContent(
                    summary = summary,
                    log = log,
                    onRestart = ::restart,
                    onClose = ::finishAndRemoveTask,
                )
            }
        }
    }

    private fun restart() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finishAndRemoveTask()
    }
}

@Composable
private fun CrashContent(
    summary: String?,
    log: String?,
    onRestart: () -> Unit,
    onClose: () -> Unit,
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(MediaRoSpacing.lg),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    modifier = Modifier.size(76.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
                Text(
                    text = "Ups, terjadi kesalahan",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
                Text(
                    text = "MediaRo menutup sesi ini agar datamu tetap aman. Kamu bisa " +
                        "mengirim laporan atau memulai ulang aplikasi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (!summary.isNullOrBlank()) {
                    Spacer(modifier = Modifier.size(MediaRoSpacing.md))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Text(
                            text = summary,
                            modifier = Modifier.padding(MediaRoSpacing.md),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.size(MediaRoSpacing.xl))
                Button(
                    onClick = onRestart,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Mulai ulang MediaRo")
                }
                Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
                ShareReportButton(log = log)
                TextButton(onClick = onClose) {
                    Text("Tutup")
                }
            }
        }
    }
}

@Composable
private fun ShareReportButton(log: String?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    TextButton(
        onClick = {
            val body = log?.takeIf { it.isNotBlank() } ?: "Tidak ada detail laporan."
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Laporan crash MediaRo")
                putExtra(Intent.EXTRA_TEXT, body)
            }
            runCatching {
                context.startActivity(
                    Intent.createChooser(intent, "Kirim laporan crash").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
                )
            }
        },
    ) {
        Text("Kirim laporan")
    }
}
