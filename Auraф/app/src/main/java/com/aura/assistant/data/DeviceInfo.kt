package com.aura.assistant.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.util.Locale

data class DeviceSnapshot(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val lowMemory: Boolean,
    val isLowRamDevice: Boolean,
    val model: String,
    val androidVersion: String,
    val cores: Int,
) {
    val totalRamGb: Double get() = totalRamMb / 1024.0
    val availableRamGb: Double get() = availableRamMb / 1024.0

    val ramLabel: String
        get() = String.format(Locale.US, "%.1f ГБ", totalRamGb)

    val availableLabel: String
        get() = String.format(Locale.US, "%.1f ГБ свободно", availableRamGb)
}

object DeviceInfo {
    fun read(context: Context): DeviceSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return DeviceSnapshot(
            totalRamMb = info.totalMem / 1_048_576,
            availableRamMb = info.availMem / 1_048_576,
            lowMemory = info.lowMemory,
            isLowRamDevice = am.isLowRamDevice,
            model = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            cores = Runtime.getRuntime().availableProcessors(),
        )
    }
}
