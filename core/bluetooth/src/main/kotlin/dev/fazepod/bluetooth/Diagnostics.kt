package dev.fazepod.bluetooth

import android.util.Log
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.time.LocalTime

enum class Source { BLE, TX, RX, ERROR, SESSION }
data class Entry(val time: String, val source: Source, val detail: String) {
    override fun toString() = "$time  $source  $detail"
}

class Diagnostics {
    private val stream = MutableSharedFlow<Entry>(replay = 180, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events = stream.asSharedFlow()

    @OptIn(ExperimentalStdlibApi::class)
    fun packet(source: Source, data: ByteArray) {
        val hex = data.toHexString()
        // Names and serial numbers never enter the log, not even the one that stays on the phone.
        record(source, if (source == Source.RX) SafeReport.received(hex) else hex)
    }

    fun record(source: Source, detail: String) {
        stream.tryEmit(Entry(LocalTime.now().toString().take(12), source, detail))
        val tag = when (source) {
            Source.BLE -> LogTags.BLE
            Source.SESSION -> LogTags.SERVICE
            else -> LogTags.AAP
        }
        if (source == Source.ERROR) Log.w(tag, detail)
        else Log.d(tag, "event=$source size=${detail.length}")
    }

    fun failure(stage: String, error: Throwable) =
        record(Source.ERROR, "$stage ${error.javaClass.simpleName}")
}
