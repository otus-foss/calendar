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
import com.otusfoss.calendar.core.calendars.domain.withCalendars
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.domain.after
import com.otusfoss.calendar.core.events.domain.hasGuests
import com.otusfoss.calendar.core.settings.domain.SettingsRepository
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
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
) {
    /** The reminder a new event starts with. */
    internal val reminder: Duration? get() = settings.settings.value.reminder

    /** A new event from [start], else from the next full hour, in the calendar it goes to by default. */
    internal fun newForm(
        start: LocalDateTime?,
        known: List<CalendarAccount>,
    ): EventForm = EventForm.new(start ?: nextHour(), defaultCalendar(known), reminder)

    /**
     * Where a new event goes: the default of the account picked in the sidebar, else of any. An event
     * that [had] a calendar stays in its account, and so does one whose account is not [known] now.
     */
    internal fun defaultCalendar(
        known: List<CalendarAccount>,
        had: CalendarKey? = null,
    ): CalendarKey? {
        val choice = settings.settings.value.defaultCalendar
        val own = had?.account ?: account
        val picked = known.filter { it.key == own }
        val stays = had != null || (own != null && picked.isEmpty())
        return (picked.defaultCalendar(choice) ?: known.takeUnless { stays }?.defaultCalendar(choice))?.key
    }

    /** Whether other times of the series [key] is one of lie within a year of [day]. */
    internal suspend fun seriesGoesOn(
        key: OccurrenceKey,
        day: LocalDate,
    ): Boolean {
        val days = day.minus(1, DateTimeUnit.YEAR)..day.plus(1, DateTimeUnit.YEAR)
        return events.occurrences(days).first().any { it.key.event == key.event }
    }

    private fun nextHour(): LocalDateTime {
        val now = clock.now()
        return now.date.atTime(LocalTime(now.hour, 0)).after(1.hours)
    }
}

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
        val following: Boolean = true,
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

    /** Whether the event, or its date of a series, was deleted while its form was open; saving then makes it again. */
    private var gone by mutableStateOf(false)
    private var goneAlone = false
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
            val account = key?.event?.account.takeUnless { gone }
            return accounts
                .orEmpty()
                .filter { account == null || it.key == account }
                .map { found -> found.copy(calendars = found.calendars.filter { it.access.editEvents }) }
                .withCalendars
        }

    /** An existing event waits for its stored values, so a save never drops who is invited. */
    val canSave: Boolean get() = calendar?.access?.editEvents == true && (key == null || gone || stored != null)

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
                    val there = found?.takeUnless { draft?.wentWithSeries(it) == true }
                    // One time of a series that goes on comes back alone, so the series is not made twice.
                    val series = draft?.takeIf { there == null && it.repeats }
                    goneAlone = series != null && (found != null || sources.seriesGoesOn(key, series.opened.first))
                    gone = there == null
                    stored = there ?: stored
                    open()
                }
            }
        }
    }

    /** Applies one of the form's rules, such as `edit { movedTo(day) }`. */
    fun edit(change: EventForm.() -> EventForm) {
        draft = draft?.edited(change)
    }

    fun setAllDay(on: Boolean) = edit { withAllDay(on, sources.reminder) }

    /** The draft as text, empty while the form has not opened. */
    fun saved(): List<String> = draft?.encoded().orEmpty()

    /** Saves and leaves, first asking which events of a series a change is for. */
    fun save() {
        val current = draft ?: return
        if (!canSave) return
        when {
            key == null || gone -> finish(SeriesScope.All)
            !current.changed -> exits.leave()
            stored?.occurrence?.repeats == true -> question = current.scopeQuestion(stored?.hasGuests == true)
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
        val known = accounts ?: return
        if (draft == null) {
            draft =
                when (key) {
                    null -> FormDraft.starting(sources.newForm(start, known))
                    else -> stored?.let { FormDraft.editing(it) }
                }
        }
        // A form that makes an event can open before the calendars, and outlive the one it had.
        val writable = choices.calendars.map { it.key }
        if (key == null || gone) {
            draft = draft?.let { it.inOneOf(writable, sources.defaultCalendar(known, it.form.calendar)) }
        }
    }

    private fun finish(scope: SeriesScope) {
        val current = draft ?: return
        val calendar = current.form.calendar
        if (calendar == null || done) return
        done = true
        val made = if (gone) current.remade(calendar, goneAlone) else current.eventDraft(key, calendar, stored)
        exits.save(made, scope, current.encoded())
    }
}
