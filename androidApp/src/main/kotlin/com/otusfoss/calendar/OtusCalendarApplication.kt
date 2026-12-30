package com.otusfoss.calendar

import android.app.Application
import androidx.work.Configuration
import com.otusfoss.calendar.app.CalendarDeviceStores
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.core.cache.deviceCalendarCache
import com.otusfoss.calendar.feature.reminders.domain.ReminderDevice
import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.jmap.login.AndroidLoginStore
import com.otusfoss.core.jmap.login.AppLoginOffers
import com.otusfoss.core.jmap.login.OtusApp
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.deviceStrain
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

    /** Picks and reads the files to import. */
    internal val calendarFiles by lazy { AndroidCalendarFiles(this) }

    /** Saves the calendars the user exports. */
    internal val calendarSaver by lazy { AndroidCalendarSaver(this) }

    internal val logins by lazy { AndroidLoginStore(this) }

    val services: CalendarServices by lazy { createServices() }

    protected open fun createServices(): CalendarServices =
        CalendarServices(
            logins,
            mailLogins = AppLoginOffers(this, OtusApp.Mail),
            avatarStore = FileAvatarStore(File(cacheDir, "avatars-v1").absolutePath),
            stores =
                CalendarDeviceStores(
                    sealed = { name, commit -> SealedMapStore(preferences(name, commit), storageCipher, name) },
                    settings = preferences("settings"),
                    cache = deviceCalendarCache(calendarCacheDriver(this, "otus_calendar_cache.db"), storageCipher),
                ),
            reminderDevice = ReminderDevice(reminderNotifications, AndroidReminderAlarms(this)),
            filePicker = calendarFiles,
            fileSaver = calendarSaver,
            wakeSend = { SendChangesWorker.wake(this) },
        )

    /** The shared preferences file of the device store [name]; each store keeps its own. */
    private fun preferences(
        name: String,
        commit: Boolean = false,
    ) = PreferenceMap(this, "otus_calendar_$name", commit)

    override fun onCreate() {
        super.onCreate()
        reminderNotifications.createChannel()
        CalendarSyncWorker.schedule(this)
        // While the process lives, reminders follow every change. Alarms and workers cover the rest.
        services.reminders?.let { services.work.launch { it.follow() } }
        services.work.launch { CpuScheduler.shared.easedWhile(deviceStrain(this@OtusCalendarApplication)) }
    }
}
