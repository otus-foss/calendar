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
import com.otusfoss.calendar.core.events.domain.readOccurrence
import com.otusfoss.calendar.core.events.domain.saved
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
    /** What [saved] gave before the screen was rebuilt. */
    restored: List<String> = emptyList(),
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
    var asking: AskedChange? by mutableStateOf(AskedChange.decoded(restored))
        private set

    /** Whether the change that waits may split the series: not for a reminder while others are invited. */
    val askingFollowing: Boolean
        get() {
            val shown = details ?: return true
            return !shown.hasGuests || asking?.on(shown)?.repeat != shown.repeat
        }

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

    fun setRepeat(repeat: Repeat) = change(repeat = repeat)

    fun setReminders(reminders: List<Duration>) = change(reminders = reminders)

    /** The change that waits as text, empty while none does. */
    fun saved(): List<String> = asking?.encoded().orEmpty()

    /** Saves [change], which waited, for [scope]. It goes over the event as it is by now. */
    fun pickScope(
        change: AskedChange,
        scope: SeriesScope,
    ) {
        details?.let { save(change.on(it), scope) }
    }

    /** Drops the change that waited. */
    fun dismissScope() {
        asking = null
    }

    /** Saves at once, or first asks which events of a series it is for. */
    private fun change(
        repeat: Repeat? = null,
        reminders: List<Duration>? = null,
    ) {
        val shown = details ?: return
        val picked = AskedChange(shown.occurrence.key, repeat, reminders)
        val draft = picked.on(shown)
        when {
            draft == shown.toDraft() -> return

            // Someone else's series is never split: the reminder goes on all of it.
            shown.occurrence.repeats && shown.occurrence.access.edit -> asking = picked

            else -> save(draft, SeriesScope.All)
        }
    }

    private fun save(
        draft: EventDraft,
        scope: SeriesScope,
    ) = changes.submit(Refusal.SaveEvent) { events.save(draft, scope) }
}

/**
 * A picked [repeat] or [reminders] of the occurrence at [key], kept without the event's other values:
 * another device can change those, such as take a guest off, before the user says which events it is
 * for.
 */
class AskedChange(
    private val key: OccurrenceKey,
    private val repeat: Repeat? = null,
    private val reminders: List<Duration>? = null,
) {
    /** The change made to the event as it is [shown]. */
    internal fun on(shown: EventDetails): EventDraft {
        val before = shown.toDraft()
        return before.copy(key = key, repeat = repeat ?: before.repeat, reminders = reminders ?: before.reminders)
    }

    /** As text, which survives the screen turning and the process ending. */
    internal fun encoded(): List<String> =
        key.saved() + (repeat?.encoded() ?: REMINDERS) + reminders?.encoded().orEmpty()

    internal companion object {
        /** What [encoded] wrote; null for the empty list of a page that asks nothing. */
        fun decoded(lines: List<String>): AskedChange? {
            if (lines.isEmpty()) return null
            val text = lines.iterator()
            val key = text.readOccurrence()
            val repeat = text.next()
            val reminders = text.next()
            return if (repeat == REMINDERS) {
                AskedChange(key, reminders = decodedReminders(reminders))
            } else {
                AskedChange(key, decodedRepeat(repeat))
            }
        }
    }
}

/** What stands in the rule's place where the reminders are what was picked. */
private const val REMINDERS = "reminders"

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
