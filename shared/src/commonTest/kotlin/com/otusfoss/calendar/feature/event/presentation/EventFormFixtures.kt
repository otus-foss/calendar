package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.events.data.EventsDevice
import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.data.changeDate
import com.otusfoss.calendar.core.events.data.flag
import com.otusfoss.calendar.core.events.data.listed
import com.otusfoss.calendar.core.events.data.rule
import com.otusfoss.calendar.core.events.data.stored
import com.otusfoss.calendar.core.events.data.text
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.settings.data.StoredSettingsRepository
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.storage.InMemoryStringMapStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The form of one event of [events], with what it asked to save. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class OpenForm(
    val events: EventsDevice = EventsDevice(),
) {
    val server = events.server
    lateinit var repository: StoredEventRepository
    private val saved = mutableListOf<Pair<EventDraft, SeriesScope>>()

    suspend fun TestScope.synced(event: JsonObject) {
        server.putEvent(event, "s")
        repository = with(events) { synced() }
    }

    fun TestScope.form(
        key: OccurrenceKey,
        restored: List<String> = emptyList(),
    ): EventFormState {
        val calendars = StoredCalendarRepository(events.calendars, backgroundScope)
        val settings = StoredSettingsRepository(InMemoryStringMapStore())
        val sources = EventFormSources(repository, calendars, settings, DeviceClock { events.zone })
        val exits = EventFormExits({}) { draft, scope, _ -> saved.add(draft to scope) }
        return EventFormState(key, null, sources, backgroundScope, exits, restored).also { runCurrent() }
    }

    /** What another device did arrives. */
    suspend fun TestScope.arrives() {
        events.calendars.sync.refresh()
        runCurrent()
    }

    suspend fun send() {
        val (draft, scope) = saved.single()
        repository.save(draft, scope)
    }
}

/** A weekly series on Wednesdays from 14 October at 09:30. */
internal fun standup(vararg extra: Pair<String, JsonElement>): JsonObject =
    stored("Standup", extra = arrayOf(rule("weekly"), *extra))

internal fun related(
    uid: String,
    kind: String,
): Pair<String, JsonElement> =
    "relatedTo" to
        JsonObject(
            mapOf(
                uid to
                    JsonObject(
                        mapOf("@type" to text("Relation"), "relation" to JsonObject(mapOf(kind to flag(true)))),
                    ),
            ),
        )

internal val OpenForm.titles: List<String> get() = server.titles()

internal suspend fun OpenForm.rows(): List<String> =
    repository.listed().map { "${it.time.start.date.day} ${it.time.start.time} ${it.title}" }

internal suspend fun OpenForm.exclude(date: String) =
    server.changeDate(
        "s",
        date,
        JsonObject(
            mapOf("excluded" to flag(true)),
        ),
    )
