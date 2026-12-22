package com.otusfoss.calendar.feature.event.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.calendars.domain.defaultCalendar
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.settings.domain.SettingsRepository
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/** What the event form reads from. */
class EventFormSources(
    val events: EventRepository,
    val calendars: CalendarRepository,
    val settings: SettingsRepository,
    val clock: DeviceClock,
    /** The account picked in the sidebar, whose default calendar a new event goes to; null for all. */
    val account: AccountKey? = null,
)

/** How the form is left: [leave] closes it, and [save] gets what it made and closes it too. */
class EventFormExits(
    val leave: () -> Unit,
    val save: (draft: EventDraft, scope: SeriesScope, form: List<String>) -> Unit,
)

/** What the form asks before it goes on. */
sealed interface FormQuestion {
    /** Which events of a series the change is for. */
    data class Scope(
        val onlyThis: Boolean,
    ) : FormQuestion

    data object Discard : FormQuestion
}

/**
 * The form of a new event from [start], or of the event at [key]. [restored] is what [saved] gave
 * before the screen was rebuilt, or before a refused save.
 */
class EventFormState(
    val key: OccurrenceKey?,
    private val start: LocalDateTime?,
    private val sources: EventFormSources,
    scope: CoroutineScope,
    private val exits: EventFormExits,
    restored: List<String> = emptyList(),
) {
    private var draft: FormDraft? by mutableStateOf(FormDraft.decoded(restored))
    private var accounts by mutableStateOf(sources.calendars.accounts.value)

    /** The event as it is stored now, which keeps what sync changes in fields the user leaves alone. */
    private var stored: EventDetails? by mutableStateOf(null)
    private var done = false

    var question: FormQuestion? by mutableStateOf(null)
        private set

    /** The values to show; null until the calendars and the event are known. */
    val form: EventForm? get() = draft?.form

    val calendar: UserCalendar?
        get() = accounts.orEmpty().find(form?.calendar)

    /** The calendars the event can go in; an existing event stays in its account. */
    val choices: List<CalendarAccount>
        get() {
            val account = key?.event?.account
            return accounts
                .orEmpty()
                .filter { account == null || it.key == account }
                .map { found -> found.copy(calendars = found.calendars.filter { it.access.editEvents }) }
                .filter { it.calendars.isNotEmpty() }
        }

    /** An existing event waits for its stored values, so a save never drops who is invited. */
    val canSave: Boolean get() = calendar?.access?.editEvents == true && (key == null || stored != null)

    val today: LocalDate get() = sources.clock.today()

    init {
        scope.launch {
            sources.calendars.accounts.collect {
                accounts = it
                open()
            }
        }
        if (key != null) {
            scope.launch {
                sources.events.event(key).collect { found ->
                    stored = found ?: stored
                    open()
                }
            }
        }
    }

    /** Applies one of the form's rules, such as `edit { movedTo(day) }`. */
    fun edit(change: EventForm.() -> EventForm) {
        draft = draft?.let { it.copy(form = it.form.change()) }
    }

    fun setAllDay(on: Boolean) = edit { withAllDay(on, defaultReminder()) }

    /** The draft as text, empty while the form has not opened. */
    fun saved(): List<String> = draft?.encoded().orEmpty()

    /** Saves and leaves, first asking which events of a series a change is for. */
    fun save() {
        val current = draft ?: return
        if (!canSave) return
        when {
            key == null -> finish(SeriesScope.All)
            !current.changed -> exits.leave()
            current.repeats -> question = FormQuestion.Scope(onlyThis = current.fitsOneEvent())
            else -> finish(SeriesScope.All)
        }
    }

    fun pickScope(scope: SeriesScope) = finish(scope)

    /** Leaves, first asking when that would lose a change. */
    fun back() {
        if (draft?.changed == true) question = FormQuestion.Discard else exits.leave()
    }

    fun discard() = exits.leave()

    fun dismiss() {
        question = null
    }

    private fun open() {
        if (draft != null) return
        val known = accounts ?: return
        draft = if (key == null) newDraft(known) else stored?.let(::editDraft)
    }

    private fun newDraft(known: List<CalendarAccount>): FormDraft {
        val choice = sources.settings.settings.value.defaultCalendar
        val picked = known.filter { it.key == sources.account }.defaultCalendar(choice)
        val calendar = picked ?: known.defaultCalendar(choice)
        return FormDraft.starting(EventForm.new(start ?: nextHour(), calendar?.key, defaultReminder()))
    }

    private fun editDraft(details: EventDetails): FormDraft =
        FormDraft.starting(EventForm.of(details), details.occurrence.repeats)

    private fun nextHour(): LocalDateTime {
        val now = sources.clock.now()
        return EventForm.later(now.date.atTime(LocalTime(now.hour, 0)), 1.hours)
    }

    private fun defaultReminder(): Duration? = sources.settings.settings.value.reminder

    /** The rule belongs to the series, one event cannot move calendars, and keeps no reminder of its own. */
    private fun FormDraft.fitsOneEvent(): Boolean =
        form.repeat == opened.repeat && form.calendar == opened.calendar && form.reminders == opened.reminders

    private fun finish(scope: SeriesScope) {
        val current = draft ?: return
        val calendar = current.form.calendar ?: return
        if (done) return
        done = true
        exits.save(current.toEventDraft(calendar), scope, current.encoded())
    }

    /** What to save: the form's changes over the event as it is stored now. */
    private fun FormDraft.toEventDraft(picked: CalendarKey): EventDraft {
        val before = stored?.toDraft()
        val title = form.title.trim()
        val place = form.place.trim()
        if (before == null) {
            return EventDraft(key, picked, title, form.time, place, form.repeat, form.reminders)
        }
        return before.copy(
            calendar = if (form.calendar == opened.calendar) before.calendar else picked,
            title = if (form.title == opened.title) before.title else title,
            time = if (form.time == opened.time) before.time else form.time,
            place = if (form.place == opened.place) before.place else place,
            repeat = if (form.repeat == opened.repeat) before.repeat else form.repeat,
            reminders = if (form.reminders == opened.reminders) before.reminders else form.reminders,
        )
    }
}
