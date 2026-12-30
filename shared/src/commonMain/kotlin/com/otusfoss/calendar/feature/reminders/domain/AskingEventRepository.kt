package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult

/**
 * [events], which calls [onReminder] when the user saves an event that has a reminder. That is when
 * the app asks for permission to show it.
 */
class AskingEventRepository(
    private val events: EventRepository,
    private val onReminder: () -> Unit,
) : EventRepository by events {
    override suspend fun save(
        draft: EventDraft,
        scope: SeriesScope,
    ): ChangeResult {
        if (draft.reminders.isNotEmpty()) onReminder()
        return events.save(draft, scope)
    }
}
