package com.otusfoss.calendar.app

import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.cache.InMemoryCalendarCache
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore

/** What Calendar keeps on this device; what a platform does not pass stays in memory. */
class CalendarDeviceStores(
    /**
     * Opens the sealed store of a name, such as the changes waiting for the server. With `commit`, a
     * write is on disk when it returns.
     */
    internal val sealed: (name: String, commit: Boolean) -> StringMapStore = { _, _ -> InMemoryStringMapStore() },
    internal val settings: StringMapStore = InMemoryStringMapStore(),
    internal val cache: CalendarCache = InMemoryCalendarCache(),
)
