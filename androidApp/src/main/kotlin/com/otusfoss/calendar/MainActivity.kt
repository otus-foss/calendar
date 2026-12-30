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
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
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
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { reportNotifications() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        (application as OtusCalendarApplication).calendarFiles.attach(this)
        (application as OtusCalendarApplication).calendarSaver.attach(this)
        val services = (application as OtusCalendarApplication).services
        askWhenReminderSaved(services)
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
            // A turn resets the icons to the phone's light or dark mode, so set them again after one.
            key(LocalConfiguration.current) {
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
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

    override fun onResume() {
        super.onResume()
        // The user may come back from the system's settings, where notifications are turned on and off.
        reportNotifications()
    }

    override fun onStop() {
        super.onStop()
        val services = (application as OtusCalendarApplication).services
        services.visibility.hide()
        if (!isChangingConfigurations) SendChangesWorker.leaving(this, services.changesWait)
    }

    /** Tells the app whether reminders can show, and shows those that are due now that they can. */
    private fun reportNotifications() {
        val app = application as OtusCalendarApplication
        app.services.notifications.report(app.reminderNotifications.allowed)
        app.services.reminders?.let { app.services.work.launch { it.check() } }
    }

    /** Asks for permission to show reminders; null where there is nothing to ask. */
    private fun notificationRequest(): (() -> Unit)? {
        val needed =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        return if (needed) ({ notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) else null
    }

    /** Besides the first run, asks once: when the user first saves an event with a reminder. */
    private fun askWhenReminderSaved(services: CalendarServices) {
        lifecycleScope.launch {
            services.notifications.wanted.filter { it }.collect {
                services.notifications.asked()
                val asked = reminderAskChoice()
                val ask = notificationRequest()
                if (ask != null && asked.read() == null) {
                    asked.write("true")
                    ask()
                }
            }
        }
    }
}
