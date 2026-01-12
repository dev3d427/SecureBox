package com.securebox.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.securebox.logging.LogManager
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * Security manager for detecting tampering, root access, and debugging tools.
 * Provides runtime security checks to protect sensitive vault data.
 *
 * SECURITY NOTE: These checks are client-side and can be bypassed by skilled attackers.
 * They serve as a deterrent and add defense-in-depth, not absolute security.
 * Multiple redundant checks make bypassing more difficult.
 */
object SecurityManager {
    private const val TAG = "SecurityManager"

    // Obfuscation: Use indirect string references to make static analysis harder
    private val s1 = String(charArrayOf('f', 'r', 'i', 'd', 'a'))
    private val s2 = String(charArrayOf('x', 'p', 'o', 's', 'e', 'd'))
    private val s3 = String(charArrayOf('s', 'u', 'b', 's', 't', 'r', 'a', 't', 'e'))

    data class SecurityStatus(
        val isRooted: Boolean,
        val isFridaDetected: Boolean,
        val isXposedDetected: Boolean,
        val isDebuggerAttached: Boolean,
        val isDebugBuild: Boolean,
        val isDebuggable: Boolean,
        val isEmulator: Boolean,
        val isAppTampered: Boolean,
        val threats: List<String>
    ) {
        val hasThreat: Boolean get() = threats.isNotEmpty()
    }

    /**
     * Perform all security checks and return status.
     * Uses multiple redundant checks for defense-in-depth.
     */
    fun checkSecurity(context: Context): SecurityStatus {
        val threats = mutableListOf<String>()

        val isRooted = checkRoot()
        val isFridaDetected = checkFrida()
        val isXposedDetected = checkXposed(context)
        val isDebuggerAttached = checkDebugger()
        val isDebugBuild = checkDebugBuild(context)
        val isDebuggable = checkDebuggable(context)
        val isEmulator = checkEmulator()
        val isAppTampered = checkAppIntegrity(context)

        if (isRooted) threats.add("ROOT_DETECTED")
        if (isFridaDetected) threats.add("FRIDA_DETECTED")
        if (isXposedDetected) threats.add("XPOSED_DETECTED")
        if (isDebuggerAttached) threats.add("DEBUGGER_ATTACHED")
        if (isDebuggable && !isDebugBuild) threats.add("DEBUGGABLE_RELEASE")
        if (isEmulator) threats.add("EMULATOR_DETECTED")
        if (isAppTampered) threats.add("APP_TAMPERED")

        val status = SecurityStatus(
            isRooted = isRooted,
            isFridaDetected = isFridaDetected,
            isXposedDetected = isXposedDetected,
            isDebuggerAttached = isDebuggerAttached,
            isDebugBuild = isDebugBuild,
            isDebuggable = isDebuggable,
            isEmulator = isEmulator,
            isAppTampered = isAppTampered,
            threats = threats
        )

        LogManager.i(TAG, "Security check completed, threats=${threats.size}")

        return status
    }

    /**
     * Check for root access using multiple detection methods.
     */
    private fun checkRoot(): Boolean {
        return checkRootBinaries() || checkRootPackages() || checkSuCommand() || checkMagisk()
    }

    private fun checkRootBinaries(): Boolean {
        val paths = arrayOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/su",
            "/system/bin/.ext/.su",
            "/system/usr/we-need-root/su-backup",
            "/system/xbin/mu",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/data/local/su",
            "/su/bin/su",
            "/system/app/Superuser.apk",
            "/system/app/SuperSU.apk",
            "/system/app/SuperSU/SuperSU.apk",
            "/system/app/Superuser/Superuser.apk"
        )

