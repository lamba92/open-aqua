package io.github.lamba92.openaqua.app.util

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

class ThrottleLatestTest {
    @Test
    fun emitsNewestPendingValueInsteadOfQueueingStaleSamples() =
        runBlocking {
            val firstDelivered = CompletableDeferred<Unit>()
            val values =
                flow {
                    emit(1)
                    firstDelivered.await()
                    emit(2)
                    emit(3)
                    emit(4)
                }.throttleLatest(150.milliseconds)
                    .onEach { if (it == 1) firstDelivered.complete(Unit) }
                    .toList()

            assertEquals(listOf(1, 4), values)
        }
}
