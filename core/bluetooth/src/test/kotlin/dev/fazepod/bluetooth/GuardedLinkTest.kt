package dev.fazepod.bluetooth

import java.io.IOException
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

/** With real threads, because virtual time cannot block one. */
@OptIn(ExperimentalCoroutinesApi::class)
class GuardedLinkTest {
    private val gate = CountDownLatch(1)

    private inner class BlockedLink : ClassicLink {
        override suspend fun connect() = Unit
        override suspend fun read(): ByteArray? {
            gate.await()
            return null
        }
        override suspend fun write(data: ByteArray) = gate.await()
        override suspend fun close() = gate.await()
    }

    private fun guarded(link: ClassicLink, limit: Long) =
        GuardedLink(link, Dispatchers.IO.limitedParallelism(GuardedLink.THREADS), limit, limit)

    @Test fun blockedThreadsHoldNobody() = runBlocking<Unit> {
        try {
            withTimeout(20_000) {
                val link = guarded(BlockedLink(), 50)
                link.connect()
                val reading = async { runCatching { link.read() } }
                assertTrue(runCatching { link.write(ByteArray(1)) }.exceptionOrNull() is WriteTimeoutException)
                assertFalse(link.close())
                assertTrue(reading.await().exceptionOrNull() is IOException)
                assertTrue(runCatching { link.write(ByteArray(1)) }.exceptionOrNull() is IOException)
            }
        } finally {
            gate.countDown()
        }
    }

    @Test fun abandonedThreadsDoNotStarveTheNextLink() = runBlocking<Unit> {
        try {
            withTimeout(30_000) {
                repeat(40) { // Two threads each, more than Dispatchers.IO has.
                    val link = guarded(BlockedLink(), 20)
                    runCatching { link.write(ByteArray(1)) }
                    link.close()
                }
                val healthy = livingLink()
                val next = guarded(healthy, 10_000)
                next.connect()
                next.write(byteArrayOf(1))
                assertEquals(listOf("01"), healthy.sent)
                assertTrue(next.close())
            }
        } finally {
            gate.countDown()
        }
    }

    @Test fun aFailedCloseStillEnds() = runBlocking<Unit> {
        val link = object : ClassicLink {
            override suspend fun connect() = Unit
            override suspend fun read(): ByteArray? = null
            override suspend fun write(data: ByteArray) = Unit
            override suspend fun close() { throw IOException("already dead") }
        }
        assertTrue(guarded(link, 10_000).close())
    }
}
