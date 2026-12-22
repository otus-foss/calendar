package com.otusfoss.calendar.core.people.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapLoginAccount
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.core.jmap.QueryMethod

/** The first [most] objects of [type] in this account, in as many gets as the server takes. */
internal suspend fun <T> JmapLoginAccount.objects(
    type: JmapType<T>,
    most: Int,
    properties: List<String>? = null,
): List<T> =
    connection
        .call(QueryMethod(type, id, limit = most))
        .ids
        .chunked(session.getBatch)
        .flatMap { connection.call(GetMethod(type, id, JmapIds.Of(it), properties)).list }

/**
 * What [read] gives, or nothing when the server says this account may not be read that way. Any
 * other error is thrown, since it must not pass for an empty account.
 */
internal suspend fun <T> unlessRefused(read: suspend () -> List<T>): List<T> =
    try {
        read()
    } catch (error: JmapException.MethodError) {
        if (error.type !in REFUSALS) throw error
        emptyList()
    }

private val REFUSALS = setOf("forbidden", "accountNotFound", "accountNotSupportedByMethod", "unknownMethod")
