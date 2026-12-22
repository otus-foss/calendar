package com.otusfoss.calendar

import android.app.Application
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.core.avatar.FileAvatarStore
import com.otusfoss.core.jmap.login.AndroidLoginStore
import com.otusfoss.core.storage.KeystoreTextCipher
import com.otusfoss.core.storage.PreferenceMap
import com.otusfoss.core.storage.SealedMapStore
import java.io.File

/** Owns the process-wide services, so a recreated activity opens no second network client. */
class OtusCalendarApplication : Application() {
    /** Seals the device stores. One per process, so the key is read from the Keystore once. */
    private val storageCipher by lazy { KeystoreTextCipher(this) }

    val services: CalendarServices by lazy {
        CalendarServices(
            AndroidLoginStore(this),
            avatarStore = FileAvatarStore(File(cacheDir, "avatars-v1").absolutePath),
            sealedStore = { name -> SealedMapStore(PreferenceMap(this, "otus_calendar_$name"), storageCipher, name) },
        )
    }
}
