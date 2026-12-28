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
import dev.fazepod.model.AppleAudioModel.*
import dev.fazepod.model.NoiseControlMode.*

object AapOpcodes {
    const val CLASSIC_PSM = 0x1001
    const val UUID = "74ec2172-0bad-4d01-8f77-997b2be0722a"
    const val HEADER = "04000400"
    const val HELLO = "00000400010002000000000000000000"
    const val FEATURES = "4d00d700000000000000"
    const val SUBSCRIBE = "0f00ffffffff"
    const val BATTERY = 4
    const val EAR = 6
    const val CONTROL = 9
    const val DEVICE_INFO = 0x1D
    const val DEVICE_NAME = 11 // Frame offset of the first text field. The model number is the second one.
    const val NOISE = 13
    const val CONVERSATION = 40
    const val ALLOW_OFF = 0x34
    const val SINGLE = 1
    const val LEFT = 4
    const val RIGHT = 2
    const val CASE = 8
    const val ENABLED = 1
    const val DISABLED = 2
    val modes = mapOf(OFF to 1, ANC to 2, TRANSPARENCY to 3, ADAPTIVE to 4)

    /** Numbers of the earbuds or headphones, as sent in the device information report. */
    val modelNumbers: Map<String, AppleAudioModel> = mapOf(
        "A1523" to AIRPODS_1, "A1722" to AIRPODS_1,
        "A2031" to AIRPODS_2, "A2032" to AIRPODS_2,
        "A2564" to AIRPODS_3, "A2565" to AIRPODS_3,
        "A3050" to AIRPODS_4, "A3053" to AIRPODS_4, "A3054" to AIRPODS_4,
        "A3055" to AIRPODS_4_ANC, "A3056" to AIRPODS_4_ANC, "A3057" to AIRPODS_4_ANC,
        "A3531" to AIRPODS_5, "A3532" to AIRPODS_5, "A3533" to AIRPODS_5,
        "A3439" to AIRPODS_5, "A3440" to AIRPODS_5, "A3441" to AIRPODS_5, // With the wireless charging case.
        "A2083" to PRO_1, "A2084" to PRO_1,
        "A2698" to PRO_2_LIGHTNING, "A2699" to PRO_2_LIGHTNING, "A2931" to PRO_2_LIGHTNING,
        "A3047" to PRO_2_USB_C, "A3048" to PRO_2_USB_C, "A3049" to PRO_2_USB_C,
        "A3063" to PRO_3, "A3064" to PRO_3, "A3065" to PRO_3,
        "A2096" to MAX_LIGHTNING,
        "A3184" to MAX_USB_C,
        "A3454" to MAX_2,
    )
}
