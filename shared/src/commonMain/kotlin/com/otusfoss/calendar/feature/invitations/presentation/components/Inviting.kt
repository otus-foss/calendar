package com.otusfoss.calendar.feature.invitations.presentation.components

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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.presentation.components.ScopeSheet
import com.otusfoss.calendar.core.events.presentation.formatShortDay
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.AvailabilitySource
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.presentation.Refusal
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.presentation.DayOfPeople
import com.otusfoss.calendar.feature.invitations.presentation.InvitePeopleState
import com.otusfoss.calendar.feature.invitations.presentation.InviteSources
import com.otusfoss.calendar.feature.invitations.presentation.Meeting
import com.otusfoss.calendar.feature.invitations.presentation.SendInvites
import com.otusfoss.calendar.feature.invitations.presentation.SendWords
import com.otusfoss.calendar.feature.invitations.presentation.StatusLine
import com.otusfoss.calendar.feature.invitations.presentation.availabilityDetail
import com.otusfoss.calendar.feature.invitations.presentation.inviteLine
import com.otusfoss.calendar.feature.invitations.presentation.invited
import com.otusfoss.calendar.feature.invitations.presentation.proposedTime
import com.otusfoss.calendar.feature.invitations.presentation.sendContext
import com.otusfoss.calendar.feature.invitations.presentation.sendWords
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_schedule
import com.otusfoss.core.designsystem.resources.symbol_send
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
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

/** The page of a read event: the "To" line, or everyone's times. Sending leaves it. */
@Composable
internal fun Inviting(
    details: EventDetails,
    state: InvitePeopleState,
    sources: InviteSources,
    clock: DeviceClock,
    onBack: () -> Unit,
) {
    val meeting = rememberMeeting(details, state, sources, clock)
    val send = rememberSend(meeting, sources, onBack)
    val bar: @Composable (SendWords) -> Unit = { words -> SendBar(words, meeting, send) }
    if (state.showingTimes) TimesPage(meeting, bar) else ToPage(meeting, sources, onBack) { bar(SendInvites) }
    LaunchedEffect(state.people.isEmpty()) { if (state.people.isEmpty()) state.moved = null }
}

@Composable
private fun rememberMeeting(
    details: EventDetails,
    state: InvitePeopleState,
    sources: InviteSources,
    clock: DeviceClock,
): Meeting {
    val event = details.occurrence
    val days = searchDays(event.time, clock.today())
    val occurrences by remember(sources, days) { sources.events.occurrences(days) }.collectAsState(emptyList())
    val asked = rememberAvailability(sources.availability, state.people, days, event.key.event.account)
    return Meeting(details, state, occurrences, asked, clock)
}

/** Sends once, after asking a series which of its events to change. */
@Composable
private fun rememberSend(
    meeting: Meeting,
    sources: InviteSources,
    onSent: () -> Unit,
): () -> Unit {
    var sent by remember { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val current by rememberUpdatedState(meeting)
    val send = { scope: SeriesScope ->
        if (!sent) {
            sent = true
            val draft = current.draft()
            val invites = current.invites
            val refusal = if (invites) Refusal.SendInvites else Refusal.SaveEvent
            val success = "Invites sent".takeIf { current.delivers }
            sources.changes.submit(refusal, success) { sources.events.save(draft, scope) }
            onSent()
        }
    }
    if (asking) ScopeSheet("Save changes to", onPick = send, onDismiss = { asking = false })
    return {
        meeting.state.commit()
        if (meeting.event.repeats) asking = true else send(SeriesScope.All)
    }
}

/** Sends, as [words] say, and names who to. Taking people off the meeting saves, like the form. */
@Composable
private fun SendBar(
    words: SendWords,
    meeting: Meeting,
    onSend: () -> Unit,
) {
    val said = if (meeting.onlyRemoves) "Save" else words.label
    val icon = if (meeting.onlyRemoves) Res.drawable.symbol_check else Res.drawable.symbol_send
    ActionBar(
        BarAction(UiAction(said, icon, enabled = meeting.canSend, onClick = onSend)),
        context = if (meeting.onlyRemoves) null else meeting.sendContext(words),
    )
}

@Composable
private fun ToPage(
    meeting: Meeting,
    sources: InviteSources,
    onBack: () -> Unit,
    bar: @Composable () -> Unit,
) {
    val state = meeting.state
    ActionBarHost(bar, Modifier.fillMaxSize()) { padding ->
        Subpage("Invite people", onBack) {
            ToLine(state, sources.people)
            Collapsible(state.people.isNotEmpty()) {
                val line = inviteLine(meeting.attendance, meeting.names)
                TimesLine(line.takeIf { meeting.answered }, state::showTimes)
            }
            Spacer(Modifier.height(padding.calculateBottomPadding()))
        }
    }
}

@Composable
private fun TimesPage(
    meeting: Meeting,
    bar: @Composable (SendWords) -> Unit,
) {
    val formatter = LocalDateFormatter.current
    val day = { date: LocalDate -> formatter.formatShortDay(date) }
    val original = meeting.event.time
    val time = meeting.time
    val detail =
        if (meeting.noneFree) {
            "No free time in the next two weeks"
        } else {
            availabilityDetail(meeting.attendance, meeting.names)
        }
    val moveToFree = { meeting.state.moved = meeting.nextFree ?: meeting.state.moved }
    TimesView(
        status = StatusLine(proposedTime(original, time, day), detail.takeIf { meeting.answered }),
        shown =
            DayOfPeople(
                day = time.start.date,
                columns = meeting.columns(formatter),
                outline = if (time.allDay) null else time.start..time.end,
                opensAt = LocalTime((original.start.hour - HOURS_ABOVE).coerceAtLeast(0), minute = 0),
            ),
        onNextFree = moveToFree.takeIf { meeting.nextFree != null },
        onBack = meeting.state::closeTimes,
    ) { bar(sendWords(original, time, meeting.attendance.someoneBusy, day)) }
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
        modifier = Modifier.alpha(shown).saidAsItChanges(),
        description = if (line == null) " " else line.detail,
        icon = Res.drawable.symbol_schedule,
    ) { if (line != null) ValueButton("See times", "See times", onSeeTimes) }
}

/**
 * The days shown and searched: from the event's, to two weeks from it, or from today for a past one.
 * No day before it is asked for, since a server answers only for about a year at once.
 */
internal fun searchDays(
    time: EventTime,
    today: LocalDate,
): LocalDateRange = time.start.date..maxOf(time.lastDay, today).plus(DatePeriod(days = SEARCH_DAYS))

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
