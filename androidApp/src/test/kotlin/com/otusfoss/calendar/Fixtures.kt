package com.otusfoss.calendar

import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.app.FirstRun
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.storage.inMemoryChoice
import io.ktor.client.engine.mock.MockEngine

/** Calendar against [server], with the accounts saved in [logins]. */
internal fun calendarServices(
    logins: LoginStore = InMemoryLoginStore(),
    server: MockEngine = fakeCalendarServer(),
) = CalendarServices(logins) { JmapClient(server) }

internal fun firstRunAhead() = FirstRun(inMemoryChoice())

internal fun firstRunDone() = FirstRun(inMemoryChoice("true"))

/** Alex's work and home accounts, as if signed in before. */
internal fun twoLogins(): LoginStore =
    InMemoryLoginStore().apply {
        listOf("studio", "home").forEach { domain ->
            val username = "alex@$domain.test"
            val url = "https://cal.$domain.test/.well-known/jmap"
            save(JmapLogin(domain, url, username, domain.replaceFirstChar { it.uppercase() }), PASSWORD)
        }
    }
