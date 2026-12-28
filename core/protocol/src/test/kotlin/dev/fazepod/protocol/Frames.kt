package dev.fazepod.protocol

// Synthetic frames built from docs/protocol-spec.md, never from a capture.

/** [model] is in wire order. The private tail is only filler. */
@OptIn(ExperimentalStdlibApi::class)
internal fun advert(model: String, status: Int, pods: Int, flags: Int, lid: Int = 0): ByteArray =
    "071901$model".hexToByteArray() +
        byteArrayOf(status.toByte(), pods.toByte(), flags.toByte(), lid.toByte()) + ByteArray(18)

internal const val OWNER = "Secret owner"
internal const val SERIAL = "FAKESERIAL01"

@OptIn(ExperimentalStdlibApi::class)
internal fun deviceInfo(number: String, name: String = OWNER): ByteArray {
    val fields = listOf(name, number, "Apple Inc.", SERIAL, "1.0", "1.0", "1.0.0", "app", "L$SERIAL", "R$SERIAL")
    val text = fields.joinToString("") { it + '\u0000' }.encodeToByteArray()
    val length = text.size + 2
    return "040004001d0002".hexToByteArray() + byteArrayOf(length.toByte(), (length shr 8).toByte(), 4, 0) + text
}
