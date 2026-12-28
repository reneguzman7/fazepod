package dev.fazepod.bluetooth

import android.annotation.TargetApi
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.companion.ObservingDevicePresenceRequest
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build

/** Lets Android start FazePod when the selected earbuds connect, also after a reboot or process death. */
class CompanionPresence(private val context: Context, private val log: Diagnostics) {
    private val manager: CompanionDeviceManager? =
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)) {
            context.getSystemService(CompanionDeviceManager::class.java)
        } else null

    val supported get() = manager != null

    // Before API 33 an association is only an address.
    @Suppress("DEPRECATION")
    fun associated(address: String): Boolean {
        val manager = manager ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= 33) manager.myAssociations.any { it.matches(address) }
            else manager.associations.any { it.equals(address, ignoreCase = true) }
        }.getOrDefault(false)
    }

    /**
     * [launch] shows the system consent dialog. [done] runs on the main thread.
     *
     * Android 12 only reports failures here. Its answer is the activity result of the dialog, after which the
     * caller has to use [observe] and [associated].
     */
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    fun associate(address: String, launch: (IntentSender) -> Unit, done: (Boolean) -> Unit) {
        val manager = manager ?: return done(false)
        val request = AssociationRequest.Builder()
            .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(address).build())
            .setSingleDevice(true)
            .build()
        val callback = object : CompanionDeviceManager.Callback() {
            // Android 12. Later versions call the method below, which replaces it.
            override fun onDeviceFound(intentSender: IntentSender) = launch(intentSender)

            override fun onAssociationPending(intentSender: IntentSender) = launch(intentSender)

            @TargetApi(33)
            override fun onAssociationCreated(associationInfo: AssociationInfo) {
                observe(address)
                done(true)
            }

            override fun onFailure(error: CharSequence?) {
                log.record(Source.ERROR, "Companion association not created")
                done(false)
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) manager.associate(request, context.mainExecutor, callback)
            else manager.associate(request, callback, null) // Null is the main thread.
        }.onFailure {
            log.failure("companion", it)
            done(false)
        }
    }

    /** Safe to repeat. Associations with any device other than [address] and [keep] are dropped. */
    @Suppress("DEPRECATION") // The address overloads are the only ones before API 33 and 36.
    fun observe(address: String?, keep: Collection<String> = emptyList()) {
        val manager = manager ?: return
        val wanted = keep + listOfNotNull(address)
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                for (association in manager.myAssociations) {
                    val device = wanted.find { association.matches(it) }
                    if (device == null) {
                        manager.disassociate(association.id)
                    } else if (Build.VERSION.SDK_INT >= 36) {
                        manager.startObservingDevicePresence(
                            ObservingDevicePresenceRequest.Builder().setAssociationId(association.id).build()
                        )
                    } else {
                        manager.startObservingDevicePresence(device)
                    }
                }
            } else {
                for (device in manager.associations) {
                    if (wanted.any { it.equals(device, ignoreCase = true) }) {
                        manager.startObservingDevicePresence(device)
                    } else {
                        manager.disassociate(device)
                    }
                }
            }
        }.onFailure { log.failure("presence", it) }
    }

    // MacAddress prints lowercase. Bluetooth addresses are uppercase.
    @TargetApi(33)
    private fun AssociationInfo.matches(address: String) =
        deviceMacAddress?.toString().equals(address, ignoreCase = true)
}

/** Bound by Android while the associated earbuds are connected. Each version only calls its own callbacks. */
class PodsCompanionService : CompanionDeviceService() {
    private fun report(present: Boolean) = (application as PodsOwner).onPresence(present)

    // Android 12
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onDeviceAppeared(address: String) {
        if (Build.VERSION.SDK_INT < 33) report(true)
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onDeviceDisappeared(address: String) {
        if (Build.VERSION.SDK_INT < 33) report(false)
    }

    // Android 13 to 15
    @TargetApi(33)
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        if (Build.VERSION.SDK_INT < 36) report(true)
    }

    @TargetApi(33)
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onDeviceDisappeared(associationInfo: AssociationInfo) {
        if (Build.VERSION.SDK_INT < 36) report(false)
    }

    // Replaces the callbacks above. BLE range says nothing about the classic link.
    @TargetApi(36)
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        when (event.event) {
            DevicePresenceEvent.EVENT_BT_CONNECTED -> report(true)
            DevicePresenceEvent.EVENT_BT_DISCONNECTED -> report(false)
        }
    }
}
