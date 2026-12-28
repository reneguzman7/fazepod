package dev.fazepod.bluetooth

import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.DeviceProfile
import dev.fazepod.model.TransportCapabilities
import dev.fazepod.model.UnsupportedReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** [identified] means that the earbuds named their model themselves, instead of a nearby advertisement. */
internal data class SavedDevice(
    val address: String,
    val name: String,
    val model: AppleAudioModel? = null,
    val identified: Boolean = false,
    val hidden: Boolean = false,
) {
    val knownModel get() = model.takeIf { it != AppleAudioModel.UNKNOWN }
}

/** One device per line, fields separated by tabs. Names are the only free text and are escaped. */
internal object DeviceCodec {
    fun encode(devices: List<SavedDevice>): String = devices.joinToString("\n") {
        listOf(it.address, escape(it.name), it.model?.name.orEmpty(), flag(it.identified), flag(it.hidden))
            .joinToString("\t")
    }

    /** Skips what it cannot read, for example a model that only a newer version knows. */
    fun decode(text: String): List<SavedDevice> = text.split('\n').mapNotNull { line ->
        val fields = line.split('\t')
        if (fields.size != 5 || fields[0].isEmpty()) return@mapNotNull null
        val model = AppleAudioModel.entries.find { it.name == fields[2] }
        SavedDevice(fields[0], unescape(fields[1]), model, model != null && fields[3] == "1", fields[4] == "1")
    }.distinctBy { it.address }

    private fun flag(value: Boolean) = if (value) "1" else "0"

    private fun escape(text: String) = text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

    private fun unescape(text: String) = buildString {
        var i = 0
        while (i < text.length) {
            val next = text.getOrNull(i + 1)
            if (text[i] != '\\' || next == null) {
                append(text[i])
                i++
            } else {
                append(if (next == 't') '\t' else if (next == 'n') '\n' else next)
                i += 2
            }
        }
    }
}

/**
 * Remembers the paired earbuds and whether this phone can control them. The controller and the session use it
 * from different threads.
 */
internal class DeviceStore(
    private val settings: PodsSettings,
    /** Changes with every Android update, which may add or remove what AAP needs. */
    private val build: String,
    /** Wall clock, because a verdict has to survive a reboot. */
    private val now: () -> Long,
) {
    private class Verdict(val result: TransportCapabilities, val at: Long)

    private var saved = DeviceCodec.decode(settings.text(PROFILES).orEmpty())
    private val listed = MutableStateFlow(shown())
    /** Without the forgotten ones. */
    val profiles: StateFlow<List<DeviceProfile>> = listed.asStateFlow()

    private fun shown() = saved.filterNot { it.hidden }.map { DeviceProfile(it.address, it.name, it.model) }

    private fun replace(next: List<SavedDevice>) {
        if (next == saved) return
        saved = next
        settings.text(PROFILES, DeviceCodec.encode(next))
        listed.value = shown()
    }

    private fun change(address: String, edit: (SavedDevice) -> SavedDevice) =
        replace(saved.map { if (it.address == address) edit(it) else it })

    @Synchronized
    fun device(address: String): SavedDevice? = saved.find { it.address == address }

    /** [bonded] holds names and addresses, [pods] the addresses that speak AAP. Unpaired devices are dropped. */
    @Synchronized
    fun sync(bonded: List<Pair<String, String>>, pods: List<String>, active: String?) {
        val names = bonded.associate { (name, address) -> address to name }
        val paired = names.keys + pods
        if (paired.isEmpty()) return // Android also answers this while it cannot tell.
        val (kept, gone) = saved.partition { it.address in paired || it.address == active }
        gone.forEach { settings.remove(VERDICT + it.address) }
        val known = kept.map { it.address }
        replace(
            kept.map { it.copy(name = names[it.address] ?: it.name) } +
                pods.filterNot { it in known }.map { SavedDevice(it, names[it] ?: UNNAMED) }
        )
    }

    /** Adds a chosen device, or brings back a forgotten one. */
    @Synchronized
    fun remember(address: String, name: String? = null) {
        if (device(address) == null) replace(saved + SavedDevice(address, name ?: UNNAMED))
        else change(address) { it.copy(name = name ?: it.name, hidden = false) }
    }

    /** Stays hidden while it is paired, so that it does not come back by itself. */
    @Synchronized
    fun forget(address: String) {
        change(address) { SavedDevice(it.address, it.name, hidden = true) }
        settings.remove(VERDICT + address)
    }

    /** The connected earbuds said it. */
    @Synchronized
    fun identified(address: String, model: AppleAudioModel) = change(address) {
        if (model == AppleAudioModel.UNKNOWN && it.knownModel != null) it
        else it.copy(model = model, identified = true)
    }

    /** The only advertisement nearby, which may still belong to someone else. */
    @Synchronized
    fun guessed(address: String, model: AppleAudioModel) = change(address) {
        if (it.identified || (model == AppleAudioModel.UNKNOWN && it.model != null)) it else it.copy(model = model)
    }

    fun capabilities(address: String): TransportCapabilities =
        verdict(address)?.result ?: TransportCapabilities.Unknown

    fun conclude(address: String, result: TransportCapabilities) {
        val code = when (result) {
            TransportCapabilities.Unknown -> return settings.remove(VERDICT + address)
            TransportCapabilities.FullAapControl -> FULL
            is TransportCapabilities.BleOnly -> result.reason.name
        }
        settings.text(VERDICT + address, "$code|${now()}|$build")
    }

    /** False for a while after a failed verdict. A clock that was set back does not extend the wait. */
    fun mayRetry(address: String): Boolean {
        val last = verdict(address) ?: return true
        return last.result !is TransportCapabilities.BleOnly || now() - last.at !in 0 until COOL_DOWN
    }

    private fun verdict(address: String): Verdict? {
        val fields = settings.text(VERDICT + address)?.split("|", limit = 3) ?: return null
        if (fields.size != 3 || fields[2] != build) return null
        val at = fields[1].toLongOrNull() ?: return null
        if (fields[0] == FULL) return Verdict(TransportCapabilities.FullAapControl, at)
        val reason = UnsupportedReason.entries.find { it.name == fields[0] } ?: return null
        return Verdict(TransportCapabilities.BleOnly(reason), at)
    }

    companion object {
        const val COOL_DOWN = 15 * 60_000L
        private const val PROFILES = "profiles"
        private const val VERDICT = "aap:"
        private const val FULL = "FULL"
        private const val UNNAMED = "AirPods"
    }
}
