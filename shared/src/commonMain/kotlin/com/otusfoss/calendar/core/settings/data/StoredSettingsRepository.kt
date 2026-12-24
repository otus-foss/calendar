package com.otusfoss.calendar.core.settings.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.settings.domain.CalendarSettings
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.settings.domain.SettingsRepository
import com.otusfoss.calendar.core.storage.decodedOrNull
import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.core.storage.StringMapStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlin.time.Duration

/** The settings of this device, kept in [store]. A value that does not read counts as not set. */
class StoredSettingsRepository(
    private val store: StringMapStore,
) : SettingsRepository {
    private val state = MutableStateFlow(store.read().toSettings())
    override val settings: StateFlow<CalendarSettings> = state.asStateFlow()

    override fun change(edit: (CalendarSettings) -> CalendarSettings) {
        store.write(state.updateAndGet(edit).toValues())
    }
}

private fun Map<String, String>.toSettings(): CalendarSettings {
    val defaults = CalendarSettings()
    return CalendarSettings(
        view = ScheduleView.entries.firstOrNull { it.name == get(VIEW) } ?: defaults.view,
        defaultCalendar = get(DEFAULT_CALENDAR)?.decodedOrNull(SavedCalendar.serializer())?.key,
        reminder =
            when (val saved = get(REMINDER)) {
                null -> defaults.reminder
                NONE -> null
                else -> Duration.parseIsoStringOrNull(saved) ?: defaults.reminder
            },
        showsDeclined = get(SHOWS_DECLINED)?.toBooleanStrictOrNull() ?: defaults.showsDeclined,
        earlierDefaults = get(EARLIER_DEFAULTS)?.decodedOrNull(SavedCalendars).orEmpty().map { it?.key },
    )
}

private fun CalendarSettings.toValues(): Map<String, String> =
    buildMap {
        put(VIEW, view.name)
        put(REMINDER, reminder?.toIsoString() ?: NONE)
        put(SHOWS_DECLINED, showsDeclined.toString())
        defaultCalendar?.let { put(DEFAULT_CALENDAR, JmapJson.encodeToString(SavedCalendar.serializer(), it.saved())) }
        if (earlierDefaults.isNotEmpty()) {
            put(EARLIER_DEFAULTS, JmapJson.encodeToString(SavedCalendars, earlierDefaults.map { it?.saved() }))
        }
    }

/** A [CalendarKey] as it is written down. */
@Serializable
private class SavedCalendar(
    val loginId: String,
    val accountId: String,
    val calendarId: String,
) {
    val key: CalendarKey get() = CalendarKey(AccountKey(loginId, accountId), calendarId)
}

private fun CalendarKey.saved() = SavedCalendar(account.loginId, account.accountId, id)

private val SavedCalendars = ListSerializer(SavedCalendar.serializer().nullable)

private const val VIEW = "view"
private const val DEFAULT_CALENDAR = "defaultCalendar"
private const val REMINDER = "reminder"
private const val SHOWS_DECLINED = "showsDeclined"
private const val EARLIER_DEFAULTS = "earlierDefaults"
private const val NONE = "none"
