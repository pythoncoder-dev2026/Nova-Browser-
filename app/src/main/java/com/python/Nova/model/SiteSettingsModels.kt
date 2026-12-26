package com.python.Nova.model

import android.Manifest

enum class SupportLevel(val label: String) {
    FULL("Full"),
    PARTIAL("Partial"),
    UNSUPPORTED("Not supported")
}

enum class PermDefault(val label: String) {
    ASK("Ask"),
    BLOCK("Block")
}

enum class SiteRuleValue(val label: String) {
    DEFAULT("Default"),
    ALLOW("Allow"),
    BLOCK("Block")
}

enum class SitePermType(
    val id: String,
    val displayName: String,
    val defaultValue: PermDefault,
    val allowsAskDefault: Boolean,
    val androidPermissions: List<String> = emptyList(),
    val description: String
) {
    LOCATION(
        id = "location",
        displayName = "Location",
        defaultValue = PermDefault.ASK,
        allowsAskDefault = true,
        androidPermissions = listOf(Manifest.permission.ACCESS_COARSE_LOCATION),
        description = "Share your approximate location with websites."
    ),
    CAMERA(
        id = "camera",
        displayName = "Camera",
        defaultValue = PermDefault.ASK,
        allowsAskDefault = true,
        androidPermissions = listOf(Manifest.permission.CAMERA),
        description = "Allow websites to take pictures or record video."
    ),
    MICROPHONE(
        id = "microphone",
        displayName = "Microphone",
        defaultValue = PermDefault.ASK,
        allowsAskDefault = true,
        androidPermissions = listOf(Manifest.permission.RECORD_AUDIO),
        description = "Allow websites to record audio."
    ),
    NOTIFICATIONS(
        id = "notifications",
        displayName = "Notifications",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = false,
        description = "Web Push notifications from websites."
    ),
    EMBEDDED_CONTENT(
        id = "embedded_content",
        displayName = "Embedded content",
        defaultValue = PermDefault.ASK,
        allowsAskDefault = true,
        description = "Cross-site iframes and embedded widgets."
    ),
    MOTION_SENSORS(
        id = "motion_sensors",
        displayName = "Motion sensors",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = true,
        description = "Accelerometer, gyroscope, and device orientation."
    ),
    NFC(
        id = "nfc",
        displayName = "NFC devices",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = false,
        description = "Read and write NFC tags from websites."
    ),
    USB(
        id = "usb",
        displayName = "USB",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = false,
        description = "Connect websites directly to USB hardware."
    ),
    SERIAL(
        id = "serial",
        displayName = "Serial ports",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = false,
        description = "Communicate with serial port devices."
    ),
    HID(
        id = "hid",
        displayName = "HID devices",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = false,
        description = "Access keyboards, controllers, and HID devices."
    ),
    FILE_EDITING(
        id = "file_editing",
        displayName = "File editing",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = false,
        description = "Direct File System Access editing of local files."
    ),
    CLIPBOARD(
        id = "clipboard",
        displayName = "Clipboard",
        defaultValue = PermDefault.ASK,
        allowsAskDefault = true,
        description = "Read or write text and images via navigator.clipboard."
    ),
    VR(
        id = "vr",
        displayName = "Virtual reality",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = false,
        description = "WebXR immersive VR sessions."
    ),
    AR(
        id = "ar",
        displayName = "Augmented reality",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = false,
        description = "WebXR AR camera sessions."
    ),
    DEVICE_USE(
        id = "device_use",
        displayName = "Your device use",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = false,
        description = "Detect when you are actively using your device."
    ),
    LOCAL_NETWORK(
        id = "local_network",
        displayName = "Local network",
        defaultValue = PermDefault.BLOCK,
        allowsAskDefault = true,
        description = "Allow public sites to connect to LAN / localhost addresses."
    ),
    APPS_ON_DEVICE(
        id = "apps_on_device",
        displayName = "Apps on device",
        defaultValue = PermDefault.ASK,
        allowsAskDefault = true,
        description = "Ask before opening external apps via links."
    )
}

