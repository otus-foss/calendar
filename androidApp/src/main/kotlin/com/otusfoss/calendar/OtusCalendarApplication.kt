package com.otusfoss.calendar

import android.app.Application
import androidx.work.Configuration
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.feature.reminders.domain.ReminderDevice
import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.jmap.login.AndroidLoginStore
import com.otusfoss.core.settings.presentation.DateFormatSettingsState
import com.otusfoss.core.storage.KeystoreTextCipher
import com.otusfoss.core.storage.PreferenceMap
import com.otusfoss.core.storage.SealedMapStore
import kotlinx.coroutines.launch
import java.io.File

/**
 * Owns the process-wide services, so a recreated activity opens no second network client. It also
 * gives WorkManager its configuration, so WorkManager starts on first use instead of at launch.
 * Open so tests can start the app with fakes.
 */
open class OtusCalendarApplication :
    Application(),
    Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    /** Seals the device stores. One per process, so the key is read from the Keystore once. */
    private val storageCipher by lazy { KeystoreTextCipher(this) }

    /** Reads the date format anew for each notification, so it follows the setting. */
    val reminderNotifications by lazy {
        AndroidReminderNotifications(this) { DateFormatter(DateFormatSettingsState(dateFormatChoice()).preference) }
    }

    val services: CalendarServices by lazy { createServices() }

    protected open fun createServices(): CalendarServices =
        CalendarServices(
            AndroidLoginStore(this),
            avatarStore = FileAvatarStore(File(cacheDir, "avatars-v1").absolutePath),
            sealedStore = { name -> SealedMapStore(PreferenceMap(this, "otus_calendar_$name"), storageCipher, name) },
            reminderDevice = ReminderDevice(reminderNotifications, AndroidReminderAlarms(this)),
        )

    override fun onCreate() {
        super.onCreate()
        reminderNotifications.createChannel()
        CalendarSyncWorker.schedule(this)
        // While the process lives, reminders follow every change. Alarms and workers cover the rest.
        services.reminders?.let { services.work.launch { it.follow() } }
    }
}
