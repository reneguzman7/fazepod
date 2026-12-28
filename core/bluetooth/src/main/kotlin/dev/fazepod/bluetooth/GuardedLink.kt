package dev.fazepod.bluetooth

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The socket did not take the data in time, so nothing drains it any more. */
internal class WriteTimeoutException : IOException("write timed out")

/**
 * A socket whose calls may block their thread for ever.
 *
 * Cancelling a coroutine does not free such a thread, and waiting for it would block the session too. So every call
 * runs outside the session, on threads that only this socket uses, and the caller waits for the result, a deadline
 * or [close], whichever comes first. A thread that never returns is left behind and costs the next socket nothing.
 */
internal class GuardedLink(
    private val link: ClassicLink,
    dispatcher: CoroutineDispatcher,
    private val writeLimit: Long = WRITE_LIMIT,
    private val closeLimit: Long = CLOSE_LIMIT,
) {
    private val threads = CoroutineScope(SupervisorJob() + dispatcher)
    private val ended = CompletableDeferred<Unit>()

    suspend fun connect() = call { link.connect() }

    suspend fun read(): ByteArray? = call { link.read() }

    suspend fun write(data: ByteArray) {
        withTimeoutOrNull(writeLimit) { call { link.write(data) } } ?: throw WriteTimeoutException()
    }

    /** Releases every caller at once. False when the thread that closes is still busy at the deadline. */
    suspend fun close(): Boolean = withContext(NonCancellable) {
        ended.complete(Unit)
        val closing = threads.launch { runCatching { link.close() } }
        val closed = withTimeoutOrNull(closeLimit) {
            closing.join()
            true
        } ?: false
        threads.cancel()
        closed
    }

    private suspend fun <T> call(block: suspend () -> T): T {
        val running = threads.async { block() }
        return select<T> {
            ended.onAwait { throw IOException("closed") }
            running.onAwait { it }
        }
    }

    companion object {
        /** A call to connect or read, a write and a close can block at the same time. */
        const val THREADS = 4
        /** A healthy socket takes these few bytes in milliseconds. Shorter than the wait for a confirmation. */
        const val WRITE_LIMIT = 1_500L
        const val CLOSE_LIMIT = 1_000L
    }
}
