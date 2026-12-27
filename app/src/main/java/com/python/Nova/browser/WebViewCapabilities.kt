package com.python.Nova.browser

import androidx.webkit.WebViewFeature
import com.python.Nova.model.CapabilityStatus
import com.python.Nova.model.SiteContentType
import com.python.Nova.model.SitePermType
import com.python.Nova.model.SupportLevel

/**
 * Runtime androidx.webkit WebViewFeature capability probe.
 * Guarantees Nova never shows fake toggles for unsupported Android WebView features.
 */
object WebViewCapabilities {

    fun isSupported(feature: String): Boolean =
        runCatching { WebViewFeature.isFeatureSupported(feature) }.getOrDefault(false)

    val supportsMuteAudio: Boolean
        get() = isSupported(WebViewFeature.MUTE_AUDIO)

    val supportsDocumentStartScript: Boolean
        get() = isSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    val supportsDeleteBrowsingData: Boolean
        get() = isSupported(WebViewFeature.DELETE_BROWSING_DATA)

    val supportsMultiProfile: Boolean
        get() = isSupported(WebViewFeature.MULTI_PROFILE)

    val supportsMediaIntegrity: Boolean
        get() = isSupported(WebViewFeature.WEBVIEW_MEDIA_INTEGRITY_API_STATUS)

    val supportsAttributionBehavior: Boolean
        get() = isSupported(WebViewFeature.ATTRIBUTION_REGISTRATION_BEHAVIOR)

    val supportsSafeBrowsing: Boolean
        get() = isSupported(WebViewFeature.SAFE_BROWSING_ENABLE)

    val supportsAlgorithmicDarkening: Boolean
        get() = isSupported(WebViewFeature.ALGORITHMIC_DARKENING)

    val supportsUserAgentMetadata: Boolean
        get() = isSupported(WebViewFeature.USER_AGENT_METADATA)

