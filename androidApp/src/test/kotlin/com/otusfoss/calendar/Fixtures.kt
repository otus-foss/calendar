package com.otusfoss.calendar

import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.app.FirstRun
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginOffers
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.storage.inMemoryChoice
import io.ktor.client.engine.mock.MockEngine

/** Calendar against [server], with the accounts saved in [logins]. */
internal fun calendarServices(
    logins: LoginStore = InMemoryLoginStore(),
    server: MockEngine = fakeCalendarServer(),
    mailLogins: LoginOffers? = null,
) = CalendarServices(logins, mailLogins) { JmapClient(server) }

/** Mail with an account for each of [usernames] on the calendar server, with one [password] and [name] for all. */
internal class MailLogins(
    private vararg val usernames: String,
    private val password: String? = PASSWORD,
    private val name: String? = null,
    private val pictures: List<ByteArray> = emptyList(),
) : LoginOffers {
    override suspend fun logins() =
        usernames.map { user ->
            val url = "https://cal.studio.test/.well-known/jmap"
            JmapLogin("$user $url", url, user, name ?: user)
        }

    override suspend fun password(id: String): String? = password

    /** [pictures] in the order of the accounts. */
    override suspend fun picture(id: String): ByteArray? = pictures.getOrNull(logins().indexOfFirst { it.id == id })
}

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
