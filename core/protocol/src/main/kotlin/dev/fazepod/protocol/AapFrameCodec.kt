/*
 * SPDX-FileCopyrightText: 2025 LibrePods contributors
 * SPDX-FileCopyrightText: 2026 The FazePod authors
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Message formats and identifiers come from LibrePods (https://github.com/librepods-org/librepods) and CAPod
 * (https://github.com/d4rken-org/capod). Adapted for FazePod since December 2026. See THIRD_PARTY_NOTICES.md.
 */
package dev.fazepod.protocol

import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.NoiseControlMode
import dev.fazepod.protocol.AapOpcodes as Wire

sealed interface Command {
    data object Handshake : Command
    data object Features : Command
    data object Subscribe : Command
    data class Noise(val mode: NoiseControlMode) : Command
    data class Awareness(val enabled: Boolean) : Command
    /** Same switch as "Off Listening Mode" on an iPhone. Recent firmware refuses Off without it. */
    data object AllowOff : Command
}

@OptIn(ExperimentalStdlibApi::class)
object AapFrameCodec {
    private val prefix = Wire.HEADER.hexToByteArray()
    private val appleNumber = Regex("A[0-9]{4}")
    private val components = listOf(Wire.SINGLE, Wire.LEFT, Wire.RIGHT, Wire.CASE)
    val startup = listOf(Command.Handshake, Command.Features, Command.Subscribe)

    fun encode(command: Command): ByteArray = when (command) {
        Command.Handshake -> Wire.HELLO.hexToByteArray()
        Command.Features -> prefix + Wire.FEATURES.hexToByteArray()
        Command.Subscribe -> prefix + Wire.SUBSCRIBE.hexToByteArray()
        is Command.Noise -> control(Wire.NOISE, Wire.modes.getValue(command.mode))
        is Command.Awareness -> control(Wire.CONVERSATION, if (command.enabled) Wire.ENABLED else Wire.DISABLED)
        Command.AllowOff -> control(Wire.ALLOW_OFF, Wire.ENABLED)
    }

    private fun control(id: Int, value: Int) =
        prefix + byteArrayOf(Wire.CONTROL.toByte(), 0, id.toByte(), value.toByte(), 0, 0, 0)

    fun decode(frame: ByteArray): ProtocolEvent? {
        if (frame.size < 7 || prefix.indices.any { frame[it] != prefix[it] } || frame[5].toInt() != 0) return null
        fun u(i: Int) = frame[i].toInt() and 255
        return when (u(4)) {
            Wire.EAR -> {
                if (frame.size != 8) return null
                val pair = listOf(u(6), u(7))
                ProtocolEvent.Worn(if (pair.any { it > 2 }) null else pair.count { it == 0 })
            }
            Wire.CONTROL -> {
                if (frame.size != 11) return null
                when (u(6)) {
                    Wire.NOISE -> Wire.modes.entries.find { it.value == u(7) }?.let { ProtocolEvent.Noise(it.key) }
                    Wire.CONVERSATION -> switch(u(7))?.let { ProtocolEvent.Awareness(it) }
                    Wire.ALLOW_OFF -> switch(u(7))?.let { ProtocolEvent.AllowOff(it) }
                    else -> null
                }
            }
            Wire.BATTERY -> {
                if (u(6) !in 1..3 || frame.size != 7 + 5 * u(6)) return null
                val levels = mutableMapOf<Int, BatteryLevel?>()
                for (i in 7 until frame.size step 5) {
                    val id = u(i)
                    if (id in levels || id !in components) return null
                    val status = u(i + 3)
                    val level = u(i + 2)
                    levels[id] = when {
                        status == 4 -> null
                        // Undefined status. Without a level it is an absent case, never a real 0%.
                        status == 0 && level !in 1..100 -> null
                        level > 100 || status !in listOf(0, 1, 2, 5) -> return null
                        // 0 appears for a moment when an earbud leaves the case.
                        else -> BatteryLevel(level, if (status == 0) null else status != 2, false)
                    }
                }
                ProtocolEvent.Battery(levels.toMap())
            }
            Wire.DEVICE_INFO -> modelNumber(frame)?.let {
                ProtocolEvent.Identity(Wire.modelNumbers[it] ?: AppleAudioModel.UNKNOWN)
            }
            else -> null
        }
    }

    private fun switch(value: Int): Boolean? = when (value) {
        Wire.ENABLED -> true
        Wire.DISABLED -> false
        else -> null
    }

    /** The user's name for the device comes before and the serials after. Neither is ever turned into text. */
    private fun modelNumber(frame: ByteArray): String? {
        fun next(from: Int, zero: Boolean) =
            (from until frame.size).firstOrNull { (frame[it].toInt() == 0) == zero }
        val nameEnd = next(Wire.DEVICE_NAME, zero = true) ?: return null
        val start = next(nameEnd, zero = false) ?: return null
        val end = next(start, zero = true) ?: return null
        if (end - start != 5) return null
        return frame.decodeToString(start, end).takeIf { appleNumber.matches(it) }
    }
}
