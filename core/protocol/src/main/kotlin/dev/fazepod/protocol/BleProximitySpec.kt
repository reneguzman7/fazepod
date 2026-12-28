/*
 * SPDX-FileCopyrightText: 2025 LibrePods contributors
 * SPDX-FileCopyrightText: 2026 The FazePod authors
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Message formats and identifiers come from LibrePods (https://github.com/librepods-org/librepods) and CAPod
 * (https://github.com/d4rken-org/capod). Adapted for FazePod since December 2026. See THIRD_PARTY_NOTICES.md.
 */
package dev.fazepod.protocol

import dev.fazepod.model.*

object BleProximitySpec {
    const val APPLE = 0x004C // Bluetooth SIG Company Identifier
    const val PROXIMITY_PAIRING = 0x07 // Apple Continuity TLV, reverse engineered
    const val LENGTH = 25
    const val VERSION = 1
    const val STATUS = 3
    const val PODS = 4
    const val CASE = 5
    const val LID = 6
    const val MODEL_OFFSET = 1
    const val HEADER = 2 // Type and length precede the offsets above.
    const val IN_CASE = 64
    const val BOTH_IN_CASE = 4
    const val LID_CLOSED = 8
    const val LEVEL_CHARGING = 16 // The low battery nibble. Over-ear models only use this one.
    const val HEADPHONES_WORN = 32 // AirPods Max. Earbuds use the same bit to order their values.
    const val EITHER_CUP = 10 // AirPods Max 2 keeps the bit above set and reports each cup instead.
    const val LIGHTNING = 0x2014
    const val USB_C = 0x2024

    /** Little endian on the wire. docs/protocol-spec.md names the source of each one. */
    val models: Map<Int, AppleAudioModel> = mapOf(
        0x2002 to AppleAudioModel.AIRPODS_1,
        0x200F to AppleAudioModel.AIRPODS_2,
        0x2013 to AppleAudioModel.AIRPODS_3,
        0x2019 to AppleAudioModel.AIRPODS_4,
        0x201B to AppleAudioModel.AIRPODS_4_ANC,
        0x2036 to AppleAudioModel.AIRPODS_5,
        0x2030 to AppleAudioModel.AIRPODS_5, // With the wireless charging case.
        0x200E to AppleAudioModel.PRO_1,
        LIGHTNING to AppleAudioModel.PRO_2_LIGHTNING,
        USB_C to AppleAudioModel.PRO_2_USB_C,
        0x2027 to AppleAudioModel.PRO_3,
        0x200A to AppleAudioModel.MAX_LIGHTNING,
        0x201F to AppleAudioModel.MAX_USB_C,
        0x202D to AppleAudioModel.MAX_2,
    )

    /** Beats use the same message. They are not AirPods, so they must not pass for a new model. */
    val beats: Set<Int> = setOf(
        0x2003, 0x2005, 0x2006, 0x2009, 0x200B, 0x200C, 0x200D, 0x2010,
        0x2011, 0x2012, 0x2016, 0x2017, 0x201D, 0x2025, 0x2026, 0x2038,
    )

    /** Every model, also future ones. One filter each would use up the few slots of a Bluetooth chip. */
    fun scanPrefixes(): List<ByteArray> =
        listOf(byteArrayOf(PROXIMITY_PAIRING.toByte(), LENGTH.toByte(), VERSION.toByte()))

    /** Bits that must match for a scan filter. The Bluetooth chip checks them without waking the phone. */
    class Pattern(val data: ByteArray, val mask: ByteArray) {
        fun matches(bytes: ByteArray) = bytes.size >= data.size &&
            data.indices.all { (bytes[it].toInt() xor data[it].toInt()) and mask[it].toInt() == 0 }
    }

    /**
     * An earbud in the case and the lid open, for any model. Worn earbuds and closed cases never match. A filter
     * cannot leave out headphones that set the same bits. The parser does, by reporting no lid.
     */
    fun openLidPatterns(): List<Pattern> = scanPrefixes().flatMap { prefix ->
        listOf(IN_CASE, BOTH_IN_CASE).map { stored ->
            val status = STATUS + HEADER
            val lid = LID + HEADER
            val data = prefix.copyOf(lid + 1)
            val mask = ByteArray(lid + 1) { (if (it < prefix.size) 0xFF else 0).toByte() }
            data[status] = stored.toByte()
            mask[status] = stored.toByte()
            mask[lid] = LID_CLOSED.toByte()
            Pattern(data, mask)
        }
    }
}

class BleProximityParser {
    /** Null unless it is a readable status message of a device that is not a Beats one. New models are UNKNOWN. */
    fun model(company: Int, data: ByteArray): AppleAudioModel? {
        val id = modelId(plainStatus(company, data) ?: return null)
        return if (id in BleProximitySpec.beats) null else BleProximitySpec.models[id] ?: AppleAudioModel.UNKNOWN
    }

    // Android strips the company ID. Only accept a complete single TLV in phase 0.
    fun payload(company: Int, data: ByteArray): ByteArray? {
        if (company != BleProximitySpec.APPLE || data.size <= 2) return null
        if (data.first().toInt() != BleProximitySpec.PROXIMITY_PAIRING) return null
        if ((data[1].toInt() and 0xff) != data.size - 2) return null
        return data.copyOfRange(2, data.size)
    }

    /** Clones use other lengths, and other versions do not carry a plain status. */
    private fun plainStatus(company: Int, data: ByteArray): ByteArray? = payload(company, data)
        ?.takeIf { it.size == BleProximitySpec.LENGTH && it[0].toInt() == BleProximitySpec.VERSION }

    private fun modelId(bytes: ByteArray): Int {
        val i = BleProximitySpec.MODEL_OFFSET
        return (bytes[i].toInt() and 255) or ((bytes[i + 1].toInt() and 255) shl 8)
    }

    fun parse(company: Int, data: ByteArray): ProtocolEvent.Proximity? = with(BleProximitySpec) {
        val device = model(company, data) ?: return null
        val bytes = plainStatus(company, data) ?: return null
        val status = bytes[STATUS].toInt()
        val pods = bytes[PODS].toInt() and 255
        val flags = bytes[CASE].toInt() and 255
        val low = pods and 15
        val high = pods shr 4
        fun level(n: Int, bit: Int) = if (n == 15) null else BatteryLevel(n * 10, flags and bit != 0, true)

        if (device.isSingleUnit) {
            if (low in 11..14) return null
            val worn = status and (if (device == AppleAudioModel.MAX_2) EITHER_CUP else HEADPHONES_WORN) != 0
            return ProtocolEvent.Proximity(
                device, null, null, null, null, EarDetectionState(worn, worn), level(low, LEVEL_CHARGING),
            )
        }

        val flipped = status and 32 == 0
        val inCase = status and IN_CASE != 0
        val swapEar = flipped xor inCase
        val case = flags and 15
        if (listOf(low, high, case).any { it in 11..14 }) return null
        ProtocolEvent.Proximity(
            device,
            level(if (flipped) high else low, if (flipped) 32 else 16),
            level(if (flipped) low else high, if (flipped) 16 else 32),
            level(case, 64),
            if (inCase || status and BOTH_IN_CASE != 0) bytes[LID].toInt() and LID_CLOSED == 0 else null,
            EarDetectionState(status and (if (swapEar) 8 else 2) != 0, status and (if (swapEar) 2 else 8) != 0),
        )
    }
}
