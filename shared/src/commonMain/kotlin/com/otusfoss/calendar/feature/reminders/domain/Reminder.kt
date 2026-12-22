package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlin.time.Duration
import kotlin.time.Instant

/** One reminder of an event, which shows from [at] until the event is over. */
data class Reminder(
    /** The event it shows and opens. Of an event in several accounts, one of the copies. */
    val occurrence: Occurrence,
    /** How long before the start it reminds, as the event has it. */
    val before: Duration,
    val at: Instant,
    /** When the event is over and the reminder goes. */
    val ends: Instant,
    /** The keys of the same event in other accounts, which remind through this one. */
    val copies: List<OccurrenceKey> = emptyList(),
) {
    val keys: List<OccurrenceKey> get() = listOf(occurrence.key) + copies

    /** What it says of the event. Copies of one event say the same in whichever account they are. */
    val content: ReminderContent
        get() = ReminderContent(occurrence.title.trim(), occurrence.time, occurrence.place.orEmpty().trim())
}

data class ReminderContent(
    val title: String,
    val time: EventTime,
    val place: String,
)
