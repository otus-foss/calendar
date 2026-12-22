package com.otusfoss.calendar.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.core.avatar.ui.presentation.OwnAvatarsState
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CoroutineScope

/** What outlives a page: the chosen account, the accounts, their avatars, and the toasts. */
internal class CalendarStates(
    val services: CalendarServices,
    scope: CoroutineScope,
    private val chosen: () -> AccountKey?,
    private val choose: (AccountKey?) -> Unit,
) {
    val toasts: ToastState get() = services.toasts

    val accounts = AccountsState(services.accounts, scope)

    /**
     * The account whose calendars the pages show, or null for every account. Once the accounts have
     * loaded, the choice of a removed one falls back to every account.
     */
    var chosenAccount: AccountKey?
        get() = chosen()?.takeIf { key -> accounts.loading || accounts.accounts.any { it.id == key.loginId } }
        set(value) = choose(value)

    val ownAvatars = OwnAvatarsState(services.ownAvatars(), photos = null, scope)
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

private val AccountKeySaver: Saver<AccountKey?, List<String>> =
    Saver(save = { it?.saved() }, restore = { it.iterator().readAccount() })
