/*
 * SPDX-FileCopyrightText: 2026 The FazePod authors
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Confirming a command, with one retry and a notice, follows AapOutboundController.kt of CAPod
 * (https://github.com/d4rken-org/capod, GPL version 3). Modified for FazePod since December 2026.
 * See THIRD_PARTY_NOTICES.md. There is no warranty.
 */
package dev.fazepod.bluetooth

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import dev.fazepod.media.AudioPlayer
import dev.fazepod.media.AutoPause
import dev.fazepod.media.Player
import dev.fazepod.model.*
import dev.fazepod.protocol.ModeKeeper
import dev.fazepod.protocol.ProtocolEvent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

interface PodsOwner {
    val pods: PodsController
    /** The associated earbuds connected or disconnected. May be the first call in a new process. */
    fun onPresence(present: Boolean)
}

/** What the popup needs to know about the session. It cannot send commands. */
interface PodsReader {
    val fake: StateFlow<Boolean>
    val address: StateFlow<String?>
    val state: StateFlow<AirPodsState>
    val diagnostics: Diagnostics
    fun devices(): List<Pair<String, String>>
}

internal interface PodsSettings {
    fun flag(key: String): Boolean
    fun flag(key: String, value: Boolean)
    fun text(key: String): String?
    fun text(key: String, value: String)
    fun remove(key: String)
}