    fun permissionCapability(type: SitePermType): CapabilityStatus = when (type) {
        SitePermType.LOCATION -> CapabilityStatus(
            SupportLevel.FULL,
            "Uses WebChromeClient geolocation prompt and Android ACCESS_COARSE_LOCATION requested only when allowed."
        )
        SitePermType.CAMERA -> CapabilityStatus(
            SupportLevel.FULL,
            "Uses WebChromeClient PermissionRequest and Android CAMERA requested only when allowed."
        )
        SitePermType.MICROPHONE -> CapabilityStatus(
            SupportLevel.FULL,
            "Uses WebChromeClient PermissionRequest and Android RECORD_AUDIO requested only when allowed."
        )
        SitePermType.APPS_ON_DEVICE -> CapabilityStatus(
            SupportLevel.FULL,
            "Intercepts intent:// and external app schemes and asks before launching any external app."
        )
        SitePermType.EMBEDDED_CONTENT -> CapabilityStatus(
            SupportLevel.PARTIAL,
            "Blocks cross-origin iframe sub-requests and embeds. Android WebView does not expose Chrome's Storage Access API prompt."
        )
        SitePermType.CLIPBOARD -> CapabilityStatus(
            SupportLevel.PARTIAL,
            if (supportsDocumentStartScript)
                "Controls navigator.clipboard via document-start script (WebView has no native clipboard permission callback)."
            else
                "Controls navigator.clipboard on page load (DOCUMENT_START_SCRIPT unavailable on this WebView)."
        )
        SitePermType.MOTION_SENSORS -> CapabilityStatus(
            SupportLevel.PARTIAL,
            if (supportsDocumentStartScript)
                "Blocks DeviceMotion/Orientation & Sensor APIs via document-start script (WebView has no native sensor prompt)."
            else
                "Blocks DeviceMotion/Orientation & Sensor APIs on page load (DOCUMENT_START_SCRIPT unavailable on this WebView)."
        )
        SitePermType.LOCAL_NETWORK -> CapabilityStatus(
            SupportLevel.PARTIAL,
            "Blocks sub-resource requests from public sites to localhost/LAN IPs in shouldInterceptRequest (no native PNA prompt in WebView)."
        )
        SitePermType.NOTIFICATIONS -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "Android WebView does not support the Web Push or Notification permission API."
        )
        SitePermType.NFC -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "Web NFC (NDEFReader) is not supported in Android WebView."
        )
        SitePermType.USB -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "WebUSB (navigator.usb) is not supported in Android WebView."
        )
        SitePermType.SERIAL -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "Web Serial (navigator.serial) is not supported in Android WebView."
        )
        SitePermType.HID -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "WebHID (navigator.hid) is not supported in Android WebView."
        )
        SitePermType.FILE_EDITING -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "File System Access API (direct local file editing) is not supported in Android WebView."
        )
        SitePermType.VR -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "WebXR virtual reality sessions are not supported in Android WebView."
        )
        SitePermType.AR -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "WebXR augmented reality sessions are not supported in Android WebView."
        )
        SitePermType.DEVICE_USE -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "Idle Detection API is not supported in Android WebView."
        )
    }

    fun contentCapability(type: SiteContentType): CapabilityStatus = when (type) {
        SiteContentType.JAVASCRIPT -> CapabilityStatus(
            SupportLevel.FULL,
            "Controls WebSettings.javaScriptEnabled globally and per active site."
        )
        SiteContentType.THIRD_PARTY_COOKIES -> CapabilityStatus(
            SupportLevel.FULL,
            "Controls CookieManager.setAcceptThirdPartyCookies globally and per active site (always off in Incognito)."
        )
        SiteContentType.POPUPS_REDIRECTS -> CapabilityStatus(
            SupportLevel.FULL,
            "Controls javaScriptCanOpenWindowsAutomatically and pop-up/window interception per site."
        )
        SiteContentType.SOUND -> if (supportsMuteAudio) {
            CapabilityStatus(
                SupportLevel.FULL,
                "Uses androidx.webkit WebViewCompat.setAudioMuted (MUTE_AUDIO supported)."
            )
        } else {
            CapabilityStatus(
                SupportLevel.PARTIAL,
                "MUTE_AUDIO is unavailable on this WebView; mutes HTML5 media elements via script when JavaScript is enabled."
            )
        }
        SiteContentType.INTRUSIVE_ADS -> CapabilityStatus(
            SupportLevel.FULL,
            "Uses Nova's fast in-memory HashSet ad & tracker blocker with per-site exceptions."
        )
        SiteContentType.ADULT_CONTENT -> CapabilityStatus(
            SupportLevel.PARTIAL,
            "Uses Nova's built-in 18+ ad & adult domain HashSet with per-site exceptions; cannot catch every unlisted domain."
        )
        SiteContentType.PROTECTED_CONTENT -> CapabilityStatus(
            SupportLevel.FULL,
            "Controls PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID (asks before allowing DRM media IDs)."
        )
        SiteContentType.AUTOMATIC_VERIFICATION -> when {
            supportsMediaIntegrity || supportsAttributionBehavior -> CapabilityStatus(
                SupportLevel.PARTIAL,
                "Uses WebView Media Integrity API / Attribution Registration checks. Full Chrome Private State Tokens are not exposed in WebView."
            )
            else -> CapabilityStatus(
                SupportLevel.UNSUPPORTED,
                "Neither WEBVIEW_MEDIA_INTEGRITY_API_STATUS nor ATTRIBUTION_REGISTRATION_BEHAVIOR is supported by this WebView."
            )
        }
        SiteContentType.ON_DEVICE_SITE_DATA -> CapabilityStatus(
            SupportLevel.FULL,
            "Controls cookies, DOM storage (localStorage/IndexedDB), and WebSQL database per site."
        )
        SiteContentType.DESKTOP_SITE -> CapabilityStatus(
            SupportLevel.FULL,
            "Applies Desktop Chrome user-agent globally or per site."
        )
        SiteContentType.BACKGROUND_SYNC -> CapabilityStatus(
            SupportLevel.UNSUPPORTED,
            "W3C Background Sync API is not supported in Android WebView."
        )
    }
}
