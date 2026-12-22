package com.otusfoss.calendar.feature.invitations

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.presentation.InviteSources
import com.otusfoss.calendar.feature.invitations.presentation.screens.InvitePeopleScreen
import com.otusfoss.calendar.sample.FakeAvailabilitySource
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakePeopleSearch
import com.otusfoss.calendar.sample.SampleEvents
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlin.time.Instant

/** The morning of the sample walkthrough, so its day still has free times ahead. */
private val morning =
    object : Clock {
        override fun now(): Instant = LocalDateTime(2026, 10, 14, 8, 0).toInstant(TimeZone.UTC)
    }

/** The invite page of the sample walkthrough over fake sources, with [invited] already on it. */
internal fun invitePage(
    changes: ChangeToasts,
    invited: List<Person> = emptyList(),
): @Composable () -> Unit {
    val meeting = SampleEvents.walkthrough
    val details = EventDetails(meeting, people = invited.map { Attendee(it) })
    val events = FakeEventRepository(listOf(meeting), mapOf(meeting.key to details))
    val sources = InviteSources(events, FakePeopleSearch(), FakeAvailabilitySource(), changes)
    val clock = DeviceClock(morning) { TimeZone.UTC }
    return { InvitePeopleScreen(meeting.key, sources, onBack = {}, clock) }
}
