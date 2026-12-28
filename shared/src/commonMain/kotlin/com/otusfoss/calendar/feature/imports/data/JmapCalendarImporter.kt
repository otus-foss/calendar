package com.otusfoss.calendar.feature.imports.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.sync.data.CREATION
import com.otusfoss.calendar.core.sync.data.CalendarAccountCalls
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.calendar.feature.imports.domain.CalendarFile
import com.otusfoss.calendar.feature.imports.domain.CalendarImporter
import com.otusfoss.calendar.feature.imports.domain.FileEvent
import com.otusfoss.calendar.feature.imports.domain.FileImport
import com.otusfoss.calendar.feature.imports.domain.ImportCalendar
import com.otusfoss.calendar.feature.imports.domain.ImportResult
import com.otusfoss.calendar.feature.imports.domain.loneDateUid
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.jmap.calendars.calendarPatch
import com.otusfoss.core.jmap.calendars.storableProperties
import com.otusfoss.core.jmap.login.LoginStoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.CoroutineContext

/**
 * Has the server read each file (`CalendarEvent/parse`) and saves what it found. A file goes in
 * parts, so neither a request nor its answer grows with the calendar.
 */
class JmapCalendarImporter(
    private val devices: DeviceCalendars,
    private val work: CoroutineContext = Dispatchers.Default,
) : CalendarImporter {
    override fun knownUids(account: AccountKey): Set<String> =
        devices.events.events.value
            .orEmpty()
            .filterKeys { it.account == account }
            .values
            .flatMapTo(HashSet()) { it.knownUids() }

    override suspend fun import(
        account: AccountKey,
        files: List<FileImport>,
        onSaved: (Int) -> Unit,
    ): ImportResult =
        withContext(work) {
            // The sheet may have counted before the account's events arrived.
            if (devices.wholeCopyOf(setOf(account)) == null) devices.sync.refresh()
            val user =
                devices.copy
                    .read()
                    .accounts[account]
                    ?.addresses
                    .orEmpty()
            val tally = ImportTally(files.sumOf { it.events.size }, knownUids(account))
            try {
                devices.withAccount(account) { calls -> files.forEach { calls.import(it, user, tally, onSaved) } }
            } catch (expected: JmapException.Unsupported) {
                tally.unsupported = true
            } catch (expected: JmapException) {
                // The server is out of reach or done with this app, so the rest counts as failed.
            } catch (expected: LoginStoreException) {
                // The same without the login's password.
            }
            countRefused(account, tally)
            tally.result()
        }

    /**
     * A refused `uid` means the event is there only once a sync shows it, since servers also refuse one
     * for other reasons, such as its length.
     */
    private suspend fun countRefused(
        account: AccountKey,
        tally: ImportTally,
    ) {
        if (tally.refused.isEmpty()) return
        devices.sync.refresh()
        val known = knownUids(account)
        tally.there += tally.refused.count { it in known }
    }

    private suspend fun CalendarAccountCalls.import(
        import: FileImport,
        user: List<String>,
        tally: ImportTally,
        onSaved: (Int) -> Unit,
    ) {
        var calendarId = (import.into as? ImportCalendar.Existing)?.id
        // Without those the account has by now, or an earlier file of this import put there.
        val fresh = import.events.filterNot { it.uid in tally.known }
        tally.there += import.events.size - fresh.size
        fresh.chunked(minOf(setBatch, PART)).forEach { part ->
            if (tally.imported > 0) onSaved(tally.imported)
            val read = parsedOrNone(import.file, part).filter { it.isWhole }
            if (read.isEmpty()) return@forEach
            val id = calendarId ?: createdCalendar(import.into) ?: return
            calendarId = id
            save(read, id, user, tally)
        }
    }

    /**
     * A part the server fails on is passed over, so one odd event does not end the import. One too large
     * to upload is cut down until it fits.
     */
    private suspend fun CalendarAccountCalls.parsedOrNone(
        file: CalendarFile,
        part: List<FileEvent>,
    ): List<CalendarEvent> =
        try {
            parsedEvents(file.with(part).encodeToByteArray())
        } catch (expected: JmapException.MethodError) {
            emptyList()
        } catch (expected: JmapException.UploadTooLarge) {
            if (part.size == 1) emptyList() else part.chunked(part.size / 2).flatMap { parsedOrNone(file, it) }
        }

    private suspend fun CalendarAccountCalls.createdCalendar(calendar: ImportCalendar): String? {
        val new = calendar as? ImportCalendar.New ?: return null
        val properties =
            calendarPatch {
                name(new.name)
                color(new.color)
            }
        return setCalendars(create = properties).first.createdId(CREATION)
    }

    private suspend fun CalendarAccountCalls.save(
        events: List<CalendarEvent>,
        calendarId: String,
        user: List<String>,
        tally: ImportTally,
    ) {
        val result =
            try {
                createEvents(events.map { it.importedInto(calendarId, user) })
            } catch (expected: JmapException.MethodError) {
                return
            }
        val uids = events.withIndex().associate { (index, event) -> creationId(index) to event.uid }
        tally.imported += result.created.size
        tally.known += result.created.keys.mapNotNull { uids[it] }
        tally.refused +=
            result.notCreated
                .filterValues { UID in it.properties }
                .keys
                .mapNotNull { uids[it] }
    }

    private companion object {
        /** Few enough that an answer stays small and a lost one costs little. */
        const val PART = 100
        const val UID = "uid"
    }
}

