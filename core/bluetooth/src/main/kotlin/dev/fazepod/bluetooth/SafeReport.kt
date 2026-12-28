package dev.fazepod.bluetooth

import android.content.Context
import android.os.Build
import dev.fazepod.model.AirPodsState
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.TransportCapabilities

data class ReportInfo(
    val manufacturer: String,
    val model: String,
    val release: String,
    val sdk: Int,
    val version: String,
) {
    companion object {
        fun from(context: Context) = ReportInfo(
            Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE, Build.VERSION.SDK_INT,
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(),
        )
    }
}

/**
 * Plain text that can be shared in public.
 *
 * Payloads are an allowlist. AAP also reports serial numbers, names, nearby devices and keys in frames that
 * FazePod does not decode, so an unknown frame only shows its header and size.
 */
object SafeReport {
    private const val HIDDEN_MAC = "**:**:**:**:**:**"
    private const val RECENT_BLE = 20
    private val mac = Regex("(?i)(?<![0-9a-f])(?:[0-9a-f]{2}[:-]){5}[0-9a-f]{2}(?![0-9a-f])")
    private val clipped = Regex("[0-9a-f]{0,12}… \\([0-9]+ bytes hidden\\)")
    private val publicOpcodes = setOf("0400", "0600", "0900") // Battery, ear detection and settings.

    fun build(
        info: ReportInfo,
        state: AirPodsState,
        capabilities: TransportCapabilities,
        permitted: Boolean,
        simulated: Boolean,
        entries: List<Entry>,
        names: List<String>,
    ): String = buildString {
        appendLine("FazePod ${info.version}")
        appendLine("Phone: ${info.manufacturer} ${info.model}")
        appendLine("Android: ${info.release} (SDK ${info.sdk})")
        appendLine("Mode: ${if (simulated) "simulator" else "real"}")
        val ble = when {
            !permitted -> "permission missing"
            state.phase == ConnectionPhase.BLUETOOTH_OFF -> "Bluetooth off"
            else -> "available"
        }
        appendLine("BLE: $ble")
        val failure = state.failure?.let { " ($it)" }.orEmpty()
        appendLine("AAP: ${state.phase}$failure")
        appendLine("Control: ${describe(capabilities)}")
        appendLine("Model: ${state.model ?: "unknown"}")
        appendLine()
        // Advertisements would otherwise bury the session.
        var skip = entries.count { it.source == Source.BLE } - RECENT_BLE
        for (entry in entries) {
            if (entry.source == Source.BLE && skip-- > 0) continue
            appendLine("${entry.time}  ${entry.source}  ${detail(entry, names)}")
        }
    }

    private fun describe(capabilities: TransportCapabilities) = when (capabilities) {
        TransportCapabilities.Unknown -> "not known yet"
        TransportCapabilities.FullAapControl -> "full"
        is TransportCapabilities.BleOnly -> "BLE only (${capabilities.reason})"
    }

    /** [Diagnostics] already applies this. The report checks again, so it accepts a frame that is clipped. */
    internal fun received(hex: String): String {
        val known = hex.startsWith("04000400") && hex.drop(8).take(4) in publicOpcodes
        return if (known || clipped.matches(hex)) hex else clip(hex, 12)
    }

    private fun detail(entry: Entry, names: List<String>): String = when (entry.source) {
        Source.TX -> entry.detail // Only the fixed startup frames and mode changes are ever sent.
        Source.BLE -> clip(entry.detail, 22) // The rest is the encrypted region of the advertisement.
        Source.RX -> received(entry.detail)
        Source.ERROR, Source.SESSION -> redact(entry.detail, names)
    }

    private fun clip(hex: String, keep: Int) =
        if (hex.length <= keep) hex else "${hex.take(keep)}… (${(hex.length - keep) / 2} bytes hidden)"

    internal fun redact(text: String, names: List<String>): String =
        names.filter { it.isNotBlank() }.sortedByDescending { it.length }
            .fold(mac.replace(text, HIDDEN_MAC)) { result, name -> result.replace(name, "[name]", ignoreCase = true) }
}
