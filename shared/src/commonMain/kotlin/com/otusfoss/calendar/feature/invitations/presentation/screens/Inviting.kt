package com.otusfoss.calendar.feature.invitations.presentation.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.presentation.components.ScopeSheet
import com.otusfoss.calendar.core.events.presentation.formatShortDay
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.AvailabilitySource
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.presentation.Refusal
import com.otusfoss.calendar.feature.invitations.domain.after
import com.otusfoss.calendar.feature.invitations.domain.attendance
import com.otusfoss.calendar.feature.invitations.domain.freeTimes
import com.otusfoss.calendar.feature.invitations.domain.ownBusyTimes
import com.otusfoss.calendar.feature.invitations.domain.without
import com.otusfoss.calendar.feature.invitations.presentation.InvitePeopleState
import com.otusfoss.calendar.feature.invitations.presentation.InviteSources
import com.otusfoss.calendar.feature.invitations.presentation.Names
import com.otusfoss.calendar.feature.invitations.presentation.StatusLine
import com.otusfoss.calendar.feature.invitations.presentation.availabilityDetail
import com.otusfoss.calendar.feature.invitations.presentation.components.DayOfPeople
import com.otusfoss.calendar.feature.invitations.presentation.components.TimesView
import com.otusfoss.calendar.feature.invitations.presentation.components.ToLine
import com.otusfoss.calendar.feature.invitations.presentation.components.availabilityColumns
import com.otusfoss.calendar.feature.invitations.presentation.inviteLine
import com.otusfoss.calendar.feature.invitations.presentation.proposedTime
import com.otusfoss.calendar.feature.invitations.presentation.sendLabel
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_schedule
import com.otusfoss.core.designsystem.resources.symbol_send
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlin.time.Duration.Companion.seconds

/** How long a server may take to say when people are busy before they count as unknown. */
private val ASKING_TIME = 5.seconds
private const val SEARCH_DAYS = 14

/** How far above the meeting the day opens. */
private const val HOURS_ABOVE = 2

@Composable
internal fun rememberInviteState(details: EventDetails): InvitePeopleState =
    rememberSaveable(details.occurrence.key, saver = InvitePeopleState.Saver) {
        InvitePeopleState(details.invited())
    }

private fun EventDetails.invited(): List<Person> = people.filterNot { it.me || it.organizer }.map { it.person }

