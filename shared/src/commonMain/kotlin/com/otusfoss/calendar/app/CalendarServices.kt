package com.otusfoss.calendar.app

import com.otusfoss.calendar.app.pages.RefusedFormPage
import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.events.data.EventMoves
import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.data.StoredEventSearch
import com.otusfoss.calendar.core.events.data.invitations.StoredInvitationRepository
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.EventSearch
import com.otusfoss.calendar.core.events.domain.InvitationRepository
import com.otusfoss.calendar.core.people.data.DevicePeopleSearch
import com.otusfoss.calendar.core.people.data.JmapAvailabilitySource
import com.otusfoss.calendar.core.people.data.ServerPeople
import com.otusfoss.calendar.core.people.domain.AvailabilitySource
import com.otusfoss.calendar.core.people.domain.PeopleSearch
import com.otusfoss.calendar.core.settings.data.StoredSettingsRepository
import com.otusfoss.calendar.core.settings.domain.DefaultCalendarPick
import com.otusfoss.calendar.core.settings.domain.SettingsRepository
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.data.unreadAccounts
import com.otusfoss.calendar.core.sync.domain.CalendarSync
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.feature.event.presentation.EventSaving
import com.otusfoss.calendar.feature.exports.data.DeviceCalendarExporter
import com.otusfoss.calendar.feature.exports.domain.CalendarFileSaver
import com.otusfoss.calendar.feature.exports.presentation.ExportState
import com.otusfoss.calendar.feature.imports.data.JmapCalendarImporter
import com.otusfoss.calendar.feature.imports.data.readFiles
import com.otusfoss.calendar.feature.imports.domain.CalendarFilePicker
import com.otusfoss.calendar.feature.imports.presentation.ImportState
import com.otusfoss.calendar.feature.reminders.domain.AskingEventRepository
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
import com.otusfoss.core.avatar.PublicSuffixDomainResolver
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.LoginOffers
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.settings.data.GitHubContributors
import com.otusfoss.core.settings.domain.ContributorSource
import com.otusfoss.core.settings.presentation.ContributorsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
 * Repositories go here, each a `lazy` property. What Calendar shows and changes goes through
 * [deviceCalendars]; what else keeps data for a login joins the lifecycles of [accounts], so
 * removing the account clears it.
 */
