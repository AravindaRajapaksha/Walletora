package com.example.myapplication

import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.walletora.WalletoraApplication
import com.example.myapplication.walletora.domain.model.ThemeMode
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.navigation.WalletoraAppRoot
import com.example.myapplication.walletora.ui.theme.WalletoraTheme

class MainActivity : FragmentActivity() {

    private val viewModel: WalletoraViewModel by viewModels {
        val app = application as WalletoraApplication
        WalletoraViewModel.Factory(app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Hold splash screen until BOTH fingerprint lock state AND persisted DataStore theme preference are loaded
        splashScreen.setKeepOnScreenCondition { !viewModel.uiState.value.isReady }

        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val effectiveDark = when (state.prefs.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }

            LaunchedEffect(effectiveDark) {
                val barStyle = if (effectiveDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                window.isNavigationBarContrastEnforced = false
            }

            LaunchedEffect(
                state.prefs.screenshotProtectionEnabled,
                state.lockState.protectionActive,
            ) {
                if (state.prefs.screenshotProtectionEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                // Hide Recent Apps switcher preview whenever fingerprint protection or screenshot protection is active
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    setRecentsScreenshotEnabled(
                        !state.prefs.screenshotProtectionEnabled && !state.lockState.protectionActive
                    )
                }
            }

            WalletoraTheme(themeMode = state.prefs.themeMode) {
                WalletoraAppRoot(
                    state = state,
                    viewModel = viewModel,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onActivityResumed()
    }
}
