package com.python.Nova.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.python.Nova.BuildConfig
import java.io.File
import java.security.MessageDigest

/**
 * Release-only anti-copy, anti-tamper, debugger, hooking, and root advisor.
 * - Signing certificate SHA-256 checked in both Kotlin and native C++ (NDK) when configured.
 *   Accepts expected hash with or without colons, any letter case; skips cleanly if unset.
 * - Debugger and hooking tools block Password Manager and Media Vault in release builds.
 * - Rooted devices trigger a non-blocking warning only.
 * - Debug builds return clean status so local development is unobstructed.
 */
object SecurityGuard {

    data class SecurityStatus(
        val signatureValid: Boolean = true,
        val debuggerDetected: Boolean = false,
        val hookingDetected: Boolean = false,
        val rootedWarning: Boolean = false,
        val tamperReasons: List<String> = emptyList()
    ) {
        val blockSensitiveScreens: Boolean
            get() = !signatureValid || debuggerDetected || hookingDetected
    }

    fun normalizeSha256(raw: String): String =
        raw.replace(":", "").replace(" ", "").trim().uppercase()

    fun evaluate(context: Context): SecurityStatus {
        if (BuildConfig.DEBUG) {
            return SecurityStatus()
        }

        val reasons = mutableListOf<String>()

        val expectedHash = normalizeSha256(BuildConfig.EXPECTED_CERT_SHA256)
        val kotlinCertOk = if (expectedHash.isEmpty()) {
            true
        } else {
            verifySigningCertKotlin(context, expectedHash)
        }
        if (!kotlinCertOk) {
            reasons.add("App signing certificate does not match the official release key.")
        }

        val nativeExpected = BuildConfig.NATIVE_SECURITY_ENABLED
        val nativeReady = NativeSecurity.isLoaded
        val nativeCertOk = when {
            nativeReady -> runCatching {
                NativeSecurity.nativeVerifySignature(context, Build.VERSION.SDK_INT)
            }.getOrDefault(false)
            nativeExpected -> false // Native library was stripped/tampered from a release APK built with NDK
            else -> true
        }
        if (!nativeCertOk) {
            reasons.add("Native integrity check failed.")
        }

        val debugFlag = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val kotlinDebugger = Debug.isDebuggerConnected() || Debug.waitingForDebugger() || debugFlag
        val nativeDebugger = if (nativeReady) {
            runCatching { NativeSecurity.nativeIsDebuggerAttached() }.getOrDefault(false)
        } else {
            checkTracerPidFallback()
        }
        val debuggerDetected = kotlinDebugger || nativeDebugger
        if (debuggerDetected) {
            reasons.add("An active debugger was detected.")
        }

        val kotlinHooks = detectHooksKotlin()
        val nativeHooks = if (nativeReady) {
            runCatching { NativeSecurity.nativeIsHookingDetected() }.getOrDefault(false)
        } else {
            false
        }
        val hookingDetected = kotlinHooks || nativeHooks
        if (hookingDetected) {
            reasons.add("A runtime hooking framework was detected.")
        }

        val rooted = detectRootKotlin() || (nativeReady && runCatching { NativeSecurity.nativeIsRooted() }.getOrDefault(false))

        return SecurityStatus(
            signatureValid = kotlinCertOk && nativeCertOk,
            debuggerDetected = debuggerDetected,
            hookingDetected = hookingDetected,
            rootedWarning = rooted,
            tamperReasons = reasons
        )
    }

    fun getCurrentCertSha256Hex(context: Context): List<String> {
        return runCatching {
            val pm = context.packageManager
            val certBytesList: List<ByteArray> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info.signingInfo ?: return emptyList()
                val signers = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
                signers?.map { it.toByteArray() } ?: emptyList()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.map { it.toByteArray() } ?: emptyList()
            }
            val md = MessageDigest.getInstance("SHA-256")
            certBytesList.map { bytes ->
                md.reset()
                bytesToUpperHex(md.digest(bytes))
            }
        }.getOrDefault(emptyList())
    }

    private fun verifySigningCertKotlin(context: Context, expectedNormalizedHex: String): Boolean {
        if (context.packageName != BuildConfig.APPLICATION_ID) return false
        val actualHashes = getCurrentCertSha256Hex(context)
        if (actualHashes.isEmpty()) return false
        val expectedBytes = expectedNormalizedHex.toByteArray(Charsets.US_ASCII)
        return actualHashes.any { actual ->
            MessageDigest.isEqual(actual.toByteArray(Charsets.US_ASCII), expectedBytes)
        }
    }

    private fun checkTracerPidFallback(): Boolean {
        return runCatching {
            val statusFile = File("/proc/self/status")
            if (!statusFile.canRead()) return false
            statusFile.useLines { lines ->
                lines.firstOrNull { it.startsWith("TracerPid:") }
                    ?.substringAfter(":")
                    ?.trim()
                    ?.toIntOrNull()
                    ?.let { it != 0 }
                    ?: false
            }
        }.getOrDefault(false)
    }

    private fun detectHooksKotlin(): Boolean {
        // Check stack trace for Xposed / LSPosed / Frida frames
        val suspiciousFrames = listOf("de.robv.android.xposed", "lsposed", "edxposed", "com.saurik.substrate", "frida")
        val stackMatch = runCatching {
            Throwable().stackTrace.any { frame ->
                val cls = frame.className.lowercase()
                suspiciousFrames.any { cls.contains(it) }
            }
        }.getOrDefault(false)
        if (stackMatch) return true

        // Check /proc/self/maps for injected hooking libraries
        val mapSignatures = listOf("frida", "linjector", "xposed", "lsposed", "edxposed", "substrate")
        val mapsMatch = runCatching {
            val maps = File("/proc/self/maps")
            if (!maps.canRead()) return@runCatching false
            maps.useLines { lines ->
                lines.any { line ->
                    val lower = line.lowercase()
                    mapSignatures.any { lower.contains(it) }
                }
            }
        }.getOrDefault(false)
        if (mapsMatch) return true

        // Check known hook classes
        val hookClasses = listOf(
            "de.robv.android.xposed.XposedBridge",
            "de.robv.android.xposed.XposedHelpers"
        )
        return hookClasses.any { name ->
            runCatching { Class.forName(name); true }.getOrDefault(false)
        }
    }

    private fun detectRootKotlin(): Boolean {
        val paths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/app/Superuser.apk",
            "/data/local/su",
            "/data/local/bin/su",
            "/data/local/xbin/su",
            "/system/bin/magisk",
            "/sbin/.magisk"
        )
        if (paths.any { runCatching { File(it).exists() }.getOrDefault(false) }) return true
        val tags = Build.TAGS.orEmpty()
        return tags.contains("test-keys", ignoreCase = true)
    }

    private fun bytesToUpperHex(bytes: ByteArray): String {
        val hex = CharArray(bytes.size * 2)
        val chars = "0123456789ABCDEF"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hex[i * 2] = chars[v ushr 4]
            hex[i * 2 + 1] = chars[v and 0x0F]
        }
        return String(hex)
    }
}
