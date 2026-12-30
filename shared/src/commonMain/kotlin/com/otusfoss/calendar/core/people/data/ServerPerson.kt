package com.otusfoss.calendar.core.people.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapLoginAccount
import com.otusfoss.core.jmap.calendars.Principal
import com.otusfoss.core.jmap.calendars.PrincipalType
import com.otusfoss.core.jmap.contacts.ContactCardType
import com.otusfoss.core.jscontact.Card
import kotlinx.serialization.Serializable

/** Someone a server knows, as the device keeps them. */
@Serializable
internal data class ServerPerson(
    val email: String,
    val name: String? = null,
    /** Whether an address book has them; otherwise the server's directory does. */
    val contact: Boolean = false,
)

/** The addresses on the contact cards of this account's address books (RFC 9610). */
internal suspend fun JmapLoginAccount.contactPeople(): List<ServerPerson> =
    unlessRefused { objects(ContactCardType, MOST_CARDS, CARD_PROPERTIES) }
        .flatMap { card ->
            card.emails
                .orEmpty()
                .values
                .map { ServerPerson(it.address.trim(), card.shownName, contact = true) }
        }.filter { it.email.isNotEmpty() }

/**
 * The principals the user may see: everyone where the server lets people look each other up, else
 * those who share something with them.
 */
internal suspend fun JmapLoginAccount.principalPeople(): List<ServerPerson> =
    unlessRefused { principals() }.mapNotNull { principal ->
        val address =
            (principal.capabilities.calendars?.calendarAddress ?: principal.email)
                ?.removePrefix("mailto:")
                ?.ifBlank { null }
        address?.let { ServerPerson(it, principal.personName) }
    }

private suspend fun JmapLoginAccount.principals(): List<Principal> =
    try {
        connection.call(GetMethod(PrincipalType, id)).list
    } catch (error: JmapException.MethodError) {
        // A directory too large for one get is read in parts.
        if (error.type != "requestTooLarge") throw error
        objects(PrincipalType, MOST_PRINCIPALS)
    }

private val Card.shownName: String?
    get() =
        name?.full?.ifBlank { null }
            ?: name
                ?.components
                .orEmpty()
                .filter { it.kind.value != "separator" }
                .joinToString(" ") { it.value }
                .ifBlank { null }

/** Stalwart keeps a person's name in `description`, and their address in `name`. */
private val Principal.personName: String?
    get() = description?.ifBlank { null } ?: name.takeUnless { it.isBlank() || '@' in it }

private val CARD_PROPERTIES = listOf("id", "name", "emails")
private const val MOST_CARDS = 2_000
private const val MOST_PRINCIPALS = 2_000
