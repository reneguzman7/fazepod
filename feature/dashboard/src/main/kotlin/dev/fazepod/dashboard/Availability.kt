package dev.fazepod.dashboard

import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.TransportCapabilities
import dev.fazepod.model.UnsupportedReason

/** Reason for the banner, or null. A session that works outweighs an earlier verdict. */
internal fun limitation(phase: ConnectionPhase, capabilities: TransportCapabilities): UnsupportedReason? =
    if (phase == ConnectionPhase.CONNECTED) null else (capabilities as? TransportCapabilities.BleOnly)?.reason

internal fun showsControls(phase: ConnectionPhase, capabilities: TransportCapabilities): Boolean =
    phase != ConnectionPhase.UNSUPPORTED && limitation(phase, capabilities) == null