class CalendarServices(
    private val logins: LoginStore = InMemoryLoginStore(),
    /** Mail's logins, which the first run offers to copy; null where apps can't ask each other, such as on iOS. */
    internal val mailLogins: LoginOffers? = null,
    private val avatarStore: AvatarStore = EmptyAvatarStore,
    private val stores: CalendarDeviceStores = CalendarDeviceStores(),
    private val io: CoroutineContext = Dispatchers.IO,
    /** Where sync and the change queue do their heavy work; tests keep it on their own thread. */
    private val computing: CoroutineContext = Dispatchers.Default,
    /** The device's notifications and alarms; null where reminders are not built, such as on iOS. */
    private val reminderDevice: ReminderDevice? = null,
    /** What reminders and background work follow in place of the device's calendars, for tests. */
    private val sources: ReminderSources? = null,
    /** The device's file picker; null keeps the button for imports away. */
    private val filePicker: CalendarFilePicker? = null,
    /** The device's save dialog; null keeps the export away. */
    private val fileSaver: CalendarFileSaver? = null,
    /** Has the platform send later what a send left waiting. */
    private val wakeSend: () -> Unit = {},
    /** Makes the source of the people on the Contributors page, once that page opens. */
    private val createContributors: () -> ContributorSource = { GitHubContributors() },
    createClient: () -> JmapClient = { JmapClient() },
) {
    private val client by lazy(createClient)
    internal val connections by lazy { JmapConnections(client, logins, io) }
    private val avatarImages by lazy { HttpAvatarImageLoader() }
    internal val avatars by lazy {
        AvatarService(
            JmapContactAvatarSource(connections, avatarImages),
            avatarImages,
            domains = PublicSuffixDomainResolver(),
            cacheConfig = AvatarCacheConfig(store = avatarStore),
        )
    }

    internal val accounts: AccountRepository by lazy {
        // Reminders forget through a check where there are any, so none runs across a removal.
        val lifecycles = listOf(deviceCalendars, avatars, reminders ?: shownReminders, serverPeople)
        val removals = stores.sealed("removals", true)
        JmapAccountRepository(client, connections, logins, CalendarAccountService, lifecycles, io, removals = removals)
    }

    /** The device's copy of the calendars, its sync, and the queue of changes; see docs/storage.md. */
    private val deviceCalendars by lazy {
        DeviceCalendars(connections, stores.cache, stores.sealed, work, io, computing, wakeSend)
    }

    /** Whether a change waits to reach its server, for the app that leaves the screen. */
    val changesWait: Boolean get() = deviceCalendars.hasWaiting

    /** How many changes of the login [loginId] never reached its server. */
    internal suspend fun waitingChanges(loginId: String): Int = deviceCalendars.waitingCount(loginId)

    internal val sync: CalendarSync get() = deviceCalendars.sync
    internal val calendars: CalendarRepository by lazy { StoredCalendarRepository(deviceCalendars, work) }
    internal val settings: SettingsRepository by lazy { StoredSettingsRepository(stores.settings) }

    /** Where edits took the events that open pages show. [App] saves it with the pages. */
    internal val moves = EventMoves()

    /** The events; saving one with a reminder asks for the permission to show it. */
    internal val events: EventRepository by lazy {
        val stored = StoredEventRepository(deviceCalendars, work = computing, moves = moves)
        AskingEventRepository(stored, notifications::ask)
    }
    internal val eventSearch: EventSearch by lazy { StoredEventSearch(deviceCalendars, work = computing) }
    internal val invitations: InvitationRepository by lazy {
        StoredInvitationRepository(deviceCalendars.events, calendars, { events.event(it) }, work = computing)
    }
    internal val people: PeopleSearch by lazy {
        DevicePeopleSearch(deviceCalendars.events, calendars, serverPeople::all, serverPeople::logins, work = computing)
    }
    internal val availability: AvailabilitySource by lazy { JmapAvailabilitySource(connections) }

    private val serverPeople by lazy {
        ServerPeople(connections, stores.sealed("people", false), work, computing)
    }

    private val shownReminders by lazy { ShownReminders(stores.sealed("reminders", false)) }

    /** What background work keeps fresh and reminders read. */
    val reminderSources: ReminderSources by lazy {
        val device = deviceCalendars
        sources ?: ReminderSources(events, sync, device::isAllRead, device::unreadAccounts, device::sendWaiting)
    }

    /** Reminders on this device; null without a device for them. */
    val reminders: Reminders? by lazy {
        reminderDevice?.let { Reminders(reminderSources, it, shownReminders, io) }
    }

    /** Whether reminders can show, and when to ask for that. */
    val notifications = NotificationAccess()

    /** For work that outlives the screen it started on, such as taking a change back from its toast. */
    val work: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The toasts, which stay up while the activity is recreated. */
    internal val toasts = ToastState()

    /** Whether the app is on screen. */
    val visibility = CalendarVisibility()

    /** The default calendar the user picks, kept in step with its server's answer. */
    internal val defaultCalendar by lazy { DefaultCalendarPick(settings, calendars) }

    /** Saves the event form and offers it again when the event could not be saved. */
    internal val eventSaving by lazy {
        EventSaving(events, deviceCalendars.refusedForms, toasts, work, RefusedFormPage::ask)
    }

    /** Says what became of the user's changes, with Undo for those that wait for it. */
    internal val changes by lazy {
        // Followed from the start, so a default the server turns down later is taken back too.
        work.launch { defaultCalendar.follow() }
        work.launch { eventSaving.offerRefused() }
        ChangeToasts(toasts, work, visibility.shown, deviceCalendars.refusals)
    }

    /** Imports from calendar files, which the platform also opens here when another app hands one over. */
    val imports by lazy {
        val importer = JmapCalendarImporter(deviceCalendars, computing)
        ImportState(importer, calendars, sync, toasts, work, filePicker) { withContext(computing) { readFiles(it) } }
    }

    /** Exports calendars into files the user saves. */
    internal val exports by lazy {
        ExportState(DeviceCalendarExporter(deviceCalendars, work = computing), toasts, work, fileSaver)
    }

    /** The people who contributed to Otus, read from GitHub once their page opens. */
    internal val contributors by lazy { ContributorsState(createContributors(), work) }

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
     * websites, so it asks one only for an address whose avatar is set to its website icon.
     */
    internal fun ownAvatars(): JmapOwnAvatars = JmapOwnAvatars(connections, avatars) { AvatarOptions() }
}
