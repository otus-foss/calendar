package com.otusfoss.calendar

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.otusfoss.calendar.app.CalendarDeviceStores
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.core.cache.CalendarDatabase
import com.otusfoss.calendar.core.cache.deviceCalendarCache
import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.jmap.login.IosLoginStore
import com.otusfoss.core.storage.FileMapStore
import com.otusfoss.core.storage.KeychainTextCipher
import com.otusfoss.core.storage.SealedMapStore
import com.otusfoss.core.storage.privateFolder
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

internal fun iosCalendarServices(): CalendarServices {
    // One per process, so the keys are read from the Keychain once.
    val cipher = KeychainTextCipher()
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String
    // User defaults and the database's own folder go into backups, and both folders here stay out.
    val storeFolder = privateFolder("stores")
    val cacheFolder = privateFolder("cache")
    return CalendarServices(
        IosLoginStore("$storeFolder/logins"),
        filePicker = IosCalendarFiles(),
        fileSaver = IosCalendarSaver(),
        avatarStore = FileAvatarStore("$caches/avatars-v1", cipher),
        stores =
            CalendarDeviceStores(
                // Sealed from the start, so there is nothing to take in and the key can wait for a read.
                sealed = { name, _ ->
                    SealedMapStore(FileMapStore("$storeFolder/$name"), cipher, name, adoptsUnsealed = false)
                },
                settings = FileMapStore("$storeFolder/settings"),
                cache = deviceCalendarCache(cacheDriver(cacheFolder), cipher),
            ),
    ).apply {
        // iOS shows no reminders yet, which Settings has to say.
        notifications.report(allowed = false)
    }
}

private fun cacheDriver(directory: String) =
    NativeSqliteDriver(
        CalendarDatabase.Schema,
        "otus_calendar_cache.db",
        onConfiguration = { config -> config.copy(extendedConfig = config.extendedConfig.copy(basePath = directory)) },
    )