enum class SiteContentType(
    val id: String,
    val displayName: String,
    val defaultEnabled: Boolean,
    val description: String
) {
    JAVASCRIPT(
        id = "javascript",
        displayName = "JavaScript",
        defaultEnabled = true,
        description = "Run interactive scripts on websites."
    ),
    THIRD_PARTY_COOKIES(
        id = "third_party_cookies",
        displayName = "Third-party cookies",
        defaultEnabled = false,
        description = "Allow embedded domains to store cross-site cookies."
    ),
    POPUPS_REDIRECTS(
        id = "popups_redirects",
        displayName = "Pop-ups and redirects",
        defaultEnabled = false,
        description = "Allow sites to open pop-up windows or auto-redirect."
    ),
    SOUND(
        id = "sound",
        displayName = "Sound",
        defaultEnabled = true,
        description = "Allow websites to play audio."
    ),
    INTRUSIVE_ADS(
        id = "intrusive_ads",
        displayName = "Intrusive ads",
        defaultEnabled = false,
        description = "Show ads (turn OFF to block intrusive ads and trackers)."
    ),
    ADULT_CONTENT(
        id = "adult_content",
        displayName = "18+ ads and adult sites",
        defaultEnabled = true,
        description = "Allow adult sites and 18+ ads (turn OFF to block them)."
    ),
    PROTECTED_CONTENT(
        id = "protected_content",
        displayName = "Protected content",
        defaultEnabled = true,
        description = "Ask before sites play DRM-protected media IDs."
    ),
    AUTOMATIC_VERIFICATION(
        id = "auto_verification",
        displayName = "Automatic verification",
        defaultEnabled = true,
        description = "WebView Media Integrity & attribution verification."
    ),
    ON_DEVICE_SITE_DATA(
        id = "site_data",
        displayName = "On-device site data",
        defaultEnabled = true,
        description = "Allow cookies, localStorage, and IndexedDB storage."
    ),
    DESKTOP_SITE(
        id = "desktop_site",
        displayName = "Desktop site",
        defaultEnabled = false,
        description = "Request desktop versions of websites."
    ),
    BACKGROUND_SYNC(
        id = "background_sync",
        displayName = "Background sync",
        defaultEnabled = false,
        description = "Let closed tabs sync data in the background."
    )
}

data class CapabilityStatus(
    val level: SupportLevel,
    val reason: String
)

data class SiteSettingsState(
    val permissionDefaults: Map<String, PermDefault> = emptyMap(),
    val permissionRules: Map<String, Map<String, SiteRuleValue>> = emptyMap(), // host -> (permId -> ALLOW/BLOCK)
    val contentDefaults: Map<String, Boolean> = emptyMap(), // contentId -> enabled
    val contentRules: Map<String, Map<String, Boolean>> = emptyMap() // host -> (contentId -> enabled)
) {
    fun getPermDefault(type: SitePermType): PermDefault {
        if (!type.allowsAskDefault) return PermDefault.BLOCK
        return permissionDefaults[type.id] ?: type.defaultValue
    }

    fun getSitePermRule(host: String, type: SitePermType): SiteRuleValue {
        val h = host.lowercase().trim()
        if (h.isBlank()) return SiteRuleValue.DEFAULT
        return permissionRules[h]?.get(type.id) ?: SiteRuleValue.DEFAULT
    }

    fun effectivePerm(host: String, type: SitePermType): SiteRuleValue {
        val perSite = getSitePermRule(host, type)
        if (perSite != SiteRuleValue.DEFAULT) return perSite
        return if (getPermDefault(type) == PermDefault.BLOCK) SiteRuleValue.BLOCK else SiteRuleValue.DEFAULT
    }

    fun sitesForPerm(type: SitePermType): Map<String, SiteRuleValue> {
        val out = sortedMapOf<String, SiteRuleValue>()
        permissionRules.forEach { (host, map) ->
            val v = map[type.id]
            if (v == SiteRuleValue.ALLOW || v == SiteRuleValue.BLOCK) {
                out[host] = v
            }
        }
        return out
    }

    fun getContentDefault(type: SiteContentType): Boolean =
        contentDefaults[type.id] ?: type.defaultEnabled

    fun getSiteContentOverride(host: String, type: SiteContentType): Boolean? {
        val h = host.lowercase().trim()
        if (h.isBlank()) return null
        return contentRules[h]?.get(type.id)
    }

    fun isContentEnabled(host: String?, type: SiteContentType): Boolean {
        val clean = host?.lowercase()?.trim().orEmpty()
        if (clean.isNotBlank()) {
            contentRules[clean]?.get(type.id)?.let { return it }
        }
        return getContentDefault(type)
    }

    fun sitesForContent(type: SiteContentType): Map<String, Boolean> {
        val out = sortedMapOf<String, Boolean>()
        contentRules.forEach { (host, map) ->
            map[type.id]?.let { out[host] = it }
        }
        return out
    }

    fun signature(): String =
        "${permissionDefaults.hashCode()}|${permissionRules.hashCode()}|${contentDefaults.hashCode()}|${contentRules.hashCode()}"
}

data class SiteDataStoreEntry(
    val host: String,
    val origin: String,
    val storageBytes: Long,
    val trackedBytes: Long,
    val quotaBytes: Long,
    val hasWebStorage: Boolean
) {
    val displayBytes: Long
        get() = maxOf(storageBytes, trackedBytes)
}

data class PendingOsPermissionRequest(
    val permissions: List<String>,
    val origin: String,
    val permType: SitePermType,
    val remember: Boolean,
    val isIncognito: Boolean,
    val onResult: (granted: Boolean) -> Unit
)
