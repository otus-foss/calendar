package com.otusfoss.calendar

import com.otusfoss.calendar.app.CalendarServices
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
        avatarStore = FileAvatarStore("$caches/avatars-v1"),
        sealedStore = { name -> SealedMapStore(UserDefaultsMap("otus.calendar.$name"), cipher, name) },
    )
}
