package com.otusfoss.calendar.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.readAccount
import com.otusfoss.calendar.core.calendars.domain.saved
import com.otusfoss.calendar.core.events.presentation.EventAnswering
import com.otusfoss.calendar.core.events.presentation.EventDeletion
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleWindow
import com.otusfoss.core.accounts.data.LoginOfferedAccounts
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.core.avatar.ui.presentation.OwnAvatarsState
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CoroutineScope

/** What outlives a page: the chosen account, the accounts, their avatars, the toasts, and the open questions. */
internal class CalendarStates(
    val services: CalendarServices,
    private val scope: CoroutineScope,
    private val chosen: () -> AccountKey?,
    private val choose: (AccountKey?) -> Unit,
) {
    val toasts: ToastState get() = services.toasts

    val accounts = AccountsState(services.accounts, scope, offered = services.mailLogins?.let(::LoginOfferedAccounts))

    /**
     * The account whose calendars the pages show, or null for every account. Once the accounts have
     * been read, the choice of a removed one falls back to every account.
     */
    var chosenAccount: AccountKey?
        get() = chosen()?.takeIf { key -> accounts.mayHave(key.loginId) }
        set(value) = choose(value)

    /** Deletes an event from any page; `App` shows what it asks. */
    val deletion = EventDeletion(services.events, services.changes)

    /** Answers for someone else's event from any page; `App` shows what it asks. */
    val answering = EventAnswering(services.invitations, services.changes)

    val ownAvatars = OwnAvatarsState(services.ownAvatars(), photos = null, scope)

    /** The days the Schedule has read, so it comes back drawn. */
    val scheduleDays by lazy { ScheduleWindow(services.events, scope) }
}

/** The app's [CalendarStates]. The chosen account survives recreation, as the page does. */
@Composable
internal fun rememberCalendarStates(
    services: CalendarServices,
    scope: CoroutineScope,
): CalendarStates {
    var chosen by rememberSaveable(stateSaver = AccountKeySaver) { mutableStateOf<AccountKey?>(null) }
    return remember(services) { CalendarStates(services, scope, { chosen }, { chosen = it }) }
}

/** Whether the login [id] may still be saved. Accounts that are not all read cannot say that it is gone. */
private fun AccountsState.mayHave(id: String): Boolean = loading || storageError != null || accounts.any { it.id == id }

private val AccountKeySaver: Saver<AccountKey?, List<String>> =
    Saver(save = { it?.saved() }, restore = { it.iterator().readAccount() })
