package com.localtranslate.hymt2

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager

enum class Performance(val label: String, val idleSeconds: Int) {
    AUTO("自动",60), ECO("节能",30), BALANCED("均衡",60), FAST("高性能",180)
}

internal class CpuPolicy(context: Context) {
    @Volatile var mode = Performance.AUTO
    fun profile(length: Int): Int {
        val requested = when (mode) {
            Performance.ECO -> 0
            Performance.BALANCED -> 1
            Performance.FAST -> 2
            Performance.AUTO -> if (conserve()) 0 else if (length > 1200) 2 else 1
        }
        return minOf(requested, (threads() - 2).coerceIn(0, 2))
    }
    private val activity = context.getSystemService(ActivityManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private val gib = 1024L * 1024 * 1024

    private fun memory() = ActivityManager.MemoryInfo().also { activity?.getMemoryInfo(it) }

    fun conserve() = activity?.isLowRamDevice == true ||
        memory().let { it.lowMemory || it.totalMem < 6 * gib || it.availMem < 3 * gib }

    fun threads(): Int {
        val temp = if (Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus ?: 0 else 0
        val cap = when {
            temp >= 4 -> 1
            temp >= 3 || power?.isPowerSaveMode == true || memory().lowMemory -> 2
            temp >= 2 -> 3
            else -> 4
        }
        val requested = when (mode) {
            Performance.ECO -> 2
            Performance.BALANCED -> 3
            else -> 4
        }
        return Runtime.getRuntime().availableProcessors().coerceIn(1, minOf(requested, cap))
    }
}
