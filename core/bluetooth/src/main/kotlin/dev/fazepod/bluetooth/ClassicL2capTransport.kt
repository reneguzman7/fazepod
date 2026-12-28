/*
 * SPDX-FileCopyrightText: 2026 The FazePod authors
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * The rule and times that settle a reported noise mode follow AapAncController.kt and AapSessionEngine.kt of
 * CAPod (https://github.com/d4rken-org/capod, GPL version 3). Modified for FazePod since December 2026.
 * See THIRD_PARTY_NOTICES.md. There is no warranty.
 */
package dev.fazepod.bluetooth

import android.os.SystemClock
import dev.fazepod.model.*
import dev.fazepod.protocol.*
import java.io.IOException
import java.time.LocalTime
import kotlin.random.Random
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** [forced] means that FazePod gave the link up, instead of the socket saying that it closed. */
internal class LinkException(
    val failure: LinkFailure,
    cause: Throwable? = null,
    val forced: Boolean = false,
) : IOException(failure.name, cause)

/** An open socket and what is known about its health. */
internal class LiveLink(val socket: GuardedLink, now: Long) {
    /** One packet sequence at a time. Belongs to the link, so a new one never waits for an old one. */
    val turn = Mutex()
    /** Completed at most once, by whoever finds out first that the link is dead. */
    val broken = CompletableDeferred<LinkException>()
    /** Everything received, also what FazePod does not decode. */
    val frames = MutableStateFlow(0)
    @Volatile var heardAt = now
        private set

    fun heard(now: Long) {
        heardAt = now
        frames.update { it + 1 }
    }
}

/** A link and how much it had received. Tells later whether that same link was silent since. */
internal class Mark(val link: LiveLink, val frames: Int)

/**
 * Owns one AAP session at a time.
 *
 * Every scan, reader and timer is a child of the attempt that started it. Cancelling an attempt therefore
 * waits for all of them, and nothing can publish a reading once the session has ended. The blocking socket calls
 * are the exception. See [GuardedLink].
 */
