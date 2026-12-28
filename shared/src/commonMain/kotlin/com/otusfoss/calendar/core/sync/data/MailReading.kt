package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.isCancellation
import com.otusfoss.core.jmap.calendars.isRequest
import com.otusfoss.core.jmap.calendars.singleEvent
import com.otusfoss.core.jmap.isTemporary
import kotlin.time.Instant

/**
 * Finds the invitations in one account's mail that its server put into no calendar. It runs after the
 * events were read, so what a calendar has by then is not asked about again.
 */
internal class MailReading(
    private val account: AccountKey,
    private val calls: CalendarAccountCalls,
    private val session: LoginGuard.LoginSession,
    private val copy: DeviceCopy,
    private val clock: DeviceClock,
) {
    /**
     * Keeps what the first [page] of changes brings. Mail is an extra here: when it cannot be read, the
     * calendars are still up to date, and the next sync asks again.
     */
    suspend fun read(page: () -> MailChanges) {
        try {
            keep(changes(page))
        } catch (expected: JmapException) {
            return
        }
    }

    /** [read] for what arrived since the last sync, outside of one. */
    suspend fun readNew() {
        val since = copy.read().mail[account]?.state ?: return
        if (calls.readsMail) read(calls.mailSince(since, clock.clock.now()))
    }

    /** What changed. Null when the login may not read mail. */
    private suspend fun changes(page: () -> MailChanges): MailChanges? {
        val changes = allowed(page)
        // A refused first read is not tried again. Refused changes are, as the recent mails.
        val refused = changes == null && copy.read().mail[account]?.state == null
        return if (refused || changes?.complete == true) changes else allowed { calls.recentMails(clock.clock.now()) }
    }

    private inline fun allowed(read: () -> MailChanges): MailChanges? =
        try {
            read()
        } catch (error: JmapException.MethodError) {
            if (error.isTemporary) throw error
            null
        }

    private suspend fun keep(changes: MailChanges?) {
        val before = copy.read().mail[account] ?: MailInvitations()
        if (changes == null) {
            update { it.copy(state = null, mails = emptyList()) }
            return
        }
        val known = before.mails.filter { it.place != MailPlace.Gone }.mapTo(HashSet()) { it.id }
        val moved = known.filter { changes.updated == null || it in changes.updated || it in changes.gone }
        val files = changes.arrived.filter { it.id !in known && it.calendarFile != null }
        if (moved.isEmpty() && files.isEmpty()) {
            if (changes.state != before.state) update { it.copy(state = changes.state) }
            return
        }
        val places = calls.mailPlaces(moved)
        val events = calls.eventsInFiles(files.mapNotNull { it.calendarFile })
        val brought =
            files.mapNotNull { mail ->
                events[mail.calendarFile]?.invitationOf(mail)?.let {
                    InvitationMail(mail.id, mail.receivedAt, places.of(mail.mailboxIds.keys), it)
                }
            }
        update { now ->
            val placed = now.mails.map { if (it.id in moved) it.copy(place = places.of(it.id)) else it }
            now.copy(state = changes.state, mails = placed + brought).pruned(clock.now(), clock.zone())
        }
    }

    private suspend fun update(change: (MailInvitations) -> MailInvitations) =
        session.commit {
            copy.update { state ->
                val now = change(state.mail[account] ?: MailInvitations())
                val held = state.events.filterKeys { it.account == account }.values
                state.copy(mail = state.mail + (account to now.answering(held.mapNotNullTo(HashSet()) { it.uid })))
            }
        }
}

/**
 * The event these ask about or call off; null when they do neither. Only the organizer may, so a [mail]
 * from anyone else stays in Mail, as on the server.
 */
private fun List<CalendarEvent>.invitationOf(mail: MailHead): CalendarEvent? =
    singleEvent()?.takeIf {
        (it.isRequest || it.isCancellation) &&
            it.organizerAddress != null &&
            it.organizerAddress == mail.sender?.trim()?.lowercase()
    }

/** What changed in the mails [since], in a request of its own; the result reads the answer. */
private suspend fun CalendarAccountCalls.mailSince(
    since: String,
    now: Instant,
): () -> MailChanges {
    lateinit var read: (JmapResponse) -> MailChanges
    val response = connection.send { read = mailChanges(accountId, since, getBatch, now) }
    return { read(response) }
}
