package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.edited
import com.otusfoss.core.jmap.calendars.recurrence.endedBefore
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.splitAt
import com.otusfoss.core.json.types.patchTokens
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Where a new series was split from another one, and how. Other devices may change the old series
 * before the new one is made, so it is split again then.
 */
@Serializable
internal data class SplitSource(
    val loginId: String,
    val accountId: String,
    /** The old series' id on this device. */
    val target: String,
    /** The first occurrence of the new series, by its id in the old one. */
    val at: String,
    /** What the user changed, written for that occurrence. */
    val changes: JsonObject,
    /** What the new series says of its organizer in another account. */
    val own: JsonObject,
) {
    constructor(series: EventKey, at: String, changes: JsonObject, own: JsonObject) :
        this(series.account.loginId, series.account.accountId, series.id, at, changes, own)

    val account: AccountKey get() = AccountKey(loginId, accountId)

    val ref: ObjectRef get() = ObjectRef(account, ObjectKind.Event, target)
}

/**
 * Where an event that moved to another account was, and what the move [change]s. Other devices may
 * change it before the copy is made, so the copy is made from what it is then.
 */
@Serializable
internal data class MoveSource(
    val loginId: String,
    val accountId: String,
    /** The event's id on this device. */
    val target: String,
    val change: ChangeAction.Update,
    /** Whether the user moved one event, so that a series made of it since stays. */
    val single: Boolean,
) {
    constructor(event: EventKey, change: ChangeAction.Update, single: Boolean) :
        this(event.account.loginId, event.account.accountId, event.id, change, single)

    val account: AccountKey get() = AccountKey(loginId, accountId)

    val ref: ObjectRef get() = ObjectRef(account, ObjectKind.Event, target)
}

/** This later part of a series as an event of its own, where [asksAgain] takes the answers back. */
internal fun CalendarEvent.asNewSeries(
    asksAgain: Boolean,
    own: JsonObject,
): CalendarEvent = CalendarEvent((if (asksAgain) edited { askAgain() } else this).json.patched(own))

/**
 * What this creates, split anew from [series], the old one as its server has it. Null when it cannot
 * be split there any more, or when all that would be made was cancelled.
 */
internal fun ChangeAction.Create.splitFrom(
    series: CalendarEvent,
    asksAgain: Boolean,
): JsonObject? {
    val source = split ?: return properties
    val alone = source.changes["recurrenceRule"] is JsonNull
    val uid = properties.text("uid").orEmpty()
    val rest =
        try {
            val split = series.splitAt(LocalDateTime.parse(source.at), source.changes, uid)
            split.following ?: series.whole(split.patch, uid)
        } catch (expected: IllegalArgumentException) {
            null
        }
    val placed = properties.filterKeys { it in PLACED }
    return rest
        ?.takeUnless { alone && isCancelled(series.json.dates()[source.at]) }
        ?.let { JsonObject(it.asNewSeries(asksAgain, source.own).json + placed) }
}

/**
 * All of this series as a new event with [patch], which changes every date of it. It is for a split that
 * nothing comes before any more, since the earlier dates were cancelled after the user made it.
 */
private fun CalendarEvent.whole(
    patch: JsonObject,
    uid: String,
): CalendarEvent =
    CalendarEvent(JsonObject(json.patched(patch).forAnotherAccount() - OWN_VERSION + ("uid" to JsonPrimitive(uid))))

/** Whether nothing of [series] stays once this change ends it, so the event itself goes. */
internal fun ChangeAction.Update.leavesNothingOf(series: CalendarEvent): Boolean =
    try {
        endsBefore != null && series.endedBefore(LocalDateTime.parse(endsBefore)) == null
    } catch (expected: IllegalArgumentException) {
        false
    }

/**
 * What this creates for an event that moved here, made from [now], the event as its old server has
 * it. Null when the move can no longer be made as the user meant it.
 */
internal fun ChangeAction.Create.movedFrom(now: CalendarEvent): JsonObject? {
    val source = moved ?: return properties
    val placed = properties.filterKeys { it in PLACED }
    return source.change
        .comparedWith(now)
        .takeUnless { source.single && now.isRecurring }
        ?.let { JsonObject(now.json.patched(it.fittedTo(now.json)).forAnotherAccount() + placed) }
}

/**
 * [onto], for a patch that may end the series: the dates it takes out are those that [now] has, also
 * the ones that others changed since. Null as well when the series has no such date any more.
 */
internal fun ChangeAction.Update.comparedWith(now: CalendarEvent): JsonObject? =
    // What was meant for one guest never goes to whoever has their key by now.
    when {
        now.json.givesAway(people) -> null
        endsBefore == null -> onto(now.json)
        else -> endedOn(now, endsBefore)
    }

/** [comparedWith] for the patch that ends the series before [before]. */
private fun ChangeAction.Update.endedOn(
    now: CalendarEvent,
    before: String,
): JsonObject? {
    val own = copy(patch = patch.linkByLink(now.json))
    val links = own.patch.filterKeys { patchTokens(it).first() == "relatedTo" }
    return try {
        val ending = now.endedBefore(LocalDateTime.parse(before))
        ending?.let { JsonObject(it + links).fittedTo(now.json) } ?: own.onto(now.json)
    } catch (expected: IllegalArgumentException) {
        // A linked series is there already, so the old one ends all the same.
        if (links.isEmpty()) null else own.onto(now.json)
    }
}

/** What belongs to the stored event and not to a new one made of it. */
private val OWN_VERSION = setOf("created", "updated", "sequence", "method", "relatedTo")

/** What an event gets when it is put into a calendar. */
private val PLACED = setOf("@type", "calendarIds")
