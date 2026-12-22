package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.people.domain.Person

/**
 * The people to invite after the user changed the list they [opened] into [picked]. Only what they
 * added and removed applies to the [current] list, so an invitation sent or taken back elsewhere
 * meanwhile stays that way.
 */
fun applyInviteChanges(
    current: List<Person>,
    opened: List<Person>,
    picked: List<Person>,
): List<Person> {
    val kept = picked.addresses()
    val removed = opened.addresses() - kept
    val before = opened.addresses()
    val added = picked.filterNot { it.address in before }
    return (current.filterNot { it.address in removed } + added).distinctBy { it.address }
}

private fun List<Person>.addresses(): Set<String> = map { it.address }.toSet()

private val Person.address: String get() = email.lowercase()
