package com.otusfoss.calendar.feature.imports.data

import com.otusfoss.calendar.core.sync.data.CREATION
import com.otusfoss.calendar.core.sync.data.CalendarAccountCalls
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.SetResult
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType
import com.otusfoss.core.jmap.calendars.ParseEventsMethod
import kotlinx.serialization.json.JsonObject

/** The events in the iCalendar [file], as the server reads them. None of them is saved. */
internal suspend fun CalendarAccountCalls.parsedEvents(file: ByteArray): List<CalendarEvent> {
    val upload = connection.upload(accountId, file, "text/calendar")
    return connection.call(ParseEventsMethod(accountId, upload.blobId))
}

/** Saves new [events], at most `setBatch` at once, without telling the people in them. */
internal suspend fun CalendarAccountCalls.createEvents(events: List<JsonObject>): SetResult {
    val create = events.withIndex().associate { (index, event) -> creationId(index) to event }
    return connection.call(SetMethod(CalendarEventType, accountId, create = create))
}

/** The id a set of new events names the one at [index] by. */
internal fun creationId(index: Int) = "$CREATION$index"
