package com.otusfoss.calendar.core.settings.domain

import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.flow.filterNotNull

/**
 * Picks the default calendar: on this device, and on its server as its account's default. Until the
 * server answers, the choices before a pick are kept, so a refusal, also one that comes long after,
 * leads back to the last one the server confirmed. [follow] hears of those late answers.
 */
class DefaultCalendarPick(
    private val settings: SettingsRepository,
    private val calendars: CalendarRepository,
) {
    /** The pick seen waiting for its server, in this run or before the app started. */
    private var waiting: CalendarKey? =
        settings.settings.value.run { defaultCalendar.takeIf { earlierDefaults.isNotEmpty() } }

    /** Shows [calendar] as the default at once. The returned call sends it to its server. */
    fun pick(calendar: CalendarKey): suspend () -> ChangeResult {
        waiting = null
        settings.change {
            it.copy(defaultCalendar = calendar, earlierDefaults = it.earlierDefaults + it.defaultCalendar)
        }
        return { send(calendar) }
    }

    /** Watches the calendars for the answer to a pick that waits. Runs until canceled. */
    suspend fun follow() = calendars.accounts.filterNotNull().collect(::judge)

    private suspend fun send(calendar: CalendarKey): ChangeResult {
        val result = calendars.makeDefault(calendar)
        val accounts = calendars.accounts.value.orEmpty()
        settings.change { it.answered(calendar, result, accounts) }
        val current = settings.settings.value.defaultCalendar
        // Taking a pick back can lead to an earlier one, whose answer still is to come.
        if ((current == calendar && result == ChangeResult.Waiting) || accounts.find(current)?.defaultWaits == true) {
            waiting = current
        }
        return result
    }

    private fun takeBack(accounts: List<CalendarAccount>) {
        settings.change { it.takenBack(accounts) }
        val current = settings.settings.value.defaultCalendar
        waiting = current?.takeIf { accounts.find(it)?.defaultWaits == true }
    }

    private fun judge(accounts: List<CalendarAccount>) {
        val current = settings.settings.value
        if (current.earlierDefaults.isEmpty()) return
        val picked = accounts.find(current.defaultCalendar) ?: return
        when {
            picked.defaultWaits -> waiting = picked.key
            picked.accountDefault -> settings.change { it.confirmed() }
            picked.key == waiting -> takeBack(accounts)
        }
    }
}

private fun CalendarSettings.confirmed() = copy(earlierDefaults = emptyList())

/** With what the server said to the pick of [calendar], which may not be the newest one any more. */
private fun CalendarSettings.answered(
    calendar: CalendarKey,
    result: ChangeResult,
    accounts: List<CalendarAccount>,
): CalendarSettings {
    if (earlierDefaults.isEmpty() || result == ChangeResult.Waiting) return this
    val newest = calendar == defaultCalendar
    return when (result) {
        ChangeResult.Refused -> if (newest) takenBack(accounts) else without(calendar)
        else -> if (newest) confirmed() else confirmedUpTo(calendar)
    }
}

/** No later refusal leads back to the turned down [calendar]; the confirmed choice stays. */
private fun CalendarSettings.without(calendar: CalendarKey) =
    copy(earlierDefaults = earlierDefaults.take(1) + (earlierDefaults.drop(1) - calendar))

/** [calendar] is the confirmed choice now, with the picks after it still unanswered. */
private fun CalendarSettings.confirmedUpTo(calendar: CalendarKey) =
    copy(earlierDefaults = earlierDefaults.dropWhile { it != calendar }.ifEmpty { earlierDefaults })

/**
 * Back to the newest earlier pick that is its account's default, else to the last one confirmed. One
 * whose own change still waits is not confirmed yet, so the choices before it stay.
 */
private fun CalendarSettings.takenBack(accounts: List<CalendarAccount>): CalendarSettings {
    if (earlierDefaults.isEmpty()) return this
    val held = earlierDefaults.drop(1).lastOrNull { accounts.find(it)?.accountDefault == true }
    return if (held != null && accounts.find(held)?.defaultWaits == true) {
        copy(defaultCalendar = held, earlierDefaults = earlierDefaults.takeWhile { it != held })
    } else {
        copy(defaultCalendar = held ?: earlierDefaults.first()).confirmed()
    }
}
