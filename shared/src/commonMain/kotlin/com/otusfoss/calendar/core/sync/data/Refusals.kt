package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.sync.domain.RefusedChange
import com.otusfoss.core.json.types.patchTokens

/** What the user was doing when they made this change, read from what it does. */
internal fun WaitingChange.refusedAs(): RefusedChange =
    when {
        kind == ObjectKind.Calendar && action is ChangeAction.Create -> RefusedChange.CreateCalendar
        kind == ObjectKind.Calendar -> RefusedChange.SaveCalendar
        action is ChangeAction.Destroy -> RefusedChange.DeleteEvent
        answersMail || isAnswer() -> RefusedChange.SendAnswer
        isInvitation() -> RefusedChange.SendInvites
        else -> RefusedChange.SaveEvent
    }

/** Whether it only says how the user takes part, and into which calendar the event goes. */
private fun WaitingChange.isAnswer(): Boolean {
    val paths = patchedPaths()
    return paths.any { it.last() == ANSWER } && paths.all { it.last() == ANSWER || it.first() == "calendarIds" }
}

/** Whether it adds or takes out people and tells them. */
private fun WaitingChange.isInvitation(): Boolean =
    notify && patchedPaths().any { it.first() == "participants" && it.size <= 2 }

private fun WaitingChange.patchedPaths(): List<List<String>> =
    (action as? ChangeAction.Update)
        ?.patch
        ?.keys
        ?.map(::patchTokens)
        .orEmpty()

private const val ANSWER = "participationStatus"
