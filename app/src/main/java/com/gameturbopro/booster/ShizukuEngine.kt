package com.gameturbopro.booster

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

object ShizukuEngine {

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val REQUEST_CODE_SHIZUKU = 2026

    fun isShizukuInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isBinderAlive(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Exception) {
            false
        }
    }

    fun hasPermission(): Boolean {
        return try {
            if (!isBinderAlive()) false
            else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    fun requestPermission() {
        try {
            if (isBinderAlive() && !hasPermission()) {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            }
        } catch (_: Exception) {
        }
    }

    fun runShellCommand(command: String): String? {
        if (!hasPermission()) return null
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(
                null,
                arrayOf("sh", "-c", command),
                null,
                null
            ) as Process

            val output = BufferedReader(InputStreamReader(process.inputStream)).use {
                it.readText()
            }
            process.waitFor()
            output.trim()
        } catch (_: Exception) {
            null
        }
    }

    fun applyMonsterTweaks(targetGamePackage: String? = null): Int {
        if (!hasPermission()) return 0
        var applied = 0
        val cmds = mutableListOf(
            "cmd power set-fixed-performance-mode-enabled true",
            "settings put global window_animation_scale 0.25",
            "settings put global transition_animation_scale 0.25",
            "settings put global animator_duration_scale 0.25"
        )
        if (!targetGamePackage.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            cmds.add("cmd game mode performance $targetGamePackage")
        }
        for (c in cmds) {
            if (runShellCommand(c) != null) applied++
        }
        return applied
    }

    fun restoreBalancedTweaks() {
        if (!hasPermission()) return
        runShellCommand("cmd power set-fixed-performance-mode-enabled false")
        runShellCommand("settings put global window_animation_scale 1.0")
        runShellCommand("settings put global transition_animation_scale 1.0")
        runShellCommand("settings put global animator_duration_scale 1.0")
    }

    fun deepForceStopBackgroundApps(context: Context, keepPackage: String? = null): Int {
        if (!hasPermission()) return 0
        val pm = context.packageManager
        val selfPkg = context.packageName
        val protectedKeywords = listOf(
            "shizuku", "inputmethod", "keyboard", "gboard", "launcher",
            "systemui", "telephony", "bluetooth", "wifi", "gms", "vending"
        )
        var stoppedCount = 0
        val installed = pm.getInstalledApplications(0)
        for (app in installed) {
            val pkg = app.packageName
            if (pkg == selfPkg || pkg == keepPackage) continue
            val isSystem = (app.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem) continue
            val lower = pkg.lowercase()
            if (protectedKeywords.any { lower.contains(it) }) continue

            if (runShellCommand("am force-stop $pkg") != null) {
                stoppedCount++
            }
        }
        return stoppedCount
    }
}
