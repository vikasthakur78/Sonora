package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppPreferencesRepository
import com.example.model.SonoraSettings
import com.example.ui.AppNavigation
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SonoraTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val pendingAudioUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val preferencesRepository = remember { AppPreferencesRepository(applicationContext) }
            val themeMode by preferencesRepository.themeMode.collectAsStateWithLifecycle(
                initialValue = AppThemeMode.DARK
            )
            val settings by preferencesRepository.settings.collectAsStateWithLifecycle(
                initialValue = SonoraSettings()
            )
            val incomingAudioUri by pendingAudioUri.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDark = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemDark
            }

            var appliedDarkBars by remember { mutableStateOf(true) }
            LaunchedEffect(useDark) {
                if (useDark != appliedDarkBars) {
                    appliedDarkBars = useDark
                    val style = if (useDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                    enableEdgeToEdge(
                        statusBarStyle = style,
                        navigationBarStyle = style
                    )
                }
            }

            var appliedFullScreen by remember { mutableStateOf(false) }
            LaunchedEffect(settings.fullScreenMode) {
                if (settings.fullScreenMode != appliedFullScreen) {
                    appliedFullScreen = settings.fullScreenMode
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    if (settings.fullScreenMode) {
                        controller.systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }

            SonoraTheme(
                themeMode = themeMode,
                glassStyle = settings.glassStyle,
                fontStyle = settings.appFontStyle,
                hapticsEnabled = settings.hapticsEnabled,
                reduceMotion = settings.reduceMotion,
                artistAndAlbumArtEnabled = settings.artistAndAlbumArtEnabled
            ) {
                AppNavigation(
                    preferencesRepository = preferencesRepository,
                    incomingAudioUri = incomingAudioUri,
                    onConsumeIncomingAudioUri = { pendingAudioUri.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val dataUri = intent.data
            if (dataUri != null) {
                pendingAudioUri.value = dataUri
            }
        }
    }
}
