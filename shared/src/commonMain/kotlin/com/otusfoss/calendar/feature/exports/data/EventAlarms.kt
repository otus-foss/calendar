package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.EventAlert
import com.otusfoss.core.jmap.calendars.effectiveAlerts
import kotlinx.serialization.json.JsonObject

/**
 * The reminders of [event]. Those it takes from its calendar are written out, since the calendar's
 * settings do not come along.
 */
internal fun CalendarText.alarms(
    event: CalendarEvent,
    context: ExportContext,
) = event.effectiveAlerts(context.calendars).forEach { alarm(it, event, context.address) }

private fun CalendarText.alarm(
    alert: EventAlert,
    event: CalendarEvent,
    address: String?,
) {
    // Without a length the file has no end to count from, and the start is the same moment.
    val ends = !event.length?.text.isNullOrEmpty()
    val trigger = (alert.json["trigger"] as? JsonObject)?.let { triggerOf(it, ends) } ?: return
    val mailbox = address?.takeIf { alert.action == "email" }
    val title = event.title.ifBlank { "Reminder" }
    component("VALARM") {
        value("ACTION", if (mailbox == null) "DISPLAY" else "EMAIL")
        value("TRIGGER", trigger.value, trigger.parameter)
        text("DESCRIPTION", title)
        if (mailbox != null) {
            text("SUMMARY", title)
            uri("ATTENDEE", "mailto:$mailbox")
        }
        value("ACKNOWLEDGED", alert.json.moment("acknowledged")?.inUtc())
    }
}

private class Trigger(
    val value: String,
    val parameter: Parameter,
)

/** Null for a trigger that is neither a fixed time nor an offset. */
private fun triggerOf(
    trigger: JsonObject,
    ends: Boolean,
): Trigger? {
    val moment = trigger.moment("when")
    val offset = trigger.text("offset")
    val length = offset?.removePrefix("-")?.removePrefix("+")?.let(EventLength::parse)
    val sign = if (offset?.startsWith("-") == true) "-" else ""
    return when {
        moment != null -> Trigger(moment.inUtc(), Parameter("VALUE", "DATE-TIME"))
        length == null -> null
        length.text.isEmpty() -> Trigger("PT0S", relatedTo(trigger, ends))
        else -> Trigger(sign + length.text, relatedTo(trigger, ends))
    }
}

private fun relatedTo(
    trigger: JsonObject,
    ends: Boolean,
) = Parameter("RELATED", "END".takeIf { ends && trigger.text("relativeTo") == "end" })
