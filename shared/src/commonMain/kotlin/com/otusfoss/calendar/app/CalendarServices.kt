package com.otusfoss.calendar.app

import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.feature.reminders.domain.ReminderDevice
import com.otusfoss.calendar.feature.reminders.domain.ReminderSources
import com.otusfoss.calendar.feature.reminders.domain.Reminders
import com.otusfoss.calendar.feature.reminders.domain.ShownReminders
import com.otusfoss.core.accounts.data.JmapAccountRepository
import com.otusfoss.core.accounts.domain.AccountRepository
import com.otusfoss.core.accounts.domain.AccountService
import com.otusfoss.core.avatar.AvatarCacheConfig
import com.otusfoss.core.avatar.AvatarOptions
import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.AvatarStore
import com.otusfoss.core.avatar.EmptyAvatarStore
import com.otusfoss.core.avatar.HttpAvatarImageLoader
import com.otusfoss.core.avatar.JmapContactAvatarSource
import com.otusfoss.core.avatar.JmapOwnAvatars
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** What Calendar signs in to: a server must offer calendars over JMAP. */
internal val CalendarAccountService = AccountService("calendars", JmapCapability.CALENDARS, "Calendar")

/** Whether the device has a saved account. A store that is [Unreadable] may well hold one. */
enum class SavedAccounts { None, Some, Unreadable }

/**
 * Calendar's process-wide wiring: one client and account repository, the avatars, and the scope
 * that outlives every screen. Each platform passes its protected [LoginStore] and app-private
 * stores; the defaults keep everything in memory.
 *
 * Repositories go here, each a `lazy` property built from [connections] and [sealedStore]. A
 * repository that keeps data for a login also joins the lifecycles of [accounts], so removing
 * the account clears it.
 */
class CalendarServices(
    private val logins: LoginStore = InMemoryLoginStore(),
    private val avatarStore: AvatarStore = EmptyAvatarStore,
    /** The device's sealed store of a name, such as the changes waiting for the server. */
    internal val sealedStore: (name: String) -> StringMapStore = { InMemoryStringMapStore() },
    private val io: CoroutineContext = Dispatchers.IO,
    /** The device's notifications and alarms; null where reminders are not built, such as on iOS. */
    private val reminderDevice: ReminderDevice? = null,
    /** What reminders and background work follow; connect it here once storage and the events exist. */
    private val sources: CalendarServices.() -> ReminderSources? = { null },
    createClient: () -> JmapClient = { JmapClient() },
) {
    private val client by lazy(createClient)
    internal val connections by lazy { JmapConnections(client, logins, io) }
    private val avatarImages by lazy { HttpAvatarImageLoader() }
    internal val avatars by lazy {
        AvatarService(
            JmapContactAvatarSource(connections, avatarImages),
            avatarImages,
            cacheConfig = AvatarCacheConfig(store = avatarStore),
        )
    }

    internal val accounts: AccountRepository by lazy {
        val lifecycles = listOf(avatars, shownReminders)
        JmapAccountRepository(client, connections, logins, CalendarAccountService, lifecycles)
    }

    private val shownReminders by lazy { ShownReminders(sealedStore("reminders")) }

    /** What background work keeps fresh and reminders read; null until both are connected. */
    val reminderSources: ReminderSources? by lazy { sources() }

    /** Reminders on this device; null without a device for them or [reminderSources]. */
    val reminders: Reminders? by lazy {
        val device = reminderDevice ?: return@lazy null
        reminderSources?.let { Reminders(it, device, shownReminders, io) }
    }

    /** Whether reminders can show, and when to ask for that. */
    val notifications = NotificationAccess()

    /** For work that outlives the screen it started on, such as taking a change back from its toast. */
    val work: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The toasts, which stay up while the activity is recreated. */
    internal val toasts = ToastState()

    /** Whether the app is on screen. */
    val visibility = CalendarVisibility()

    /** Says what became of the user's changes, with Undo for those that wait for it. */
    internal val changes by lazy { ChangeToasts(toasts, work, visibility.shown) }

    /** What the platform asks the app to open. */
    val requests = CalendarRequests()

    /** Whether the device has an account, which it says without asking a server. */
    suspend fun savedAccounts(): SavedAccounts =
        withContext(io) {
            try {
                if (logins.logins().isEmpty()) SavedAccounts.None else SavedAccounts.Some
            } catch (_: LoginStoreException) {
                SavedAccounts.Unreadable
            }
        }

    /**
     * The avatars of the user's own addresses. Calendar offers no setting to load pictures from
     * websites, so it never asks them.
     */
    internal fun ownAvatars(): JmapOwnAvatars = JmapOwnAvatars(connections, avatars) { AvatarOptions() }
}
