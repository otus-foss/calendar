package com.otusfoss.calendar.app

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlinx.datetime.LocalDateTime

/** Every page, including subpages. A page's chevron and the system back gesture lead to its [parent]. */
internal sealed interface CalendarPage {
    /** Null only for the Schedule, which back leaves the app from. */
    val parent: CalendarPage?

    /** How many steps back lead to the Schedule. The direction pages slide follows from it. */
    val depth: Int
        get() = parent?.let { it.depth + 1 } ?: 0

    /** The sidebar destination the page belongs to, which the sidebar marks. */
    val destination: CalendarPage
        get() = parent?.destination ?: this

    /** A page the sidebar leads to. A swipe opens the sidebar on it. */
    sealed interface Destination : CalendarPage {
        override val destination: CalendarPage get() = this
    }

    /** A page without arguments, which saves as its name. */
    sealed interface Fixed : CalendarPage

    /** A page at the end of Settings about Calendar itself, which the about routing draws. */
    sealed interface AboutPage : CalendarPage

    data object Schedule : Fixed, Destination {
        override val parent: CalendarPage? = null
    }

    data object Invitations : Fixed, Destination {
        override val parent = Schedule
    }

    data object Settings : Fixed, Destination {
        override val parent = Schedule
    }

    data object Accounts : Fixed {
        override val parent = Settings
    }

    data object Appearance : Fixed {
        override val parent = Settings
    }

    data object Theme : Fixed {
        override val parent = Appearance
    }

    data object Calendars : Fixed {
        override val parent = Settings
    }

    data object Changelog : Fixed, AboutPage {
        override val parent = Settings
    }

    data object Contributors : Fixed, AboutPage {
        override val parent = Settings
    }

    data object License : Fixed, AboutPage {
        override val parent = Settings
    }

    data object OtherSoftware : Fixed, AboutPage {
        override val parent = License
    }

    /** The license of the software called [name], one of those Calendar contains. */
    data class SoftwareLicense(
        val name: String,
    ) : AboutPage {
        override val parent: CalendarPage get() = OtherSoftware
    }

    /** One calendar's name, color, and visibility. */
    data class Calendar(
        val key: CalendarKey,
    ) : CalendarPage {
        override val parent: CalendarPage get() = Calendars
    }

    /** One occurrence, which shows as an invitation while it waits for the user's answer. */
    data class Event(
        val key: OccurrenceKey,
        override val parent: CalendarPage = Schedule,
    ) : CalendarPage

    /** The form that makes or changes an event, as [target] says. */
    data class EventForm(
        val target: EventFormTarget,
        override val parent: CalendarPage = Schedule,
    ) : CalendarPage

    /** Who to invite to the occurrence [key], with their availability. */
    data class InvitePeople(
        val key: OccurrenceKey,
        override val parent: CalendarPage = Event(key),
    ) : CalendarPage

    companion object {
        /**
         * Every page without arguments; CalendarPageSaverTest checks it against the `Fixed` objects. Lazy,
         * because the first page object to load also loads this interface.
         */
        val fixed: List<Fixed> by lazy {
            listOf(
                Schedule,
                Invitations,
                Settings,
                Accounts,
                Appearance,
                Theme,
                Calendars,
                Changelog,
                Contributors,
                License,
                OtherSoftware,
            )
        }
    }
}

/** The occurrence a page is about, by the key it opened with. */
internal val CalendarPage.occurrence: OccurrenceKey?
    get() =
        when (this) {
            is CalendarPage.Event -> key
            is CalendarPage.InvitePeople -> key
            is CalendarPage.EventForm -> (target as? EventFormTarget.Change)?.key
            else -> null
        }

/**
 * The page of the event [key], opened from outside the app while this page shows. It lies over this
 * page, so back returns to it and a form keeps what was typed. Another event's page gives way to it.
 */
internal fun CalendarPage.withEvent(key: OccurrenceKey): CalendarPage =
    CalendarPage.Event(key, parent = if (this is CalendarPage.Event) parent else this)

/** What the event form opens with. */
internal sealed interface EventFormTarget {
    /** A new event, starting at [start] when the user held an empty time. */
    data class New(
        val start: LocalDateTime? = null,
    ) : EventFormTarget

    /** The occurrence [key] to change. */
    data class Change(
        val key: OccurrenceKey,
    ) : EventFormTarget
}