/** Counts what became of [total] events, of which the account has those with a uid in [known]. */
private class ImportTally(
    private val total: Int,
    known: Set<String>,
) {
    val known = known.toMutableSet()

    /** The uids of the events the server refused for their uid. */
    val refused = mutableListOf<String>()
    var imported = 0

    /** How many the account had already. */
    var there = 0
    var unsupported = false

    fun result() = ImportResult(imported, (total - imported - there).coerceAtLeast(0), unsupported)
}

/**
 * The uids a file can name the event by. One date without its series is exported under the series' uid,
 * and a file that holds such a date alone gets a uid of its own for it.
 */
private fun CalendarEvent.knownUids(): List<String> {
    val series = uid ?: return emptyList()
    val date = recurrenceId?.filterNot { it == '-' || it == ':' }
    // As a file can write it: in its zone, in UTC, or for a whole day without a time.
    val written = date?.let { listOfNotNull(it, "${it}Z", it.substringBefore('T').takeIf { allDay }) }.orEmpty()
    return listOf(series) + written.map { loneDateUid(series, it) }
}

/** Whether it is an event with a start. A file can hold ones without, and servers save even those. */
private val CalendarEvent.isWhole: Boolean
    get() = json.text("@type") == "Event" && json.text("start") != null

/**
 * What the file says, in [calendarId] alone. The calendar's default alerts stay out of it. So do the
 * people of an event that names no organizer or one of the [user]'s addresses: at a later change the
 * server would mail them as the user's guests.
 */
private fun CalendarEvent.importedInto(
    calendarId: String,
    user: List<String>,
): JsonObject {
    val organizer = organizer?.bareAddress()
    val usersOwn = organizer == null || user.any { it.equals(organizer, ignoreCase = true) }
    val said = if (usersOwn) storableProperties.withoutPeople() else storableProperties
    val here = JsonObject(mapOf(calendarId to JsonPrimitive(true)))
    return JsonObject(said + mapOf("calendarIds" to here, "useDefaultAlerts" to JsonPrimitive(false)))
}

/** Without who takes part, in the event and in the changes of its dates. */
private fun JsonObject.withoutPeople(): JsonObject {
    val kept = filterKeys { it.substringBefore('/') !in PEOPLE }
    val dates = kept[DATES] as? JsonObject ?: return JsonObject(kept)
    val changed = dates.mapValues { (_, patch) -> (patch as? JsonObject)?.withoutPeople() ?: patch }
    return JsonObject(kept + (DATES to JsonObject(changed)))
}

private val PEOPLE = setOf("participants", "organizerCalendarAddress", "replyTo")
private const val DATES = "recurrenceOverrides"