        return paths.any { File(it).exists() }
    }

    private fun checkRootPackages(): Boolean {
        val rootPackages = arrayOf(
            "com.topjohnwu.magisk",
            "com.koushikdutta.superuser",
            "com.thirdparty.superuser",
            "eu.chainfire.supersu",
            "com.noshufou.android.su",
            "com.noshufou.android.su.elite",
            "com.yellowes.su",
            "com.kingroot.kinguser",
            "com.kingo.root",
            "com.smedialink.oneclickroot",
            "com.zhiqupk.root.global",
            "com.alephzain.framaroot"
        )

        return try {
            val runtime = Runtime.getRuntime()
            rootPackages.any { pkg ->
                try {
                    runtime.exec("pm path $pkg").inputStream.bufferedReader().readLine() != null
                } catch (e: Exception) {
                    false
                }
            }
        } catch (e: Exception) {
            false
        }
    }

    private fun checkSuCommand(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("/system/xbin/which", "su"))
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            reader.readLine() != null
        } catch (e: Exception) {
            false
        }
    }

    private fun checkMagisk(): Boolean {
        // Check for Magisk hide
        val magiskPaths = arrayOf(
            "/sbin/.magisk",
            "/sbin/.core",
            "/data/adb/magisk",
            "/data/adb/modules"
        )
        return magiskPaths.any { File(it).exists() }
    }

    /**
     * Check for Frida instrumentation framework.
     */
    private fun checkFrida(): Boolean {
        return checkFridaProcesses() || checkFridaPorts() || checkFridaLibraries()
    }

    private fun checkFridaProcesses(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("ps -A")
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                if (line?.contains("frida") == true || line?.contains("gum-js-loop") == true) {
                    return true
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    private fun checkFridaPorts(): Boolean {
        // Frida default port is 27042
        val fridaPorts = arrayOf(27042, 27043)
        return fridaPorts.any { port ->
            try {
                val process = Runtime.getRuntime().exec("netstat -an")
                val reader = BufferedReader(InputStreamReader(process.inputStream))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    if (line?.contains(":$port") == true) {
                        return@any true
                    }
                }
                false
            } catch (e: Exception) {
                false
            }
        }
    }

    private fun checkFridaLibraries(): Boolean {
        return try {
            val mapsFile = File("/proc/self/maps")
            if (mapsFile.exists()) {
                val content = mapsFile.readText()
                content.contains("frida") || content.contains("gadget")
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Check if this is a debug build.
     */
    private fun checkDebugBuild(context: Context): Boolean {
        return (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    /**
     * Check if app is debuggable.
     */
    private fun checkDebuggable(context: Context): Boolean {
        return (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    /**
     * Check if running on emulator.
     */
    private fun checkEmulator(): Boolean {
        return (Build.FINGERPRINT.startsWith("generic")
                || Build.FINGERPRINT.startsWith("unknown")
                || Build.MODEL.contains("google_sdk")
                || Build.MODEL.contains("Emulator")
                || Build.MODEL.contains("Android SDK built for x86")
                || Build.MANUFACTURER.contains("Genymotion")
                || Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic")
                || "google_sdk" == Build.PRODUCT
                || Build.HARDWARE.contains("goldfish")
                || Build.HARDWARE.contains("ranchu")
                || Build.PRODUCT.contains("sdk_gphone")
                || Build.PRODUCT.contains("emulator")
                || Build.PRODUCT.contains("simulator"))
    }

    /**
     * Check for Xposed framework.
     */
    private fun checkXposed(context: Context): Boolean {
        return checkXposedInstalled(context) || checkXposedLoadedClasses() || checkXposedNative()
    }

    private fun checkXposedInstalled(context: Context): Boolean {
        val xposedPackages = arrayOf(
            "de.robv.android.${s2}",
            "de.robv.android.${s2}.installer",
            "com.saurik.${s3}",
            "com.topjohnwu.magisk"
        )

        return xposedPackages.any { pkg ->
            try {
                context.packageManager.getPackageInfo(pkg, 0)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    private fun checkXposedLoadedClasses(): Boolean {
        return try {
            // Check if Xposed classes are loaded
            val stackTrace = Thread.currentThread().stackTrace
            stackTrace.any { element ->
                element.className.contains(s2, ignoreCase = true) ||
                        element.className.contains("EdHooker", ignoreCase = true)
            }
        } catch (e: Exception) {
            false
        }
    }

    private fun checkXposedNative(): Boolean {
        return try {
            val mapsFile = File("/proc/self/maps")
            if (mapsFile.exists()) {
                val content = mapsFile.readText()
                content.contains(s2, ignoreCase = true) ||
                        content.contains("XposedBridge", ignoreCase = true)
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Check if a debugger is currently attached.
     * Uses multiple methods for redundancy.
     */
    private fun checkDebugger(): Boolean {
        // Method 1: Check via Debug class
        if (Debug.isDebuggerConnected()) return true

        // Method 2: Check debug port
        if (Debug.waitingForDebugger()) return true

        // Method 3: Check TracerPid in /proc/self/status
        return try {
            val statusFile = File("/proc/self/status")
            if (statusFile.exists()) {
                val content = statusFile.readText()
                val tracerPidLine = content.lines().find { it.startsWith("TracerPid:") }
                val tracerPid = tracerPidLine?.substringAfter(":")?.trim()?.toIntOrNull() ?: 0
                tracerPid > 0
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Check app integrity by verifying the signature.
     * Detects if the APK has been re-signed (tampered).
     */
    private fun checkAppIntegrity(context: Context): Boolean {
        return try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
            }

            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                packageInfo.signatures
            }

            if (signatures.isNullOrEmpty()) {
                // No signature found - definitely tampered
                true
            } else {
                // In debug builds, signature check is skipped
                // In release builds, you would compare against known signature hash
                // For now, we just verify a signature exists
                false
            }
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to check app integrity: ${e.message}")
            false
        }
    }
}
