package com.otusfoss.calendar

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.app.FirstRun
import com.otusfoss.calendar.app.LocalAllowNotifications
import com.otusfoss.calendar.app.SharedSettings
import com.otusfoss.core.designsystem.theme.colors.systemTheme
import com.otusfoss.core.settings.presentation.AnimationSettingsState
import com.otusfoss.core.settings.presentation.DateFormatSettingsState
import com.otusfoss.core.settings.presentation.FontSettingsState
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val services = (application as OtusCalendarApplication).services
        if (savedInstanceState == null) askForNotifications(services)
        // A change of wallpaper or of light and dark mode recreates the activity, which reads them again.
        val theme = ThemeSettingsState(themeChoice(), systemTheme())
        // Until Compose draws, the window shows the theme's color.
        window.setBackgroundDrawable(
            theme.palette.bgDark
                .toArgb()
                .toDrawable(),
        )
        val settings =
            SharedSettings(
                DateFormatSettingsState(dateFormatChoice()),
                theme,
                AnimationSettingsState(animationChoice()),
                FontSettingsState(fontChoice()),
            )
        val firstRun = FirstRun(firstRunChoice())
        setContent {
            // System bar icons stay readable on the theme's page color.
            val light = theme.palette.isLight
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            CompositionLocalProvider(LocalAllowNotifications provides notificationRequest()) {
                App(settings, services, firstRun)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as OtusCalendarApplication).services.visibility.show()
    }

    override fun onStop() {
        super.onStop()
        (application as OtusCalendarApplication).services.visibility.hide()
    }

    /** Asks for permission to show reminders; null where there is nothing to ask. */
    private fun notificationRequest(): (() -> Unit)? {
        val needed =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        return if (needed) ({ notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) else null
    }

    /** Asks once per launch, and only when an account is saved, so there are events to remind of. */
    private fun askForNotifications(services: CalendarServices) {
        val ask = notificationRequest() ?: return
        lifecycleScope.launch {
            if (withContext(Dispatchers.IO) { services.hasAccounts() }) ask()
        }
    }
}
