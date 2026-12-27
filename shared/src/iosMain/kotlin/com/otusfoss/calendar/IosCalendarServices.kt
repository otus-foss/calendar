package com.otusfoss.calendar

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.otusfoss.calendar.app.CalendarDeviceStores
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.core.cache.CalendarDatabase
import com.otusfoss.calendar.core.cache.deviceCalendarCache
import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.jmap.login.IosLoginStore
import com.otusfoss.core.storage.KeychainTextCipher
import com.otusfoss.core.storage.SealedMapStore
import com.otusfoss.core.storage.UserDefaultsMap
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

internal fun iosCalendarServices(): CalendarServices {
    // One per process, so the keys are read from the Keychain once.
    val cipher = KeychainTextCipher()
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String
    return CalendarServices(
        IosLoginStore(),
        filePicker = IosCalendarFiles(),
        fileSaver = IosCalendarSaver(),
        avatarStore = FileAvatarStore("$caches/avatars-v1"),
        stores =
            CalendarDeviceStores(
                // Sealed from the start, so there is nothing to take in and the key can wait for a read.
                sealed = { name, _ ->
                    SealedMapStore(UserDefaultsMap("otus.calendar.$name"), cipher, name, adoptsUnsealed = false)
                },
                settings = UserDefaultsMap("otus.calendar.settings"),
                cache =
                    deviceCalendarCache(
                        NativeSqliteDriver(CalendarDatabase.Schema, "otus_calendar_cache.db"),
                        cipher,
                    ),
            ),
    ).apply {
        // iOS shows no reminders yet, which Settings has to say.
        notifications.report(allowed = false)
    }
}