private class PreferenceSettings(private val prefs: SharedPreferences) : PodsSettings {
    override fun flag(key: String) = prefs.getBoolean(key, false)
    override fun flag(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    override fun text(key: String): String? = prefs.getString(key, null)
    override fun text(key: String, value: String) = prefs.edit().putString(key, value).apply()
    override fun remove(key: String) = prefs.edit().remove(key).apply()
}

class PodsController internal constructor(
    private val settings: PodsSettings,
    private val store: DeviceStore,
    private val radio: Radio,
    private val player: Player,
    override val diagnostics: Diagnostics,
    private val scope: CoroutineScope,
    private val real: ClassicL2capTransport,
    private val media: AutoPause,
    /** Has to count while the phone sleeps, or a long silence would look short. */
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : PodsReader {
    private val simulator = createSimulator()
    private val simulating = MutableStateFlow(simulator != null && settings.flag("fake"))
    /** Always false in the release build, whatever the saved setting says. */
    override val fake: StateFlow<Boolean> = simulating.asStateFlow()
    /** The active device. The setting holds the user's choice, which differs while another pair is followed. */
    override val address = MutableStateFlow(settings.text(CHOSEN))
    /** Paired devices that speak AAP or were chosen, without the forgotten ones. */
    val profiles: StateFlow<List<DeviceProfile>> = store.profiles
    val activeProfile: StateFlow<DeviceProfile?> = combine(profiles, address) { known, device -> profile(known, device) }
        .stateIn(scope, SharingStarted.Eagerly, profile(profiles.value, address.value))
    /** Whether another known pair may take over while the chosen one is not connected. */
    val followsOtherPairs = MutableStateFlow(settings.flag("follow"))
    val pause = MutableStateFlow(settings.flag("pause"))
    val resume = MutableStateFlow(settings.flag("resume"))
    val lastHandshake = real.lastHandshake.asStateFlow()
    /** The physical session, also while the simulator is on screen. */
    val session: StateFlow<AirPodsState> = real.state
    val transport: AirPodsTransport get() = source(fake.value)
    private val enabled = MutableStateFlow(false)
    /** The user ended the session. Only opening the app, the earbuds connecting or [reconnect] start another. */
    private var stopped = false
    private var recoveredAt: Long? = null
    private var reconnectedAt: Long? = null
    private val searching = MutableStateFlow(false)
    private val requests = MutableStateFlow(CommandState())
    val commands = requests.asStateFlow()
    private val keeper = ModeKeeper()
    private var noiseJob: Job? = null
    private var awarenessJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    override val state = fake.flatMapLatest { source(it).state }
        .stateIn(scope, SharingStarted.Eagerly, transport.state.value)

    /** What this phone can do with the active device. The simulator supports everything. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val capabilities: StateFlow<TransportCapabilities> = fake.flatMapLatest {
        if (it) flowOf(TransportCapabilities.FullAapControl) else real.capabilities
    }.stateIn(scope, SharingStarted.Eagerly, TransportCapabilities.Unknown)

    /**
     * The earbuds are in use, but FazePod has had no session with them for a while. A connection that takes its
     * usual few seconds never sets it, and it stays set through the retries.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val needsReconnect: StateFlow<Boolean> =
        combine(fake, address, real.state.map { it.phase }, real.capabilities) { simulated, device, phase, able ->
            val hopeless = able == TransportCapabilities.BleOnly(UnsupportedReason.API_BLOCKED)
            device.takeUnless {
                simulated || hopeless || phase == ConnectionPhase.CONNECTED || phase == ConnectionPhase.BLUETOOTH_OFF
            }
        }.distinctUntilChanged().flatMapLatest { if (it == null) flowOf(false) else uncontrolled(it) }
            .stateIn(scope, SharingStarted.Eagerly, false)

    init {
        address.value?.let {
            store.remember(it)
            real.prepare(it)
        }
        scope.launch {
            combine(fake, address, enabled) { simulated, device, allowed ->
                device.takeIf { !simulated && allowed }
            }.distinctUntilChanged().collectLatest { it?.let { target -> real.runSession(target) } }
        }
        scope.launch {
            real.state.collect { now ->
                val worn = now.ears.wornCount.takeIf { now.phase == ConnectionPhase.CONNECTED }
                keeper.update(worn, now.noise, clock())?.let {
                    diagnostics.record(Source.SESSION, "Restore $it")
                    request(it)
                }
            }
        }
        // An unanswered setting is only assumed until the earbuds report it or the session ends.
        scope.launch {
            state.map { (it.phase == ConnectionPhase.CONNECTED) to it.awareness }.distinctUntilChanged().drop(1)
                .collect { if (awarenessJob?.isActive != true) requests.update { it.copy(awareness = null) } }
        }
        // Also covers an app opened before Bluetooth was on, when Android lists no paired devices.
        scope.launch {
            combine(enabled, radio.powered) { allowed, on -> allowed && on }.distinctUntilChanged()
                .collect { if (it) autoSelect() }
        }
        scope.launch {
            combine(enabled, fake, followsOtherPairs, profiles) { allowed, simulated, follow, known ->
                allowed && !simulated && follow && known.size > 1
            }.distinctUntilChanged().collectLatest { follow ->
                // Forget who was connected when the adapter restarts.
                if (follow) radio.powered.distinctUntilChanged().collectLatest { if (it) followPairs() }
            }
        }
        scope.launch {
            combine(real.state, pause, resume, searching) { s, p, r, search ->
                s.ears.wornCount.takeIf { p && !search } to r
            }
                .collect { (count, restart) ->
                    // Skip the audio queries entirely while auto-pause is off.
                    val routed = count != null && address.value?.let(player::isRoutedTo) == true
                    media.update(count.takeIf { routed }, restart)
                }
        }
    }

    fun visible(value: Boolean) { real.visible.value = value }
    fun enable(value: Boolean) {
        if (value) stopped = false
        enabled.value = value
        if (value) autoSelect()
    }
    /** Ends the session until the app opens or the earbuds connect again. Their audio stays as it is. */
    fun disconnect() {
        stopped = true
        enabled.value = false
    }

    /**
     * Checks the session when the user comes back. Safe to call always. Without traffic for a while it asks the
     * earbuds for a report and reconnects if nothing comes. Without a session it skips the wait for the next retry,
     * if the earbuds are in use. It leaves alone an attempt in progress, a recent verdict and a session that the
     * user stopped.
     */
    fun recover() {
        scope.launch { check() }
    }

    private suspend fun check() {
        val device = address.value
        if (fake.value || device == null || !radio.permitted()) return
        if (recoveredAt?.let { clock() - it < RECOVER_APART } == true) return
        if (!enabled.value) {
            // A process that Android has just started for the tile or a widget.
            if (stopped || !radio.linked(device)) return
            recoveredAt = clock()
            return enable(true)
        }
        when (real.state.value.phase) {
            ConnectionPhase.CONNECTED -> {
                val mark = real.mark() ?: return
                if (real.quietFor(mark) < QUIET) return
                recoveredAt = clock()
                real.verify(mark, "user is back")
            }
            ConnectionPhase.RETRYING, ConnectionPhase.UNSUPPORTED, ConnectionPhase.DISCONNECTED -> {
                if (!real.reachable(device)) return
                recoveredAt = clock()
                diagnostics.record(Source.SESSION, "Retry now: user is back")
                real.retry()
            }
            ConnectionPhase.CONNECTING, ConnectionPhase.BLUETOOTH_OFF -> Unit
        }
    }

    /** The user asked for a new session. Also starts one after [disconnect] or a verdict that is still recent. */
    fun reconnect() {
        scope.launch {
            if (fake.value || !radio.permitted()) return@launch
            val device = address.value ?: return@launch enable(true)
            // A second tap would only cut short the attempt that the first one started.
            if (enabled.value && reconnectedAt?.let { clock() - it < DOUBLE_TAP } == true) return@launch
            reconnectedAt = clock()
            diagnostics.record(Source.SESSION, "Reconnect: asked by the user")
            real.restart(device) // First, so that a stopped session only starts once.
            enable(true)
        }
    }

    /** Only listens to Android while there is no session. The audio output outlives the link for a moment. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun uncontrolled(device: String): Flow<Boolean> =
        radio.pairs().filter { it.first.equals(device, ignoreCase = true) }.map { it.second }
            .onStart { emit(true) }
            .transformLatest<Boolean, Boolean> { up ->
                if (up) delay(PATIENCE)
                emit(up && radio.permitted() && real.reachable(device))
            }
            .onStart { emit(false) }

    /** The locating tone counts as playback, so taking an earbud out must not pause or later start other audio. */
    fun searching(value: Boolean) { searching.value = value }

    fun present(value: Boolean) {
        if (value && radio.permitted()) enable(true)
        real.present.value = value
    }
    /** Keep a choice that is still paired. Otherwise take the only AirPods, or the pair in use. */
    private fun autoSelect() {
        if (!radio.permitted()) return
        store.sync(radio.bondedDevices(), radio.airPods(), address.value)
        if (address.value?.let(radio::bonded) == true) return
        val pods = radio.airPods().filter { store.device(it)?.hidden != true }
        val pick = pods.singleOrNull() ?: pods.singleOrNull(player::isRoutedTo) ?: return
        choose(pick)
    }

    fun choose(device: String) {
        settings.text(CHOSEN, device)
        store.remember(device, radio.bondedDevices().find { it.second == device }?.first)
        if (device == address.value) real.retry() else activate(device)
    }

    private fun activate(device: String?) {
        real.prepare(device)
        address.value = device
    }

    private fun profile(known: List<DeviceProfile>, device: String?) = known.find { it.address == device }

    /** Forgets the profile, not the pairing. The device only comes back when it is chosen again. */
    fun forget(address: String) {
        store.forget(address)
        if (settings.text(CHOSEN) == address) settings.remove(CHOSEN)
        if (this.address.value != address) return
        activate(settings.text(CHOSEN))
        if (enabled.value) autoSelect()
    }

    /** Off by default. Turning it off returns to the chosen device. */
    fun followOtherPairs(value: Boolean) {
        option("follow", followsOtherPairs, value)
        if (!value) returnToChosen()
    }

    private fun returnToChosen() {
        val chosen = settings.text(CHOSEN)
        if (chosen != null && chosen != address.value) activate(chosen)
    }

    /** Only listens to Android. The chosen pair wins while it is connected, then the one already active. */
    private suspend fun followPairs() {
        val connected = linkedSetOf<String>() // Oldest first.
        merge<Any>(
            radio.pairs().onEach { (device, up) ->
                connected -= device
                if (up) connected += device
            },
            // The audio may move to another pair before the old session ends.
            session.map { it.phase }.distinctUntilChanged(),
        ).collect {
            val active = address.value
            val chosen = settings.text(CHOSEN)
            val known = profiles.value.map { it.address }
            fun inUse(device: String?) = device != null && (device in connected || player.isRoutedTo(device) ||
                (device == active && session.value.phase == ConnectionPhase.CONNECTED))
            val next = when {
                inUse(chosen) -> chosen
                inUse(active) -> active
                else -> known.find(player::isRoutedTo) ?: connected.lastOrNull { it in known }
            }
            if (next != null && next != active) {
                diagnostics.record(Source.SESSION, "Follow the pair in use")
                activate(next)
            }
        }
    }

    private fun source(simulated: Boolean): AirPodsTransport = simulator.takeIf { simulated } ?: real

    fun simulation(value: Boolean) {
        if (simulator != null) option("fake", simulating, value)
    }

    fun autoPause(value: Boolean) {
        // Resuming is what people expect from pausing. It can still be turned off afterwards.
        if (value && !pause.value) autoResume(true)
        option("pause", pause, value)
    }
    fun autoResume(value: Boolean) = option("resume", resume, value)
    private fun option(key: String, flow: MutableStateFlow<Boolean>, value: Boolean) {
        settings.flag(key, value)
        flow.value = value
    }

    override fun devices() = radio.bondedDevices()

    fun simulate(phase: ConnectionPhase) {
        simulator?.simulate(phase)
    }

    fun simulateModel(model: AppleAudioModel) {
        simulator?.simulate(model)
    }

    fun handshake() { scope.launch { if (!fake.value) real.handshake() } }

    fun noise(mode: NoiseControlMode) {
        keeper.chosen(mode)
        request(mode)
    }

    private fun request(mode: NoiseControlMode) {
        noiseJob = submit(noiseJob) {
            val answer = persist({ state.value.noise == mode }) { deliver(mode) }
            when {
                // A lost connection is already on screen and needs no second notice.
                answer == Answer.CONFIRMED || answer == Answer.LOST -> null
                mode == NoiseControlMode.OFF -> CommandNotice.OFF_NOT_CONFIRMED
                else -> CommandNotice.NOT_CONFIRMED
            }
        }
    }

    /**
     * A mode has to be reported back. The second try also asks for the reports, which any working link answers. So
     * earbuds that refuse a mode without a word are told apart from a link where nothing arrives any more.
     */
    private suspend fun deliver(mode: NoiseControlMode): Answer {
        requests.update { it.copy(noise = mode, notice = null) }
        try {
            val mark = currentMark()
            var answer = Answer.SILENT
            for (attempt in 1..ATTEMPTS) {
                answer = ask(ProtocolEvent.Noise(mode)) {
                    if (mark != null && attempt > 1 && real.silent(mark)) real.probe(mark, "mode not answered")
                    transport.setNoise(mode)
                }
                if (answer == Answer.CONFIRMED || answer == Answer.LOST) return answer
                if (mark != null && !real.alive(mark)) return ended()
                // Already in that mode, and the link has shown that it works.
                if (state.value.noise == mode && !real.silent(mark)) return Answer.CONFIRMED
            }
            return if (mark != null && real.abandon(mark, "no answer to a mode request")) ended() else answer
        } finally {
            requests.update { it.copy(noise = null) }
        }
    }

    /** Null in the simulator, whose link never fails. */
    private fun currentMark(): Mark? = if (fake.value) null else real.mark()

    /** The link was given up, but its session takes a moment to close. */
    private suspend fun ended(): Answer {
        withTimeoutOrNull(CLOSING) { state.first { it.phase != ConnectionPhase.CONNECTED } }
        return Answer.LOST
    }

    /**
     * When the link breaks under a request, the user still wants it. So it is sent once more in the session that
     * follows, if that one comes soon and nothing newer was asked. What happens to the second one is final.
     */
    private suspend fun persist(done: () -> Boolean, send: suspend () -> Answer): Answer {
        val first = send()
        if (first != Answer.LOST || !awaitSession()) return first
        delay(FIRST_REPORTS)
        if (state.value.phase != ConnectionPhase.CONNECTED || unworn()) return Answer.LOST
        if (done()) return Answer.CONFIRMED
        diagnostics.record(Source.SESSION, "Repeat the request in the new session")
        return send()
    }

    /** Waits for a connection in progress. False when there is none, it takes too long or the device changes. */
    private suspend fun awaitSession(): Boolean {
        val device = address.value
        val settled = withTimeoutOrNull(RECENT) {
            state.first { it.phase != ConnectionPhase.RETRYING && it.phase != ConnectionPhase.CONNECTING }
        }
        return settled?.phase == ConnectionPhase.CONNECTED && address.value == device
    }

    /** Earbuds ignore settings until one of them is in an ear. TODO(verify-hci-snoop) for headphones. */
    private fun unworn(): Boolean {
        val now = state.value
        val headphones = (now.model ?: activeProfile.value?.model)?.isSingleUnit == true
        return now.ears.wornCount == 0 && !headphones
    }

    fun awareness(value: Boolean) {
        awarenessJob = submit(awarenessJob) {
            requests.update { it.copy(awareness = value, notice = null) }
            var keep = false
            try {
                val answer = persist({ state.value.awareness == value }) {
                    val mark = currentMark()
                    val reply = ask(ProtocolEvent.Awareness(value)) { transport.setAwareness(value) }
                    when {
                        reply != Answer.SILENT || mark == null -> reply
                        !real.alive(mark) -> ended()
                        // Healthy earbuds often leave this unanswered, so silence only asks for a closer look.
                        !real.silent(mark) || real.verify(mark, "setting not answered") -> reply
                        else -> ended()
                    }
                }
                keep = answer == Answer.SILENT
                if (answer == Answer.CONTRADICTED) CommandNotice.NOT_CONFIRMED else null
            } finally {
                if (!keep) requests.update { it.copy(awareness = null) }
            }
        }
    }

    private enum class Answer { CONFIRMED, CONTRADICTED, SILENT, LOST }

    /** Waits for [wanted]. A different value may be a passing one, so it only counts at the deadline. */
    private suspend fun ask(wanted: ProtocolEvent, send: suspend () -> Unit): Answer {
        var contradicted = false
        val answer = withTimeoutOrNull(CONFIRMATION) {
            merge(
                transport.reports.onSubscription { send() }.mapNotNull { report ->
                    if (report::class == wanted::class) contradicted = report != wanted
                    Answer.CONFIRMED.takeIf { report == wanted }
                },
                state.filter { it.phase != ConnectionPhase.CONNECTED }.map { Answer.LOST },
            ).first()
        }
        return answer ?: if (contradicted) Answer.CONTRADICTED else Answer.SILENT
    }

    /** One request per setting at a time. [block] returns what to tell the user, if anything. */
    private fun submit(previous: Job?, block: suspend () -> CommandNotice?): Job = scope.launch {
        previous?.cancelAndJoin()
        if (!awaitSession()) return@launch
        val notice = (if (unworn()) CommandNotice.NOT_WORN else block()) ?: return@launch
        if (notice != CommandNotice.NOT_WORN) diagnostics.record(Source.ERROR, "Command not confirmed")
        requests.update { it.copy(notice = notice) }
        delay(NOTICE)
        requests.update { it.copy(notice = null) }
    }

    fun safeReport(info: ReportInfo): String = SafeReport.build(
        info, state.value, capabilities.value, radio.permitted(), fake.value,
        diagnostics.events.replayCache, devices().map { it.first } + profiles.value.map { it.name },
    )

    companion object {
        private const val CHOSEN = "device"
        private const val CONFIRMATION = 2_000L
        private const val NOTICE = 5_000L
        private const val ATTEMPTS = 2
        /** Silence is normal while nothing changes. Checking costs one small packet, only when the user is back. */
        private const val QUIET = 30_000L
        private const val RECOVER_APART = 10_000L
        private const val DOUBLE_TAP = 1_000L
        /** Covers a usual connection. */
        private const val PATIENCE = 6_000L
        private const val CLOSING = 3_000L
        /** How long a request stays recent enough to apply it when the session is back. */
        private const val RECENT = 15_000L
        /** A new session starts with a burst of reports. */
        private const val FIRST_REPORTS = 500L

        fun create(context: Context): PodsController {
            val log = Diagnostics()
            val radio = AndroidRadio(context, log)
            val player = AudioPlayer(context)
            val settings = PreferenceSettings(context.getSharedPreferences("pods", Context.MODE_PRIVATE))
            val store = DeviceStore(settings, Build.FINGERPRINT.orEmpty(), System::currentTimeMillis)
            return PodsController(
                settings, store, radio, player, log,
                CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
                ClassicL2capTransport(radio, log, store),
                AutoPause(player),
            )
        }
    }
}