@OptIn(ExperimentalCoroutinesApi::class) // limitedParallelism
class ClassicL2capTransport internal constructor(
    private val radio: Radio,
    private val log: Diagnostics,
    private val store: DeviceStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val jitter: () -> Long = { Random.nextLong(500) },
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : AirPodsTransport {
    private val current = MutableStateFlow(AirPodsState())
    override val state = current.asStateFlow()
    private val ability = MutableStateFlow<TransportCapabilities>(TransportCapabilities.Unknown)
    /** For the device of the last [prepare] or session. Survives disconnections. */
    val capabilities = ability.asStateFlow()
    private val received = MutableSharedFlow<ProtocolEvent>(extraBufferCapacity = 32)
    override val reports = received.asSharedFlow()
    @Volatile private var noiseAskedAt: Long? = null
    val visible = MutableStateFlow(false)
    /** Android reports the earbuds as connected and keeps the process alive. */
    val present = MutableStateFlow(false)
    val lastHandshake = MutableStateFlow("—")
    /** A request to retry now. Only counts while nothing is being tried. */
    private val again = Channel<Unit>(Channel.CONFLATED)
    /** Every change ends the current session, if any, and starts a new one. */
    private val restarts = MutableStateFlow(0)
    /** The device whose next attempt ignores the verdict of an earlier one, because the user asked. */
    @Volatile private var insisted: String? = null
    /** Waiting for Android to announce the classic link. */
    @Volatile private var parked = false
    /** Android announced the classic link of the current device after its last disconnection. */
    @Volatile private var raised = false
    /** Estimates of the current attempt. They must not hold back a retry. */
    @Volatile private var attemptScan: Job? = null
    private var failures = 0
    @Volatile private var scannedAt: Long? = null
    @Volatile private var active: LiveLink? = null

    private fun accept(event: ProtocolEvent) {
        current.update { AirPodsStateReducer.reduce(it, event) }
        if (event is ProtocolEvent.Phase) log.record(Source.SESSION, event.value.name)
    }

    private fun phase(value: ConnectionPhase, failure: LinkFailure? = null) =
        accept(ProtocolEvent.Phase(value, failure))

    /** Unlike a phase event, also forgets every reading. */
    private fun clear(value: ConnectionPhase, reason: String) {
        current.value = AirPodsState(phase = value)
        log.record(Source.SESSION, reason)
    }

    /** Shows what is already known about a device before its session starts. */
    fun prepare(address: String?) {
        ability.value = if (address == null) TransportCapabilities.Unknown else store.capabilities(address)
    }

    /** Skips the current wait, except the cool-down of a verdict. Does nothing during an attempt or a session. */
    fun retry() {
        if (parked) return restarts.update { it + 1 }
        again.trySend(Unit)
        if (current.value.phase == ConnectionPhase.RETRYING) attemptScan?.cancel()
    }

    /** The user wants a new session of [address] now, whatever the current one or an earlier verdict says. */
    internal fun restart(address: String) {
        insisted = address
        restarts.update { it + 1 }
    }

    /** The audio of [address] comes out of the earbuds, or Android announced their link. */
    internal fun reachable(address: String) = raised || radio.linked(address)

    /** Null without an open socket. */
    internal fun mark(): Mark? = active?.let { Mark(it, it.frames.value) }

    /** The link of [mark] is still the current one and nothing at all arrived since then. */
    internal fun silent(mark: Mark?): Boolean =
        mark != null && mark.link === active && mark.link.frames.value == mark.frames

    /** False as soon as the link is given up, which is before its session has closed and the state says so. */
    internal fun alive(mark: Mark): Boolean = mark.link === active && !mark.link.broken.isCompleted

    internal fun quietFor(mark: Mark): Long = clock() - mark.link.heardAt

    /** Asks for the reports again. Changes nothing in the earbuds, and any answer shows that the link works. */
    internal suspend fun probe(mark: Mark, reason: String) {
        log.record(Source.SESSION, "Probe: $reason, last RX ${age(mark.link)}")
        send(mark.link, listOf(Command.Subscribe))
    }

    /** Ends the session of [mark] if it is still silent. False if it is not, or if another one took its place. */
    internal fun abandon(mark: Mark, reason: String): Boolean {
        if (!silent(mark)) return false
        fail(mark.link, reason)
        return true
    }

    /** Probes twice, the second time with the whole startup. False when the session ended or will end now. */
    internal suspend fun verify(mark: Mark, reason: String): Boolean {
        val link = mark.link
        val from = clock()
        probe(mark, reason)
        for (attempt in 1..PROBES) {
            if (attempt > 1) send(link, AapFrameCodec.startup)
            if (link.broken.isCompleted) return false
            val answered = withTimeoutOrNull(PROBE_LIMIT) { link.frames.first { it != mark.frames } } != null
            if (active !== link) return false
            if (answered) {
                log.record(Source.SESSION, "Probe answered after ${clock() - from} ms")
                return true
            }
        }
        return !abandon(mark, "probe unanswered")
    }

    /** The session of [link] ends and a new one starts. The first cause wins. */
    private fun fail(link: LiveLink, reason: String) {
        val error = LinkException(LinkFailure.SOCKET_CLOSED, forced = true)
        if (active !== link || !link.broken.complete(error)) return
        log.record(Source.ERROR, "Reconnect: $reason, last RX ${age(link)}")
    }

    private fun age(link: LiveLink) = "${(clock() - link.heardAt) / 1_000} s ago"

    private fun blocked() = ability.value is TransportCapabilities.BleOnly

    private fun conclude(address: String, result: TransportCapabilities) {
        store.conclude(address, result)
        if (ability.value == result) return
        ability.value = result
        log.record(if (blocked()) Source.ERROR else Source.SESSION, "Control $result")
    }

    /** Decides after a failure whether AAP can work here. Only [reached] earbuds say something about the phone. */
    private fun judge(address: String, reason: LinkFailure, reached: Boolean) {
        val before = ability.value
        val rejected = TransportCapabilities.BleOnly(UnsupportedReason.STACK_REJECTED)
        when {
            reason == LinkFailure.UNSUPPORTED_API ->
                conclude(address, TransportCapabilities.BleOnly(UnsupportedReason.API_BLOCKED))
            before == TransportCapabilities.FullAapControl || before == rejected -> Unit
            else -> {
                // A socket exists now, so the API is no longer the problem.
                if (blocked()) conclude(address, TransportCapabilities.Unknown)
                if (reached && ++failures >= REJECTED_AFTER) conclude(address, rejected)
            }
        }
    }

    override suspend fun setNoise(mode: NoiseControlMode) {
        if (mode == NoiseControlMode.OFF) {
            send(active, listOf(Command.AllowOff))
            delay(ALLOW_OFF_PAUSE)
        }
        noiseAskedAt = clock()
        send(active, listOf(Command.Noise(mode)))
    }

    override suspend fun setAwareness(enabled: Boolean) = send(active, listOf(Command.Awareness(enabled)))
    suspend fun handshake() = send(active, AapFrameCodec.startup)

    private suspend fun send(link: LiveLink?, commands: List<Command>): Unit = withContext(io) {
        if (link == null) return@withContext
        link.turn.withLock {
            for (command in commands) {
                if (link.broken.isCompleted) return@withLock
                val data = AapFrameCodec.encode(command)
                // A caller that gives up would hide a write that never ends. The deadline keeps this short.
                withContext(NonCancellable) {
                    try {
                        link.socket.write(data)
                        log.packet(Source.TX, data)
                    } catch (e: WriteTimeoutException) {
                        fail(link, "write timed out")
                    } catch (e: Exception) {
                        fail(link, "write failed, ${e.javaClass.simpleName}")
                    }
                }
            }
            if (commands == AapFrameCodec.startup && !link.broken.isCompleted) {
                lastHandshake.value = LocalTime.now().toString().take(8)
            }
        }
    }

    suspend fun runSession(address: String): Unit = withContext(io) {
        prepare(address)
        failures = 0
        var powered: Boolean? = null
        try {
            combine(radio.powered.distinctUntilChanged(), restarts) { on, round -> on to round }
                .collectLatest { (on, _) ->
                    val changed = on != powered
                    powered = on
                    parked = false
                    if (changed) {
                        raised = false
                        if (on) clear(ConnectionPhase.DISCONNECTED, "Bluetooth on")
                        else clear(ConnectionPhase.BLUETOOTH_OFF, "Bluetooth off")
                    }
                    if (!on) return@collectLatest
                    // Android reports every device as unbonded while the adapter is off. Only ask now.
                    if (!radio.bonded(address)) {
                        current.value = AirPodsState()
                        return@collectLatest log.record(Source.ERROR, "Device not bonded")
                    }
                    if (!changed) {
                        phase(ConnectionPhase.CONNECTING)
                        delay(RELEASE_PAUSE)
                    }
                    links(address)
                }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.failure("session", e)
        } finally {
            parked = false
            raised = false
            current.value = AirPodsState()
        }
    }

    private suspend fun links(address: String) {
        val wake = Channel<Unit>(Channel.CONFLATED)
        radio.aclEvents(address)
            .transform { change ->
                val up = change == AclChange.UP
                if (change == AclChange.MAYBE_DOWN && !dropped()) return@transform
                raised = up
                if (up) wake.trySend(Unit)
                emit(up)
            }
            .onStart { emit(true) } // Also try an already connected device.
            .distinctUntilChanged() // A repeated CONNECTED only wakes a pending retry.
            .collectLatest { up ->
                parked = false
                when {
                    up -> attempts(address, wake)
                    blocked() -> estimates(address)
                    else -> {
                        clear(ConnectionPhase.DISCONNECTED, "ACL disconnected")
                        parked = true
                    }
                }
            }
    }

    /** The socket of a healthy session tells whether the classic link went down. */
    private suspend fun dropped(): Boolean = withTimeoutOrNull(LINK_GRACE) {
        state.first { it.phase != ConnectionPhase.CONNECTED }
    } != null

    private suspend fun attempts(address: String, wake: Channel<Unit>) {
        var wait = FIRST_RETRY
        var hurriedAt: Long? = null
        while (true) {
            if (!radio.permitted()) return phase(ConnectionPhase.DISCONNECTED)
            if (blocked()) {
                if (insisted != address) bleOnly(address)
                store.conclude(address, ability.value) // Whatever happens next, the cool-down starts over.
            }
            insisted = null
            phase(ConnectionPhase.CONNECTING)
            // An attempt may raise the ACL by itself, so only what was there before counts.
            var reached = raised || radio.linked(address)
            var connectedAt: Long? = null
            var forced = false
            coroutineScope {
                // Estimates are only worth the radio time while someone can see them.
                val scan = launch { if (visible.value) scanWindow(address) }
                attemptScan = scan
                val reason = try {
                    session(address, opened = { reached = true }) {
                        connectedAt = clock()
                        scan.cancel()
                    }
                    LinkFailure.SOCKET_CLOSED
                } catch (e: LinkException) {
                    log.record(Source.ERROR, "AAP ${e.failure} ${e.cause?.javaClass?.simpleName.orEmpty()}".trim())
                    forced = e.forced
                    e.failure
                }
                judge(address, reason, reached)
                again.tryReceive() // Asked before this failure, so already served.
                phase(if (blocked()) ConnectionPhase.UNSUPPORTED else ConnectionPhase.RETRYING, reason)
                // Our own attempt may have raised the ACL. Only later events count as a wake-up.
                wake.tryReceive()
                if (forced) scan.cancel()
                scan.join()
            }
            if (blocked()) continue
            // A link that drops right after its handshake keeps backing off.
            val lasted = connectedAt?.let { clock() - it }
            if (lasted != null && lasted >= (if (forced) HURRY_APART else STABLE_SESSION)) wait = FIRST_RETRY
            // Someone waits for a link that just proved dead. Only once in a while, or two apps that compete for
            // the earbuds would take the link from each other without end.
            if (forced && lasted != null && hurriedAt.let { it == null || clock() - it >= HURRY_APART }) {
                hurriedAt = clock()
                delay(RELEASE_PAUSE)
                continue
            }
            pause(wait, wake)
            wait = (wait * 2).coerceAtMost(if (visible.value) LAST_RETRY else LAST_HIDDEN_RETRY)
        }
    }

    /** Wait for the backoff and a reason to retry. A new ACL connection, a request or opening the app skips both. */
    private suspend fun pause(wait: Long, wake: Channel<Unit>) {
        val allowed = flow<Boolean> {
            delay(wait + jitter())
            emitAll(merge(visible, present))
        }
        merge(
            visible.drop(1), allowed, wake.receiveAsFlow().map { true }, again.receiveAsFlow().map { true },
        ).first { it }
    }

    /** Returns when the user opens the app or picks the device again once the cool-down is over. */
    private suspend fun bleOnly(address: String) = coroutineScope {
        again.tryReceive()
        val scans = launch { estimates(address) }
        merge(visible.filter { it }, again.receiveAsFlow().map { true }).first { store.mayRetry(address) }
        scans.cancel()
    }

    /** All that is left without AAP. Never scans while the app is hidden. */
    private suspend fun estimates(address: String) {
        val apiBlocked = TransportCapabilities.BleOnly(UnsupportedReason.API_BLOCKED)
        phase(ConnectionPhase.UNSUPPORTED, LinkFailure.UNSUPPORTED_API.takeIf { ability.value == apiBlocked })
        while (true) {
            scannedAt?.let { delay(it + SCAN_PAUSE - clock()) }
            visible.first { it }
            scanWindow(address)
        }
    }

    private suspend fun scanWindow(address: String) {
        val candidates = mutableMapOf<String, ProtocolEvent.Proximity>()
        try {
            withTimeoutOrNull(SCAN_WINDOW) {
                radio.proximity().collect { (device, observation) -> candidates[device] = observation }
            }
            currentCoroutineContext().ensureActive()
            val possible = ownModel(address, candidates.values)
            val nearby = possible.singleOrNull()
            if (nearby != null) {
                store.guessed(address, nearby.model)
                accept(nearby)
            } else current.update {
                if (it.phase == ConnectionPhase.CONNECTED) it
                else AirPodsState(
                    phase = it.phase, failure = it.failure,
                    caseBattery = it.caseBattery.takeIf { _ -> it.caseRemembered }, caseRemembered = it.caseRemembered,
                )
            }
            if (possible.size > 1) log.record(Source.ERROR, "BLE ambiguous")
        } catch (e: SecurityException) {
            log.failure("BLE", e)
        } catch (e: IllegalStateException) {
            if (e is CancellationException) throw e
            log.failure("BLE", e)
        } finally {
            scannedAt = clock()
        }
    }

    /** Leaves out other people's models. A model that was only guessed may be wrong, so it is just preferred. */
    private fun ownModel(
        address: String,
        candidates: Collection<ProtocolEvent.Proximity>,
    ): Collection<ProtocolEvent.Proximity> {
        val device = store.device(address)
        val model = device?.knownModel ?: return candidates
        val matching = candidates.filter { it.model == model }
        return if (device.identified || matching.isNotEmpty()) matching else candidates
    }

    /** AAP reports how many earbuds are worn, not which. One short scan per change fills the gap. */
    private suspend fun nameSingleEarbud(address: String) {
        state.map {
            val headphones = (it.model ?: store.device(address)?.model)?.isSingleUnit == true
            !headphones && it.ears.wornCount == 1 && it.ears.left == null
        }.distinctUntilChanged().collectLatest { unknown ->
            if (unknown) {
                visible.first { it }
                scanWindow(address)
            }
        }
    }

    private fun unasked(): Boolean =
        current.value.noise != null && noiseAskedAt?.let { clock() - it < ANSWER_WINDOW } != true

    /** Returns only by throwing a [LinkException] that names what ended the session. */
    private suspend fun session(
        address: String,
        opened: () -> Unit,
        ready: () -> Unit,
    ): Unit = supervisorScope {
        val socket = try {
            // Its own threads, so that the ones a dead socket keeps never run out for the next.
            GuardedLink(radio.open(address), io.limitedParallelism(GuardedLink.THREADS))
        } catch (e: Exception) {
            throw LinkException(LinkFailure.UNSUPPORTED_API, e)
        }
        var opening: LiveLink? = null
        try {
            withTimeoutOrNull(CONNECT_LIMIT) { socket.connect() }
                ?: throw LinkException(LinkFailure.CONNECT_TIMEOUT)
            opened()
            val target = LiveLink(socket, clock())
            opening = target
            active = target
            val confirmed = CompletableDeferred<Unit>()
            val reader = async(io) {
                var settling: Job? = null
                var identity: ProtocolEvent.Identity? = null
                send(target, AapFrameCodec.startup)
                while (true) {
                    val packet = socket.read() ?: throw LinkException(LinkFailure.SOCKET_CLOSED)
                    target.heard(clock())
                    log.packet(Source.RX, packet)
                    val event = AapFrameCodec.decode(packet) ?: continue
                    if (event is ProtocolEvent.Identity) {
                        store.identified(address, event.model)
                        // It arrives unasked on any connection. Only a report proves that AAP works.
                        if (!confirmed.isCompleted) {
                            identity = event
                            continue
                        }
                    }
                    if (!confirmed.isCompleted) {
                        ready()
                        if (ability.value != TransportCapabilities.FullAapControl) {
                            conclude(address, TransportCapabilities.FullAapControl)
                        }
                        phase(ConnectionPhase.CONNECTED)
                        identity?.let(::accept)
                        radio.sessionConfirmed()
                        confirmed.complete(Unit)
                    }
                    if (event !is ProtocolEvent.Battery) log.record(Source.SESSION, "$event")
                    if (event is ProtocolEvent.Noise) settling?.cancel()
                    if (event is ProtocolEvent.Noise && unasked()) {
                        // Moving an earbud makes them report passing modes. Show the one that stays.
                        settling = this@supervisorScope.launch {
                            delay(MODE_SETTLE)
                            accept(event)
                        }
                    } else {
                        accept(event)
                    }
                    received.tryEmit(event)
                }
            }
            // Outside the limit below, which would otherwise wait for a blocked write.
            val repeated = launch {
                delay(HANDSHAKE_REPEAT)
                send(target, AapFrameCodec.startup)
            }
            // Whichever comes first. A dead reader or writer must not wait for the handshake limit.
            withTimeoutOrNull(HANDSHAKE_LIMIT) {
                select<Unit> {
                    target.broken.onAwait { throw it }
                    confirmed.onAwait { }
                    reader.onAwait { }
                }
            } ?: throw LinkException(LinkFailure.HANDSHAKE_TIMEOUT)
            repeated.cancel()
            launch { nameSingleEarbud(address) }
            // The reader of a dead link may stay blocked for ever.
            select<Unit> {
                target.broken.onAwait { throw it }
                reader.onAwait { }
            }
        } catch (e: Exception) {
            throw when (e) {
                is CancellationException, is LinkException -> e
                else -> LinkException(LinkFailure.SOCKET_CLOSED, e) // A socket exists, so the API is available.
            }
        } finally {
            active = null
            opening?.let { log.record(Source.SESSION, "Session ended, last RX ${age(it)}") }
            if (!socket.close()) log.record(Source.ERROR, "Close timed out, socket left behind")
        }
    }

    private companion object {
        const val FIRST_RETRY = 1_000L
        const val LAST_RETRY = 60_000L
        const val LAST_HIDDEN_RETRY = 600_000L
        const val STABLE_SESSION = 10_000L
        /** Tolerates the silent first handshake of some phones and refusals while the audio profiles connect. */
        const val REJECTED_AFTER = 5
        /** Lets the Bluetooth stack release the channel before it is opened again. */
        const val RELEASE_PAUSE = 300L
        /** At most one retry without backoff in this time. A link that lasts this long also resets the backoff. */
        const val HURRY_APART = 60_000L
        const val PROBES = 2
        const val PROBE_LIMIT = 1_500L
        const val LINK_GRACE = 2_000L
        const val CONNECT_LIMIT = 12_000L
        const val HANDSHAKE_LIMIT = 8_000L
        const val HANDSHAKE_REPEAT = 1_500L
        const val SCAN_WINDOW = 6_000L
        const val SCAN_PAUSE = 24_000L
        const val ALLOW_OFF_PAUSE = 300L
        const val MODE_SETTLE = 1_500L
        const val ANSWER_WINDOW = 3_000L
    }
}
