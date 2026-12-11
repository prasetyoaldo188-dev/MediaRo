package id.my.mediaro.ui.player

import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.ui.theme.MediaRoTheme

class PlayerActivity : ComponentActivity() {

    private val controllerState = mutableStateOf<MediaController?>(null)
    private val isInPipState = mutableStateOf(false)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        applyImmersiveMode()

        val sessionToken = SessionToken(
            this,
            ComponentName(this, PlaybackService::class.java),
        )
        val future = MediaController.Builder(this, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull()
                if (controller == null) {
                    finish()
                    return@addListener
                }
                mediaController = controller
                controllerState.value = controller
                if (applyIntentMedia(controller)) {
                    controller.prepare()
                    controller.play()
                }
            },
            ContextCompat.getMainExecutor(this),
        )

        setContent {
            MediaRoTheme(themeMode = ThemeMode.DARK) {
                val controller = controllerState.value
                if (controller == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    PlayerScreen(
                        controller = controller,
                        isInPip = isInPipState.value,
                        onClose = { finish() },
                        onEnterPip = ::enterPip,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val controller = mediaController ?: return
        if (applyIntentMedia(controller)) {
            controller.prepare()
            controller.play()
        }
    }

    private fun applyIntentMedia(controller: MediaController): Boolean {
        val url = intent.getStringExtra(EXTRA_URL)?.takeIf { it.isNotBlank() } ?: return false
        val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .build()
        val item = MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(metadata)
            .build()
        controller.setMediaItem(item)
        return true
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val videoSize = mediaController?.videoSize
        val ratio = if (videoSize != null && videoSize.width > 0 && videoSize.height > 0) {
            Rational(videoSize.width, videoSize.height)
        } else {
            Rational(16, 9)
        }
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState.value = isInPictureInPictureMode
        applyImmersiveMode()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (mediaController?.isPlaying == true && !isInPipState.value) {
            enterPip()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveMode()
    }

    private fun applyImmersiveMode() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (isInPipState.value) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        controllerState.value = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URL = "mediaro.extra.player.url"
        private const val EXTRA_TITLE = "mediaro.extra.player.title"

        fun createIntent(
            context: Context,
            url: String,
            title: String?,
        ): Intent = Intent(context, PlayerActivity::class.java).apply {
            putExtra(EXTRA_URL, url)
            if (!title.isNullOrBlank()) putExtra(EXTRA_TITLE, title)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
    }
}
