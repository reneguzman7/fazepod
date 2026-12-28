/*
 * SPDX-FileCopyrightText: 2025 LibrePods contributors
 * SPDX-FileCopyrightText: 2026 paulheyes
 * SPDX-FileCopyrightText: 2026 The FazePod authors
 * SPDX-License-Identifier: GPL-3.0-only AND MIT
 *
 * The constructor list and the way it is tried follow BluetoothConnectionManager.kt of LibrePods
 * (https://github.com/librepods-org/librepods, GPL version 3 or later). The calls to the internal factory
 * methods follow AapClient.kt of pods-battery (https://github.com/paulheyes-wq/pods-battery, MIT).
 * Modified for FazePod since December 2026. See THIRD_PARTY_NOTICES.md. There is no warranty.
 */
package dev.fazepod.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.*
import android.os.ParcelUuid
import dev.fazepod.protocol.AapOpcodes
import java.lang.reflect.InvocationTargetException
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Android has no public API for classic L2CAP. BluetoothSocketSettings only accepts RFCOMM and LE, and the
 * internal entry points are hidden from reflection. The exemption below lifts that filter for the Bluetooth
 * classes in this process only. It grants no permission and changes nothing else on the phone.
 */
private val exempted: Boolean by lazy {
    runCatching { HiddenApiBypass.addHiddenApiExemptions("Landroid/bluetooth/") }.getOrDefault(false)
}

/** Tries the authenticated and encrypted constructors first, then the framework's own factories. */
@SuppressLint("PrivateApi", "BlockedPrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi")
internal fun classicSocket(adapter: BluetoothAdapter, device: BluetoothDevice, log: Diagnostics): BluetoothSocket {
    if (!exempted) log.record(Source.ERROR, "Hidden API exemption refused")
    val uuid = ParcelUuid.fromString(AapOpcodes.UUID)
    val psm = AapOpcodes.CLASSIC_PSM
    val type = 3
    val signatures = listOf(
        arrayOf<Any>(adapter, device, type, true, true, psm, uuid), // Android 16 QPR3
        arrayOf<Any>(device, type, true, true, psm, uuid),
        arrayOf<Any>(device, type, 1, true, true, psm, uuid),
        arrayOf<Any>(type, 1, true, true, device, psm, uuid),
        arrayOf<Any>(type, true, true, device, psm, uuid),
    )
    for ((index, args) in signatures.withIndex()) {
        val types = args.map { arg ->
            when (arg) {
                is Int -> Integer.TYPE
                is Boolean -> java.lang.Boolean.TYPE
                else -> arg.javaClass
            }
        }.toTypedArray()
        val socket = attempt("constructor ${index + 1}", log) {
            BluetoothSocket::class.java.getDeclaredConstructor(*types).apply { isAccessible = true }.newInstance(*args)
        }
        if (socket != null) return socket
    }
    for (name in listOf("createL2capSocket", "createInsecureL2capSocket")) {
        val socket = attempt(name, log) {
            // Does not depend on the exemption above.
            HiddenApiBypass.invoke(BluetoothDevice::class.java, device, name, psm) as BluetoothSocket
        }
        if (socket != null) return socket
    }
    // Names of framework types only. They tell which signature a new Android version uses.
    runCatching { BluetoothSocket::class.java.declaredConstructors.toList() }.getOrDefault(emptyList()).forEach {
        log.record(Source.ERROR, "available (${it.parameterTypes.joinToString { type -> type.simpleName }})")
    }
    throw UnsupportedOperationException("Classic L2CAP unavailable")
}

/** Null when this Android version lacks the entry point or it fails to build a socket. */
private fun attempt(name: String, log: Diagnostics, open: () -> BluetoothSocket): BluetoothSocket? = try {
    open().also { log.record(Source.SESSION, "L2CAP via $name") }
} catch (_: NoSuchMethodException) {
    null
} catch (e: InvocationTargetException) {
    log.failure(name, e.cause ?: e)
    null
} catch (e: ReflectiveOperationException) {
    log.failure(name, e)
    null
} catch (e: LinkageError) {
    // The bypass reads runtime internals and may not support a future Android version.
    log.failure(name, e)
    null
}

/** Blocking calls. [GuardedLink] keeps their threads away from the session and closes the socket to free them. */
@SuppressLint("MissingPermission")
internal class SocketLink(private val socket: BluetoothSocket) : ClassicLink {
    private val buffer = ByteArray(65535)

    override suspend fun connect() = socket.connect()

    override suspend fun read(): ByteArray? {
        val size = socket.inputStream.read(buffer)
        return if (size > 0) buffer.copyOf(size) else null
    }

    override suspend fun write(data: ByteArray) {
        socket.outputStream.write(data)
        socket.outputStream.flush()
    }

    /** Each part on its own. Closing a stream of a dead socket may fail, and the socket has to close anyway. */
    override suspend fun close() {
        val parts = listOf<() -> Unit>(
            { socket.inputStream.close() },
            { socket.outputStream.close() },
            { socket.close() },
        )
        parts.forEach { part -> runCatching { part() } }
    }
}