/** The page of a read event: the "To" line, or everyone's times. */
@Composable
internal fun Inviting(
    details: EventDetails,
    state: InvitePeopleState,
    sources: InviteSources,
    openedAt: String,
    onBack: () -> Unit,
) {
    val event = details.occurrence
    val now = LocalDateTime.parse(openedAt)
    val days = searchDays(event.time, now.date)
    val occurrences by remember(sources, days) { sources.events.occurrences(days) }.collectAsState(emptyList())
    val asked = rememberAvailability(sources.availability, state.people, days, event.key.event.account)
    val invited = details.invited()
    val meeting = occurrences.filter { it.key.event == event.key.event }.map { it.time }.toSet() + event.time
    val known = asked.orEmpty().without(meeting, invited.toSet())
    val own = ownBusyTimes(occurrences, event.key.event)
    val time = state.moved ?: event.time
    val at = attendance(time, own, state.people, known)
    val names = Names(state.people)
    val formatter = LocalDateFormatter.current
    val day = { date: LocalDate -> formatter.formatShortDay(date) }
    val busy = own + known.values.filterIsInstance<Availability.Known>().flatMap { it.times }
    val free = freeTimes(event.time, busy, now)
    val next = if (at.someoneBusy || state.moved != null) free else null
    val noneFree = next != null && next.firstOrNull() == null

    var sent by remember { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val send = { scope: SeriesScope ->
        if (!sent) {
            sent = true
            val draft = details.draft(state.moved ?: event.time, state.people)
            sources.changes.submit(Refusal.SendInvites) { sources.events.save(draft, scope) }
            sources.changes.toasts.show(ToastMessage("Invites sent"))
            onBack()
        }
    }
    val unchanged = state.people.toSet() == invited.toSet() && state.moved == null && state.typed.isBlank()
    val bar: @Composable (String) -> Unit = { label ->
        val action =
            UiAction(label, Res.drawable.symbol_send, enabled = !unchanged && asked != null) {
                state.commit()
                if (event.repeats) asking = true else send(SeriesScope.All)
            }
        ActionBar(BarAction(action))
    }

    if (state.showingTimes) {
        val detail = if (noneFree) "No free time in the next two weeks" else availabilityDetail(at, names)
        TimesView(
            status = StatusLine(proposedTime(event.time, time, day), detail.takeIf { asked != null }),
            shown =
                DayOfPeople(
                    day = time.start.date,
                    columns =
                        availabilityColumns(
                            time.start.date,
                            occurrences.filter {
                                it.key.event != event.key.event
                            },
                            state.people,
                            known,
                            names,
                        ),
                    outline = if (time.allDay) null else time.start..time.end,
                    opensAt = LocalTime((event.time.start.hour - HOURS_ABOVE).coerceAtLeast(0), minute = 0),
                ),
            onNextFree = next?.takeUnless { noneFree }?.let { { state.moved = it.after(time) ?: state.moved } },
            onBack = state::closeTimes,
        ) { bar(sendLabel(event.time, time, at.someoneBusy, day)) }
    } else {
        ActionBarHost({ bar("Send invites") }, Modifier.fillMaxSize()) { padding ->
            Subpage("Invite people", onBack) {
                ToLine(state, sources.people)
                Collapsible(state.people.isNotEmpty()) {
                    TimesLine(inviteLine(at, names).takeIf { asked != null }, state::showTimes)
                }
                Spacer(Modifier.height(padding.calculateBottomPadding()))
            }
        }
    }
    if (asking) ScopeSheet("Save changes to", onPick = send, onDismiss = { asking = false })
    LaunchedEffect(state.people.isEmpty()) { if (state.people.isEmpty()) state.moved = null }
}

/** Who can make it. Until the servers answer it keeps its room and says nothing. */
@Composable
private fun TimesLine(
    line: StatusLine?,
    onSeeTimes: () -> Unit,
) {
    val shown by animateFloatAsState(if (line == null) 0f else 1f, motionTween(), label = "Who is free")
    SettingRow(
        title = line?.title ?: " ",
        onClick = null,
        modifier = Modifier.alpha(shown),
        description = if (line == null) " " else line.detail,
        icon = Res.drawable.symbol_schedule,
    ) { if (line != null) ValueButton("See times", "See times", onSeeTimes) }
}

/** The days shown and searched: the event's, and two weeks from it, or from today for a past one. */
private fun searchDays(
    time: EventTime,
    today: LocalDate,
): LocalDateRange = minOf(time.start.date, today)..maxOf(time.lastDay, today).plus(DatePeriod(days = SEARCH_DAYS))

/** When each of [people] is busy over [days]; null while someone is still being asked about. */
@Composable
private fun rememberAvailability(
    source: AvailabilitySource,
    people: List<Person>,
    days: LocalDateRange,
    account: AccountKey,
): Map<Person, Availability>? {
    var known by remember(days, account) { mutableStateOf<Map<Person, Availability>>(emptyMap()) }
    LaunchedEffect(source, people, days, account) {
        val missing = people - known.keys
        if (missing.isEmpty()) return@LaunchedEffect
        val answered = withTimeoutOrNull(ASKING_TIME) { source.of(missing, days, account) }.orEmpty()
        known = known + missing.associateWith { answered[it] ?: Availability.Unknown }
    }
    return known.takeIf { it.keys.containsAll(people) }
}

private fun EventDetails.draft(
    time: EventTime,
    people: List<Person>,
): EventDraft =
    EventDraft(
        key = occurrence.key,
        calendar = occurrence.calendar,
        title = occurrence.title,
        time = time,
        place = occurrence.place.orEmpty(),
        repeat = repeat,
        reminders = reminders,
        people = people,
    )
