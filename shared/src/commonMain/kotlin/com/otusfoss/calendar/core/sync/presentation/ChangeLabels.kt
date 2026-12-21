package com.otusfoss.calendar.core.sync.presentation

import com.otusfoss.calendar.core.events.presentation.counted
import com.otusfoss.calendar.core.people.domain.Answer

/** A change a server can refuse, and what the toast then says. */
enum class Refusal(
    val text: String,
) {
    SaveEvent("Couldn't save the event"),
    DeleteEvent("Couldn't delete the event"),
    SendInvites("Couldn't send the invites"),
    SendAnswer("Couldn't send your answer"),
    SaveCalendar("Couldn't save the calendar"),
    CreateCalendar("Couldn't create the calendar"),
}

/** A held change that offers Undo. Those of one kind count up in one toast. */
internal enum class HeldKind(
    val refusal: Refusal,
) {
    Deleted(Refusal.DeleteEvent),
    Accepted(Refusal.SendAnswer),
    Maybe(Refusal.SendAnswer),
    Declined(Refusal.SendAnswer),
}

internal val Answer.heldKind: HeldKind
    get() =
        when (this) {
            Answer.Accepted -> HeldKind.Accepted
            Answer.Maybe -> HeldKind.Maybe
            Answer.Declined -> HeldKind.Declined
        }

/** What the toast says after [count] changes of this kind. */
internal fun HeldKind.text(count: Int): String {
    val one = count == 1
    val invitations = counted(count, "invitation")
    return when (this) {
        HeldKind.Deleted -> if (one) "Event deleted" else "${counted(count, "event")} deleted"
        HeldKind.Accepted -> if (one) "Invitation accepted" else "$invitations accepted"
        HeldKind.Maybe -> if (one) "Marked as maybe" else "$invitations marked as maybe"
        HeldKind.Declined -> if (one) "Invitation declined" else "$invitations declined"
    }
}
