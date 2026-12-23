package com.otusfoss.calendar.core.sync.domain

/** A change a server turned down, as far as the user would name it. */
enum class RefusedChange {
    SaveEvent,
    DeleteEvent,
    SendInvites,
    SendAnswer,
    SaveCalendar,
    CreateCalendar,
}
