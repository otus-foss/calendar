package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.sync.domain.RefusedChange
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** The accounts [loginId] reaches. */
internal fun CopyState.accountsOf(loginId: String): List<StoredAccount> =
    accounts.filterKeys { it.loginId == loginId }.values.toList()

/** With [now] as [loginId]'s accounts. What an account that is gone held goes too. */
internal fun CopyState.withAccounts(
    loginId: String,
    now: List<StoredAccount>,
): CopyState {
    val kept = now.mapTo(HashSet()) { AccountKey(loginId, it.id) }

    fun stays(account: AccountKey) = account.loginId != loginId || account in kept
    return copy(
        accounts = accounts.filterKeys(::stays) + now.associateBy { AccountKey(loginId, it.id) },
        calendars = calendars.filterKeys { stays(it.account) },
        events = if (events.keys.all { stays(it.account) }) events else events.filterKeys { stays(it.account) },
        names = names.filterKeys(::stays),
        mail = mail.filterKeys(::stays),
    )
}

/** With [now] as [account]'s calendars. */
internal fun CopyState.withCalendars(
    account: AccountKey,
    now: List<JsonObject>,
): CopyState {
    val others = calendars.filterKeys { it.account != account }
    return copy(calendars = others + now.associateBy { CalendarKey(account, it.text("id").orEmpty()) })
}

/**
 * With [put] and without [gone], both by the server's ids. A new event whose create went out
 * without an answer is taken for that create, which is then done.
 */
internal fun CopyState.withEvents(
    account: AccountKey,
    put: List<CalendarEvent>,
    gone: Collection<String>,
): CopyState {
    if (put.isEmpty() && gone.isEmpty()) return this
    val named = adopting(account, put)
    val all = HashMap(named.events)
    gone.forEach { all.remove(named.eventKey(account, it)) }
    put.forEach { event -> event.id?.let { all[named.eventKey(account, it)] = event } }
    return named.copy(events = all).answering(account, put).forgettingNames(account, gone)
}

/** What [account]'s calendars hold now is no longer only in a mail, nor once it is deleted. */
private fun CopyState.answering(
    account: AccountKey,
    put: List<CalendarEvent>,
): CopyState {
    val mine = mail[account]?.takeIf { it.mails.isNotEmpty() } ?: return this
    return copy(mail = mail + (account to mine.answering(put.mapNotNullTo(HashSet()) { it.uid })))
}

/** With [now] as [account]'s events. An incomplete reading takes nothing out. */
internal fun CopyState.replacingEvents(
    account: AccountKey,
    now: List<CalendarEvent>,
    complete: Boolean,
): CopyState {
    if (!complete) return withEvents(account, now, emptyList())
    val present = now.mapNotNullTo(HashSet()) { it.id }
    val serverIds = names[account].orEmpty().entries.associate { it.value to it.key }
    val gone =
        events.keys
            .filter { it.account == account }
            .map { serverIds[it.id] ?: it.id }
            .filterNot { it in present }
    return withEvents(account, now, gone)
}

/**
 * Without anything of [loginId]. What needs one of its changes is taken back too, whoever's it is:
 * the delete of a move into this login would otherwise go out without the create.
 */
internal fun CopyState.withoutLogin(loginId: String): CopyState {
    val mine = waiting.filter { it.loginId == loginId }.mapTo(HashSet()) { it.id }
    val gone = withDependents(mine)
    // The user knows what went with the login, but not what another login lost with it.
    val news = (gone - mine - awaited).associateWith { RefusedChange.SaveEvent }
    return without(gone)
        .withAccounts(loginId, emptyList())
        .copy(
            logins = logins - loginId,
            refused = refused + gone,
            unheard = unheard + news,
            refusedForms = refusedForms.filterNot { it.loginId == loginId },
        )
}

/** Takes each new event in [put] that a waiting create made for that create. */
private fun CopyState.adopting(
    account: AccountKey,
    put: List<CalendarEvent>,
): CopyState {
    val unanswered =
        waiting
            .filter { it.kind == ObjectKind.Event && it.account == account && it.sent }
            .mapNotNull { change -> change.uid()?.let { it to change } }
            .toMap()
    if (unanswered.isEmpty()) return this
    return put.fold(this) { state, event ->
        val serverId = event.id
        val create = unanswered[event.uid]
        if (serverId == null || create == null ||
            !isMadeBy(create, event)
        ) {
            state
        } else {
            state.naming(account, serverId, create)
        }
    }
}

private fun CopyState.forgettingNames(
    account: AccountKey,
    gone: Collection<String>,
): CopyState {
    val mine = names[account]?.takeIf { mine -> gone.any { it in mine } } ?: return this
    return copy(names = names + (account to mine - gone.toSet()))
}

/** A string property; null when it is missing or not a string. */
internal fun JsonObject.text(name: String): String? =
    (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
