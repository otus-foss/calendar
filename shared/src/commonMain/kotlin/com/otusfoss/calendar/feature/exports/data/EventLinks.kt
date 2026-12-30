package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.text
import kotlinx.serialization.json.JsonObject

/**
 * The event's links, each as the property that fits what it is for (JSCalendar to iCalendar, section
 * 3.4). A file that is only on the calendar server has no address and stays out.
 */
internal fun CalendarText.links(event: JsonObject) {
    val links = event.objects("links").values
    val page = links.firstOrNull { it.text(REL) == "describedby" && it.text(HREF)?.isUri() == true }
    uri("URL", page?.text(HREF))
    links.filter { it !== page }.forEach(::link)
}

private fun CalendarText.link(link: JsonObject) {
    val address = link.text(HREF)
    val type = Parameter("FMTTYPE", link.text("contentType"))
    val title = link.text("title")
    when (val relation = link.text(REL)) {
        "enclosure" -> {
            uri(
                "ATTACH",
                address,
                type,
                Parameter("FILENAME", title),
                Parameter("SIZE", link.number("size")?.toString()),
            )
        }

        "icon" -> {
            val display = Parameter("DISPLAY", link.members("display").mapNotNull(String::keyword))
            uri("IMAGE", address, Parameter("VALUE", "URI"), type, display, Parameter("FILENAME", title))
        }

        else -> {
            uri(
                "LINK",
                address,
                Parameter("VALUE", "URI"),
                Parameter("LINKREL", relation),
                type,
                Parameter("LABEL", title),
            )
        }
    }
}

private const val HREF = "href"
private const val REL = "rel"
