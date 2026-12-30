package com.otusfoss.calendar.core.people.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapLoginAccount
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.anyOf
import com.otusfoss.core.jmap.calendars.BusyPeriod
import com.otusfoss.core.jmap.calendars.GetAvailabilityMethod
import com.otusfoss.core.jmap.calendars.Principal
import com.otusfoss.core.jmap.calendars.PrincipalType
import com.otusfoss.core.jmap.calendars.principalEmailFilter
import com.otusfoss.core.jmap.getFound
import kotlin.time.Instant

/**
 * When the people with [addresses] are busy, asked in as few requests as the server takes: one to
 * find their principals, one for their times. Null for an address without a principal the user may
 * ask about, or whose times the server refuses.
 */
internal suspend fun JmapLoginAccount.availability(
    addresses: List<String>,
    from: Instant,
    until: Instant,
): Map<String, List<BusyPeriod>?> {
    val principals = principalsWith(addresses)
    val askable =
        addresses.mapNotNull { address ->
            principals
                .firstOrNull { it.hasAddress(address) }
                ?.takeIf { it.capabilities.calendars?.mayGetAvailability == true }
                ?.let { address to it.id }
        }
    val told = askable.chunked(session.callBatch).flatMap { times(it, from, until) }
    return addresses.associateWith<String, List<BusyPeriod>?> { null } + told
}

private suspend fun JmapLoginAccount.times(
    principals: List<Pair<String, String>>,
    from: Instant,
    until: Instant,
): List<Pair<String, List<BusyPeriod>?>> {
    lateinit var calls: List<Pair<String, JmapCall<List<BusyPeriod>>>>
    val response =
        connection.send {
            calls =
                principals.map { (address, principal) ->
                    address to call(GetAvailabilityMethod(id, principal, from, until))
                }
        }
    return calls.map { (address, call) -> address to response.unlessFailed(call) }
}

private fun JmapResponse.unlessFailed(call: JmapCall<List<BusyPeriod>>): List<BusyPeriod>? =
    try {
        get(call)
    } catch (expected: JmapException.MethodError) {
        null
    }

/**
 * The principals with one of [addresses]. Where the server will not look people up, which is how
 * Stalwart starts out, it is everyone the user may see: those who share something with them.
 */
private suspend fun JmapLoginAccount.principalsWith(addresses: List<String>): List<Principal> {
    val account = session.accountFor(JmapCapability.PRINCIPALS) ?: return emptyList()
    lateinit var query: JmapCall<QueryResult>
    lateinit var found: JmapCall<GetResult<Principal>>
    val response =
        connection.send {
            query = call(QueryMethod(PrincipalType, account, anyOf(addresses.map(::principalEmailFilter))))
            found = getFound(query, PrincipalType)
        }
    return try {
        response[query]
        response[found].list
    } catch (error: JmapException.MethodError) {
        if (error.type != "forbidden" && error.type != "unsupportedFilter") throw error
        connection.call(GetMethod(PrincipalType, account)).list
    }
}
