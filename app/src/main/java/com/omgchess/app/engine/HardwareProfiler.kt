package com.omgchess.app.engine

import android.app.ActivityManager
import android.content.Context

data class HardwareProfile(
    val cpuCores: Int,
    val totalRamMb: Int,
    val defaultThreads: Int,
    val maxThreads: Int,
    val defaultHashMb: Int,
    val maxHashMb: Int
)

object HardwareProfiler {
    fun detect(context: Context): HardwareProfile {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(1024)

        val defaultThreads = (cores - 1).coerceAtLeast(1)
        val maxHashMb = ((totalRamMb / 3) / 64 * 64).coerceIn(256, 4096)
        val defaultHashMb = ((totalRamMb / 8) / 64 * 64).coerceIn(128, 1024).coerceAtMost(maxHashMb)

        return HardwareProfile(
            cpuCores = cores,
            totalRamMb = totalRamMb,
            defaultThreads = defaultThreads,
            maxThreads = cores,
            defaultHashMb = defaultHashMb,
            maxHashMb = maxHashMb
        )
    }
}
