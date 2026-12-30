package com.otusfoss.calendar.feature.invitations

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.presentation.InviteSources
import com.otusfoss.calendar.feature.invitations.presentation.screens.InvitePeopleScreen
import com.otusfoss.calendar.sample.FakeAvailabilitySource
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakePeopleSearch
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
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

/** Nina has the day to herself, and Eli something in the second half of the walkthrough. */
internal val eliIsBusy: Map<Person, Availability> =
    mapOf(
        SamplePeople.nina to Availability.Known(emptyList()),
        SamplePeople.eli to
            Availability.Known(
                listOf(EventTime(LocalDateTime(2026, 10, 14, 11, 30), LocalDateTime(2026, 10, 14, 12, 0))),
            ),
    )

/** The sample walkthrough, with [invited] already on it. */
internal fun walkthroughWith(invited: List<Person>): FakeEventRepository {
    val meeting = SampleEvents.walkthrough
    val details = EventDetails(meeting, people = invited.map { Attendee(it) })
    return FakeEventRepository(listOf(meeting), mapOf(meeting.key to details))
}

/** The invite page of the sample walkthrough, which is among [events], over fake sources. */
internal fun invitePage(
    changes: ChangeToasts,
    events: FakeEventRepository = walkthroughWith(emptyList()),
): @Composable () -> Unit {
    val sources = InviteSources(events, FakePeopleSearch(), FakeAvailabilitySource(), changes)
    val clock = DeviceClock(morning) { TimeZone.UTC }
    return { InvitePeopleScreen(SampleEvents.walkthrough.key, sources, onBack = {}, clock) }
}
