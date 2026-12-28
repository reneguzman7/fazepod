package dev.fazepod.bluetooth

import android.Manifest
import dev.fazepod.model.*
import org.junit.Assert.*
import org.junit.Test

class DeviceStoreTest {
    private val settings = FakeSettings()
    private var now = 1_000L
    private fun newStore(build: String = "build") = DeviceStore(settings, build) { now }

    @Test fun namesCannotBreakTheFormat() {
        val devices = listOf("Alex's\tPods\n", "back\\slash\\t", "|,;=\"", "🎧 Müsica", "", "\\").mapIndexed { i, name ->
            SavedDevice("00:00:00:00:00:0$i", name, AppleAudioModel.entries[i], i % 2 == 0, i == 3)
        }
        assertEquals(devices, DeviceCodec.decode(DeviceCodec.encode(devices)))
    }

    @Test fun unreadableEntriesAreSkipped() {
        val text = "garbage\n$MAC\tPods\tAIRPODS_99\t1\t0\n\tPods\tPRO_3\t1\t0\n$MAC\tTwice\t\t0\t0"
        assertEquals(listOf(SavedDevice(MAC, "Pods")), DeviceCodec.decode(text))
        assertEquals(emptyList<SavedDevice>(), DeviceCodec.decode(""))
    }

    @Test fun identityBeatsGuessesAndUnknownNeverReplacesAModel() {
        val store = newStore()
        store.remember(MAC, "Pods")
        fun model() = store.profiles.value.single().model
        store.guessed(MAC, AppleAudioModel.UNKNOWN)
        assertEquals(AppleAudioModel.UNKNOWN, model())
        store.guessed(MAC, AppleAudioModel.PRO_1)
        store.guessed(MAC, AppleAudioModel.UNKNOWN)
        store.identified(MAC, AppleAudioModel.UNKNOWN)
        assertEquals(AppleAudioModel.PRO_1, model())
        store.guessed(MAC, AppleAudioModel.PRO_3) // Still a guess.
        assertEquals(AppleAudioModel.PRO_3, model())
        store.identified(MAC, AppleAudioModel.AIRPODS_4)
        store.guessed(MAC, AppleAudioModel.PRO_3)
        store.identified(MAC, AppleAudioModel.UNKNOWN)
        assertEquals(AppleAudioModel.AIRPODS_4, model())
        assertEquals(AppleAudioModel.AIRPODS_4, newStore().device(MAC)?.model)
    }

    @Test fun onlyPairedDevicesStay() {
        val store = newStore()
        store.sync(listOf("Pods" to MAC, "Speaker" to "22:22:22:22:22:22"), listOf(MAC, OTHER), null)
        assertEquals(listOf(MAC, OTHER), store.profiles.value.map { it.address })
        store.conclude(OTHER, TransportCapabilities.FullAapControl)
        store.sync(emptyList(), emptyList(), null) // Bluetooth is off.
        assertEquals(2, store.profiles.value.size)
        store.sync(listOf("Renamed" to MAC), listOf(MAC), null)
        assertEquals(listOf(DeviceProfile(MAC, "Renamed")), store.profiles.value)
        assertEquals(TransportCapabilities.Unknown, store.capabilities(OTHER))
        store.sync(listOf("Speaker" to "22:22:22:22:22:22"), emptyList(), active = MAC)
        assertEquals(1, store.profiles.value.size)
    }

    @Test fun verdictsBelongToOneBuildAndExpire() {
        val rejected = TransportCapabilities.BleOnly(UnsupportedReason.STACK_REJECTED)
        val build = "google/device:16/ID|1:user/release-keys"
        newStore(build).conclude(MAC, rejected)
        val store = newStore(build)
        assertEquals(rejected, store.capabilities(MAC))
        assertEquals(TransportCapabilities.Unknown, store.capabilities(OTHER))
        assertFalse(store.mayRetry(MAC))
        now += DeviceStore.COOL_DOWN
        assertTrue(store.mayRetry(MAC))
        assertEquals(rejected, store.capabilities(MAC))
        now = 0 // The clock was set back.
        assertTrue(store.mayRetry(MAC))
        assertEquals(TransportCapabilities.Unknown, newStore("other").capabilities(MAC))
        assertTrue(newStore("other").mayRetry(MAC))
    }

    @Test fun notificationsAreOnlyRequestedWhereAndroidAsks() {
        assertEquals(emptyList<String>(), notificationPermissions(31))
        assertEquals(emptyList<String>(), notificationPermissions(32))
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), notificationPermissions(33))
    }
}
