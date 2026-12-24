package com.python.Nova.security

import android.content.Context

/**
 * Thin JNI bridge for the native C++ second-layer anti-tamper library.
 * Library loading is gracefully guarded when built in environments without NDK/CMake.
 */
object NativeSecurity {

    val isLoaded: Boolean = runCatching {
        System.loadLibrary("nova_security")
        true
    }.getOrDefault(false)

    external fun nativeVerifySignature(context: Context, sdkInt: Int): Boolean

    external fun nativeIsDebuggerAttached(): Boolean

    external fun nativeIsHookingDetected(): Boolean

    external fun nativeIsRooted(): Boolean
}
