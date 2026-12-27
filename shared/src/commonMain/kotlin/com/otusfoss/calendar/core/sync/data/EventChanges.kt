package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.json.types.overlappingPatchPath
import com.otusfoss.core.json.types.patchTokens
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.uuid.Uuid

/**
 * The event changes of one [StoredEvents.save] or [StoredEvents.hold]. Changes show together, and
 * each goes out only once the one added before it reached the server, so add what destroys last. A
 * refused change takes those added after it with it. When the last one does not reach the server,
 * the events the others created are deleted again, so nothing stays beside what it was to replace.
 *
 * With [notify][create], the server tells the event's people (`sendSchedulingMessages`).
 */
class EventChanges internal constructor(
    private var state: CopyState,
    private val held: Boolean,
) {
    private val added = mutableListOf<WaitingChange>()

    /**
     * The changes for the queue. The last one goes with any that is refused, so it has what undoes the
     * creates before it, and the [form] they were made in.
     */
    internal fun queued(form: List<String>): List<WaitingChange> {
        val last = added.lastOrNull() ?: return added
        val earlier = added.dropLast(1)
        val deletes = earlier.filter { it.action is ChangeAction.Create }.map { it.deletion() }
        return earlier + last.copy(onRefusal = deletes, form = form)
    }

    /**
     * Adds [event] to [calendar] and returns its key, which stays its key once the server names it.
     * `@type`, `uid`, and `calendarIds` are filled in.
     */
    fun create(
        calendar: CalendarKey,
        event: JsonObject,
        notify: Boolean = false,
    ): EventKey = create(calendar, event, notify, split = null)

    /**
     * [create] for the later part of a series, which was [split] from it, for an invitation that was
     * only in a mail, with the user's [answer], or for the copy of an event that [moved] here.
     */
    internal fun create(
        calendar: CalendarKey,
        event: JsonObject,
        notify: Boolean,
        split: SplitSource?,
        answer: ParticipationStatus? = null,
        moved: MoveSource? = null,
    ): EventKey {
        val key = EventKey(calendar.account, deviceId())
        val properties =
            buildJsonObject {
                put("@type", JsonPrimitive("Event"))
                put("uid", JsonPrimitive(Uuid.random().toString()))
                event.forEach { (name, value) -> put(name, value) }
                put(CALENDAR_IDS, only(calendar))
            }
        add(key, ChangeAction.Create(properties, split = split, moved = moved, answer = answer), notify)
        return key
    }

    /**
     * Patches [event] (RFC 8620, section 5.3): each key is a path, and null removes. A patch that ends
     * a series names the first occurrence it takes out in [endsBefore].
     */
    fun patch(
        event: EventKey,
        patch: JsonObject,
        notify: Boolean = false,
        endsBefore: String? = null,
    ) {
        if (patch.isEmpty()) return
        require(overlappingPatchPath(patch.keys) == null) { "a patch cannot name a path and one inside it" }
        patch.keys.forEach(::patchTokens)
        val shown = state.shownEvents()[event]?.json
        val people = shown?.peopleWrittenBy(patch).orEmpty()
        add(event, ChangeAction.Update(patch, shown?.datesBefore(patch), endsBefore, people), notify)
    }

    fun delete(
        event: EventKey,
        notify: Boolean = false,
    ) {
        val shown = state.shownEvents()[event]
        add(event, ChangeAction.Destroy(single = shown != null && !shown.isRecurring), notify)
    }

    /**
     * Puts [event] into [to] with [patch] applied. Within an account that is one patch and the key
     * stays. Into another account it is created there under the same `uid`, then destroyed where it
     * was, and the returned key is the new one. Moving an event that is gone is refused.
     */
    fun move(
        event: EventKey,
        to: CalendarKey,
        patch: JsonObject = JsonObject(emptyMap()),
        notify: Boolean = false,
    ): EventKey {
        val sameAccount = event.account == to.account
        return if (sameAccount) within(event, to, patch, notify) else across(event, to, patch, notify)
    }

    private fun within(
        event: EventKey,
        to: CalendarKey,
        patch: JsonObject,
        notify: Boolean,
    ): EventKey {
        val withoutCalendars = patch.filterKeys { patchTokens(it).first() != CALENDAR_IDS }
        patch(event, JsonObject(withoutCalendars + (CALENDAR_IDS to only(to))), notify)
        return event
    }

    private fun across(
        event: EventKey,
        to: CalendarKey,
        patch: JsonObject,
        notify: Boolean,
    ): EventKey {
        val shown = state.shownEvents()[event]
        if (shown == null) {
            // A patch that changes nothing: the server's `notFound` turns the move down.
            add(event, ChangeAction.Update(JsonObject(emptyMap())), notify)
            return event
        }
        val people = shown.json.peopleWrittenBy(patch)
        val change = ChangeAction.Update(patch, shown.json.datesBefore(patch), people = people)
        val source = MoveSource(event, change, single = !shown.isRecurring)
        val copy = shown.json.patched(patch).forAnotherAccount()
        val moved = create(to, copy, notify, split = null, moved = source)
        delete(event, notify)
        return moved
    }

    private fun add(
        event: EventKey,
        action: ChangeAction,
        notify: Boolean,
    ) {
        val change =
            WaitingChange(
                id = Uuid.random().toString(),
                loginId = event.account.loginId,
                accountId = event.account.accountId,
                kind = ObjectKind.Event,
                target = event.id,
                action = action,
                needs = added.lastOrNull()?.id,
                held = held,
                notify = notify,
            )
        added += change
        state = state.copy(waiting = state.waiting + change)
    }

    private fun only(calendar: CalendarKey) = JsonObject(mapOf(calendar.id to JsonPrimitive(true)))
}

/** The delete of what this creates, which tells its people if the create told them. */
private fun WaitingChange.deletion(): WaitingChange =
    copy(id = Uuid.random().toString(), action = ChangeAction.Destroy(), needs = null, held = false)

internal const val CALENDAR_IDS = "calendarIds"

/** This event without what its server set, for a copy in another account. */
internal fun JsonObject.forAnotherAccount(): JsonObject = JsonObject(this - SERVER_SET)

private val SERVER_SET = setOf("id", "isOrigin", "baseEventId", "utcStart", "utcEnd")
