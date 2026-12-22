package com.otusfoss.calendar.feature.invitations.presentation.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.calendars.presentation.components.CalendarPickSheet
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.presentation.formatEventDays
import com.otusfoss.calendar.core.events.presentation.formatRepeat
import com.otusfoss.calendar.core.events.presentation.formatTimes
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.feature.invitations.domain.answerCalendar
import com.otusfoss.calendar.feature.invitations.domain.calendarChoices
import com.otusfoss.calendar.feature.invitations.presentation.InvitationRead
import com.otusfoss.calendar.feature.invitations.presentation.InvitationShown
import com.otusfoss.calendar.feature.invitations.presentation.InvitationSources
import com.otusfoss.calendar.feature.invitations.presentation.InvitationState
import com.otusfoss.calendar.feature.invitations.presentation.components.AnswerBar
import com.otusfoss.calendar.feature.invitations.presentation.components.ClashingEvents
import com.otusfoss.calendar.feature.invitations.presentation.read
import com.otusfoss.calendar.feature.invitations.presentation.readInvitation
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.calendar.controls.elements.CalendarChip
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanelScope
import com.otusfoss.core.designsystem.shared.rows.components.DetailLine
import com.otusfoss.core.designsystem.shared.rows.components.DetailRows
import com.otusfoss.core.designsystem.shared.rows.components.RowDensity
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** One invitation of the list. It goes back once it is answered, or gone. */
@Composable
fun InvitationScreen(
    event: EventKey,
    sources: InvitationSources,
    onOpenClash: (Occurrence) -> Unit,
    clashActions: (Occurrence) -> List<UiAction>,
    onBack: () -> Unit,
) {
    val read = remember(sources, event) { sources.invitations.read(event) }
    OpenInvitation(event, read, sources, onOpenClash, clashActions, onBack)
}

/**
 * The same screen for the event page of someone else's event that the user may answer. The bar marks
 * the answer given, and choosing another one changes it.
 */
@Composable
fun InvitationOfEventScreen(
    occurrence: OccurrenceKey,
    sources: InvitationSources,
    onOpenClash: (Occurrence) -> Unit,
    clashActions: (Occurrence) -> List<UiAction>,
    onBack: () -> Unit,
) {
    val read = remember(sources, occurrence) { sources.events.readInvitation(occurrence) }
    OpenInvitation(occurrence.event, read, sources, onOpenClash, clashActions, onBack)
}

@Composable
private fun OpenInvitation(
    event: EventKey,
    flow: Flow<InvitationRead>,
    sources: InvitationSources,
    onOpenClash: (Occurrence) -> Unit,
    clashActions: (Occurrence) -> List<UiAction>,
    onBack: () -> Unit,
) {
    val read by flow.collectAsState(null)
    val accounts by sources.calendars.accounts.collectAsState()
    val shown = rememberLastShown(event, read)
    val occurrence = shown?.event?.occurrence
    val clashes = rememberClashes(sources.events, event, occurrence?.time)
    val leave by rememberUpdatedState(onBack)
    val state =
        remember(event) {
            InvitationState(
                send = { answer, calendar ->
                    sources.changes.answered(answer) { sources.invitations.answer(event, answer, calendar) }
                },
                leave = { leave() },
            )
        }
    val gone = read != null && read?.shown == null && accounts != null
    LaunchedEffect(gone) { if (gone) state.close() }
    var picked by rememberSaveable(event, stateSaver = PickedCalendarSaver) { mutableStateOf<CalendarKey?>(null) }
    var picking by rememberSaveable(event) { mutableStateOf(false) }
    val calendar = picked ?: occurrence?.let { answerCalendar(it, accounts.orEmpty()) }
    val choices = calendar?.let { calendarChoices(it, accounts.orEmpty()) }
    InvitationContent(
        shown = shown,
        calendar = accounts.orEmpty().find(calendar),
        onPickCalendar = choices?.let { { picking = true } },
        onAnswer = { answer ->
            if (calendar != null &&
                occurrence != null
            ) {
                state.answer(answer, calendar, shown.answer, occurrence.calendar)
            }
        },
        onBack = onBack,
    ) { ClashingEvents(clashes, accounts.orEmpty(), onOpenClash, clashActions) }
    if (picking && calendar != null && choices != null) {
        CalendarPickSheet("Calendar", listOf(choices), calendar, onPick = { picked = it }) { picking = false }
    }
}

/** The invitation read last, which stays on screen while the page slides away. */
@Composable
private fun rememberLastShown(
    event: EventKey,
    read: InvitationRead?,
): InvitationShown? {
    var last by remember(event) { mutableStateOf<InvitationShown?>(null) }
    val shown = read?.shown ?: last
    SideEffect { last = shown }
    return shown
}

/** What else the user has at the meeting's [time]. */
@Composable
private fun rememberClashes(
    events: EventRepository,
    event: EventKey,
    time: EventTime?,
): List<Occurrence> {
    val clashes by
        remember(time) { time?.let { events.clashes(it, except = event) } ?: flowOf(emptyList()) }
            .collectAsState(emptyList())
    return clashes
}

private val PickedCalendarSaver: Saver<CalendarKey?, List<String>> =
    Saver(
        save = { key -> key?.let { listOf(it.account.loginId, it.account.accountId, it.id) } },
        restore = { (login, account, id) -> CalendarKey(AccountKey(login, account), id) },
    )

/** [shown] is null until the event is read, and [onPickCalendar] when there is no other calendar. */
@Composable
private fun InvitationContent(
    shown: InvitationShown?,
    calendar: UserCalendar?,
    onPickCalendar: (() -> Unit)?,
    onAnswer: (Answer) -> Unit,
    onBack: () -> Unit,
    clashes: @Composable () -> Unit,
) {
    val bar: (@Composable () -> Unit)? = if (shown == null) null else ({ AnswerBar(shown.answer, onAnswer) })
    ActionBarHost(bar, Modifier.fillMaxSize()) { padding ->
        Subpage(
            shown?.event?.occurrence?.shownTitle ?: "Invitation",
            onBack,
            chips = calendar?.let { calendarChip(it, onPickCalendar) },
        ) {
            if (shown == null) return@Subpage
            DetailRows(invitationLines(shown, LocalDateFormatter.current), density = RowDensity.Regular)
            clashes()
            Spacer(Modifier.height(padding.calculateBottomPadding()))
        }
    }
}

private fun calendarChip(
    calendar: UserCalendar,
    onPick: (() -> Unit)?,
): @Composable ContextPanelScope.() -> Unit =
    {
        item("calendar") { CalendarChip(calendar.name, FolderColor.nearest(calendar.color), onClick = onPick) }
    }

private fun invitationLines(
    shown: InvitationShown,
    formatter: DateFormatter,
): List<DetailLine> {
    val event = shown.event
    val time = event.occurrence.time
    return listOfNotNull(
        shown.organizer?.let { line("From", it.label) },
        line("Date", formatter.formatEventDays(time)),
        if (time.allDay) null else line("Time", formatTimes(time)),
        event.occurrence.place
            ?.takeIf { it.isNotBlank() }
            ?.let { line("Location", it) },
        if (event.repeat == Repeat.Never) null else line("Repeat", formatter.formatRepeat(event.repeat)),
    )
}

private fun line(
    label: String,
    value: String,
): DetailLine = DetailLine(label) { Text(value) }
