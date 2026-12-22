package com.otusfoss.calendar.feature.event.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.domain.hasGuests
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.sync.presentation.Refusal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.time.Duration

/**
 * One occurrence as its page shows it, with what else happens at its time. A change to the rule or
 * the reminder saves at once. [changes] runs the save, so it finishes when the page is gone.
 */
class EventState(
    val key: OccurrenceKey,
    private val events: EventRepository,
    calendars: CalendarRepository,
    scope: CoroutineScope,
    private val changes: ChangeToasts,
) {
    /** The occurrence as last seen, which stays while its page leaves after it is gone. */
    var details: EventDetails? by mutableStateOf(null)
        private set

    /** Whether the event is there; null until the repository has said. */
    var present: Boolean? by mutableStateOf(null)
        private set

    /** What else keeps the user busy during the event. */
    var clashes: List<Occurrence> by mutableStateOf(emptyList())
        private set

    /** A change to a series that waits to hear which of its events it is for. */
    var asking: EventDraft? by mutableStateOf(null)
        private set

    /** Whether the change that waits may split the series: not for a reminder while others are invited. */
    val askingFollowing: Boolean
        get() = details?.let { shown -> !shown.hasGuests || asking?.repeat != shown.repeat } ?: true

    private var accounts by mutableStateOf(calendars.accounts.value)

    /** The calendar the event is in; null until it is known. */
    val calendar: UserCalendar?
        get() = accounts.orEmpty().find(details?.occurrence?.calendar)

    /** The calendar of another event at this time. */
    fun calendarOf(event: Occurrence): UserCalendar? = accounts.orEmpty().find(event.calendar)

    init {
        scope.launch { calendars.accounts.collect { accounts = it } }
        scope.launch {
            events.event(key).collectLatest { found ->
                present = found != null
                if (found == null) return@collectLatest
                details = found
                // The page can have followed its event to a new series, so its own event is the one found.
                events.clashes(found.occurrence.time, found.occurrence.key.event).collect { clashes = it }
            }
        }
    }

    fun setRepeat(repeat: Repeat) = change { copy(repeat = repeat) }

    fun setReminders(reminders: List<Duration>) = change { copy(reminders = reminders) }

    /** Saves [draft], the change that waited, for [scope]. */
    fun pickScope(
        draft: EventDraft,
        scope: SeriesScope,
    ) = save(draft, scope)

    /** Drops the change that waited. */
    fun dismissScope() {
        asking = null
    }

    /** Saves at once, or first asks which events of a series it is for. */
    private fun change(edit: EventDraft.() -> EventDraft) {
        val shown = details ?: return
        val before = shown.toDraft()
        val draft = before.edit()
        when {
            draft == before -> return

            // Someone else's series is never split: the reminder goes on all of it.
            shown.occurrence.repeats && shown.occurrence.access.edit -> asking = draft

            else -> save(draft, SeriesScope.All)
        }
    }

    private fun save(
        draft: EventDraft,
        scope: SeriesScope,
    ) = changes.submit(Refusal.SaveEvent) { events.save(draft, scope) }
}

/** The event as the form would have it, to change one of its values. */
internal fun EventDetails.toDraft(): EventDraft =
    EventDraft(
        key = occurrence.key,
        calendar = occurrence.calendar,
        title = occurrence.title,
        time = occurrence.time,
        place = occurrence.place.orEmpty(),
        repeat = repeat,
        reminders = reminders,
        people = people.filterNot { it.me || it.organizer }.map { it.person },
    )
