package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.JmapException
import kotlin.test.Test
import kotlin.test.assertEquals

class QueueFailuresTest {
    private fun failure(type: String) = JmapException.MethodError(type, description = null).queueFailure()

    @Test
    fun anUnknownMethodErrorIsUnclearLikeServerFail() {
        listOf("serverFail", "serverPartialFail", "somethingNew").forEach { type ->
            assertEquals(QueueFailure.Unclear, failure(type), type)
        }
    }

    @Test
    fun aKnownMethodErrorSaysWhatToDo() {
        listOf("serverUnavailable", "stateMismatch").forEach { type ->
            assertEquals(QueueFailure.RetryLater, failure(type), type)
        }
        listOf("accountReadOnly", "invalidArguments").forEach { type ->
            assertEquals(QueueFailure.Refused, failure(type), type)
        }
    }
}
