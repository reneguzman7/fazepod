package dev.fazepod.model

/** Paired earbuds FazePod knows. [address] is the classic address. [model] is null until it is detected. */
data class DeviceProfile(val address: String, val name: String, val model: AppleAudioModel? = null)
