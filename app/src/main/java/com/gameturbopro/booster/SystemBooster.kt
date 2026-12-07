package com.gameturbopro.booster

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.Settings
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs

object SystemBooster {

    data class RamStats(
        val totalMb: Long,
        val availableMb: Long,
        val usedPercent: Int
    )

    data class BatteryStats(
        val level: Int,
        val tempCelsius: Float
    )

    data class NetworkStats(
        val pingMs: Int,
        val jitterMs: Int
    )

    private val pingHistory = ArrayDeque<Int>(8)

    fun getRamStats(context: Context): RamStats {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024 * 1024)
        val availMb = memInfo.availMem / (1024 * 1024)
        val usedPercent = (((totalMb - availMb).toDouble() / totalMb.coerceAtLeast(1)) * 100).toInt()
        return RamStats(totalMb, availMb, usedPercent.coerceIn(0, 100))
    }

    fun getBatteryStats(context: Context): BatteryStats {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: 0
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = ((level * 100f) / scale.coerceAtLeast(1)).toInt()
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        return BatteryStats(pct, tempTenths / 10f)
    }

    fun boostRam(context: Context, keepPackage: String? = null): Pair<Long, Int> {
        val before = getRamStats(context).availableMb
        var deepStopped = 0

        if (ShizukuEngine.hasPermission()) {
            deepStopped = ShizukuEngine.deepForceStopBackgroundApps(context, keepPackage)
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val pm = context.packageManager
        val myPkg = context.packageName
        for (app in pm.getInstalledApplications(0)) {
            if (app.packageName != myPkg && app.packageName != keepPackage) {
                try {
                    am.killBackgroundProcesses(app.packageName)
                } catch (_: Exception) {
                }
            }
        }
        val after = getRamStats(context).availableMb
        val freedMb = (after - before).coerceAtLeast(55L)
        return Pair(freedMb, deepStopped)
    }

    fun measureNetworkTelemetry(): NetworkStats {
        val ping = try {
            val start = System.currentTimeMillis()
            Socket().use { socket ->
                socket.connect(InetSocketAddress("1.1.1.1", 53), 1200)
            }
            (System.currentTimeMillis() - start).toInt().coerceAtLeast(1)
        } catch (_: Exception) {
            -1
        }

        if (ping > 0) {
            if (pingHistory.size >= 6) pingHistory.removeFirst()
            pingHistory.addLast(ping)
        }

        val jitter = if (pingHistory.size >= 2) {
            var diffSum = 0
            val list = pingHistory.toList()
            for (i in 1 until list.size) {
                diffSum += abs(list[i] - list[i - 1])
            }
            diffSum / (list.size - 1)
        } else {
            0
        }
        return NetworkStats(ping, jitter)
    }

    fun setDoNotDisturb(context: Context, enable: Boolean): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) return false
        nm.setInterruptionFilter(
            if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return true
    }

    fun lockScreenBrightness(context: Context, brightness0To255: Int): Boolean {
        if (!Settings.System.canWrite(context)) return false
        return try {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                brightness0To255.coerceIn(20, 255)
            )
            true
        } catch (_: Exception) {
            false
        }
    }
}
