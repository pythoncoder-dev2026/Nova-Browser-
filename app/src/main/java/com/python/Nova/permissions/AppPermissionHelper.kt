package com.python.Nova.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.python.Nova.download.DownloadStorageHelper
import com.python.Nova.model.AppPermissionItemState
import com.python.Nova.model.AppPermissionKind
import com.python.Nova.model.AppPermissionStatus
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.PermissionRationaleRequest
import com.python.Nova.notification.NovaNotificationHelper
import kotlinx.coroutines.flow.first

private val Context.permMetaDataStore: DataStore<Preferences> by preferencesDataStore(name = "nova_app_permissions")

/**
 * Single source of truth for inspecting real Android permission states,
 * remembering only whether the user was already asked/denied (to prevent nagging),
 * and building bilingual (English/Hindi) rationale popups before system prompts.
 */
class AppPermissionHelper(private val context: Context) {

    private fun askedKey(kind: AppPermissionKind) = booleanPreferencesKey("asked_${kind.name.lowercase()}")
    private fun deniedKey(kind: AppPermissionKind) = booleanPreferencesKey("denied_${kind.name.lowercase()}")

    suspend fun wasAsked(kind: AppPermissionKind): Boolean =
        context.permMetaDataStore.data.first()[askedKey(kind)] ?: false

    suspend fun wasUserDenied(kind: AppPermissionKind): Boolean =
        context.permMetaDataStore.data.first()[deniedKey(kind)] ?: false

    suspend fun markAsked(kind: AppPermissionKind) {
        context.permMetaDataStore.edit { it[askedKey(kind)] = true }
    }

    suspend fun markDenied(kind: AppPermissionKind, denied: Boolean) {
        context.permMetaDataStore.edit {
            it[askedKey(kind)] = true
            it[deniedKey(kind)] = denied
        }
    }

    fun isRuntimeGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun isNotificationGranted(): Boolean = NovaNotificationHelper.hasSystemPermission(context)

    fun isOverlayGranted(): Boolean = Settings.canDrawOverlays(context)

    fun isInstallUpdatesGranted(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun isVpnGranted(): Boolean = runCatching { VpnService.prepare(context) == null }.getOrDefault(false)

    fun isBiometricAvailable(): Boolean = runCatching {
        val bm = BiometricManager.from(context)
        val res = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        res == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    fun isPermanentlyDenied(activity: Activity?, permission: String, wasPreviouslyAsked: Boolean): Boolean {
        if (isRuntimeGranted(permission)) return false
        if (!wasPreviouslyAsked) return false
        if (activity == null) return false
        return !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }

    suspend fun buildAllStates(activity: Activity?, settings: NovaSettings): List<AppPermissionItemState> {
        val prefs = context.permMetaDataStore.data.first()
        fun asked(k: AppPermissionKind) = prefs[askedKey(k)] ?: false
        fun deniedFlag(k: AppPermissionKind) = prefs[deniedKey(k)] ?: false

        fun runtimeStatus(kind: AppPermissionKind, perm: String): AppPermissionStatus {
            if (isRuntimeGranted(perm)) return AppPermissionStatus.GRANTED
            val wasAsk = asked(kind)
            return when {
                isPermanentlyDenied(activity, perm, wasAsk) -> AppPermissionStatus.PERMANENTLY_DENIED
                wasAsk || deniedFlag(kind) -> AppPermissionStatus.DENIED
                else -> AppPermissionStatus.NOT_REQUESTED
            }
        }

        val notifStatus = when {
            isNotificationGranted() -> AppPermissionStatus.GRANTED
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                runtimeStatus(AppPermissionKind.NOTIFICATIONS, Manifest.permission.POST_NOTIFICATIONS)
            else -> AppPermissionStatus.DENIED
        }

        val hasCustomFolder = settings.downloadFolderUri.isNotBlank()
        val folderValid = hasCustomFolder && DownloadStorageHelper.hasValidTreeAccess(context, settings.downloadFolderUri)
        val folderStatus = when {
            folderValid -> AppPermissionStatus.GRANTED
            hasCustomFolder && !folderValid -> AppPermissionStatus.DENIED
            else -> AppPermissionStatus.ZERO_PERMISSION
        }

        val bioAvailable = isBiometricAvailable()

        return listOf(
            AppPermissionItemState(
                kind = AppPermissionKind.CAMERA,
                titleEn = "Camera",
                titleHi = "कैमरा",
                summaryEn = "Only used when a website or web app requests video/camera access. QR scanning uses Google Code Scanner with no camera permission.",
                summaryHi = "केवल तब उपयोग किया जाता है जब कोई वेबसाइट या वेब ऐप कैमरा मांगे। QR स्कैन बिना कैमरा अनुमति के चलता है।",
                status = runtimeStatus(AppPermissionKind.CAMERA, Manifest.permission.CAMERA),
                canRequestDirectly = true,
                opensSystemSettings = true
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.MICROPHONE,
                titleEn = "Microphone",
                titleHi = "माइक्रोफ़ोन",
                summaryEn = "Only used when a website or web app asks to record audio. Voice search uses Android's built-in prompt.",
                summaryHi = "केवल तब उपयोग किया जाता है जब कोई वेबसाइट या वेब ऐप ऑडियो रिकॉर्ड करना चाहे। वॉइस सर्च Android के अपने सिस्टम से चलता है।",
                status = runtimeStatus(AppPermissionKind.MICROPHONE, Manifest.permission.RECORD_AUDIO),
                canRequestDirectly = true,
                opensSystemSettings = true
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.LOCATION,
                titleEn = "Location",
                titleHi = "लोकेशन",
                summaryEn = "Approximate location only, asked when a website or web app requests it. Blocked while Tor is on.",
                summaryHi = "केवल अनुमानित लोकेशन, जब कोई वेबसाइट या वेब ऐप मांगे। Tor चालू रहने पर ब्लॉक रहती है।",
                status = runtimeStatus(AppPermissionKind.LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                canRequestDirectly = true,
                opensSystemSettings = true
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.NOTIFICATIONS,
                titleEn = "Notifications",
                titleHi = "नोटिफ़िकेशन",
                summaryEn = "Download progress, completed downloads, and browser alerts.",
                summaryHi = "डाउनलोड प्रगति, पूर्ण डाउनलोड और ब्राउज़र अलर्ट दिखाने के लिए।",
                status = notifStatus,
                canRequestDirectly = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && notifStatus != AppPermissionStatus.PERMANENTLY_DENIED,
                opensSystemSettings = true
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.PHOTOS_MEDIA,
                titleEn = "Photos & media",
                titleHi = "फ़ोटो और मीडिया",
                summaryEn = "Uses Android's zero-permission Photo Picker. Nova Browser has no broad access to your gallery.",
                summaryHi = "Android के सुरक्षित Photo Picker का उपयोग करता है। Nova Browser को आपकी पूरी गैलरी की अनुमति नहीं है।",
                status = AppPermissionStatus.ZERO_PERMISSION
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.FILES_FOLDER,
                titleEn = "Files & folder access",
                titleHi = "फ़ाइलें और फ़ोल्डर",
                summaryEn = "Uses Android's folder picker (SAF). Pick a custom folder for downloads or stay on the default Downloads folder.",
                summaryHi = "Android के फ़ोल्डर पिकर (SAF) का उपयोग करता है। कस्टम डाउनलोड फ़ोल्डर चुनें या डिफ़ॉल्ट Downloads उपयोग करें।",
                status = folderStatus,
                detail = if (hasCustomFolder) settings.downloadFolderLabel.ifBlank { settings.downloadFolderUri } else DownloadStorageHelper.DEFAULT_FOLDER_LABEL,
                isFolderPicker = true
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.BLUETOOTH_NEARBY,
                titleEn = "Bluetooth / nearby devices",
                titleHi = "ब्लूटूथ / पास के डिवाइस",
                summaryEn = "Not requested or used by Nova Browser. No manifest permission is declared.",
                summaryHi = "Nova Browser को ब्लूटूथ या पास के डिवाइस की अनुमति की आवश्यकता नहीं है।",
                status = AppPermissionStatus.NOT_USED
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.LOCAL_NETWORK,
                titleEn = "Local network",
                titleHi = "लोकल नेटवर्क",
                summaryEn = "Blocked by default so websites cannot scan your Wi-Fi router or localhost. Manage per site in Site settings.",
                summaryHi = "डिफ़ॉल्ट रूप से ब्लॉक रहता है ताकि वेबसाइटें आपके लोकल नेटवर्क या राउटर को स्कैन न कर सकें।",
                status = AppPermissionStatus.ZERO_PERMISSION,
                opensSiteSettings = true
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.VPN,
                titleEn = "VPN",
                titleHi = "VPN",
                summaryEn = "App-scoped WireGuard tunnel strictly for Nova Browser traffic.",
                summaryHi = "केवल Nova Browser ट्रैफ़िक के लिए इन-ऐप WireGuard VPN टनल।",
                status = if (isVpnGranted()) AppPermissionStatus.GRANTED else {
                    if (deniedFlag(AppPermissionKind.VPN)) AppPermissionStatus.DENIED else AppPermissionStatus.NOT_REQUESTED
                },
                opensSystemSettings = true
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.OVERLAY,
                titleEn = "Display over other apps",
                titleHi = "अन्य ऐप्स के ऊपर दिखाना",
                summaryEn = "Needed only when you open a webpage in the floating bubble window.",
                summaryHi = "केवल फ़्लोटिंग विंडो / बबल में वेबपेज खोलने के लिए आवश्यक।",
                status = if (isOverlayGranted()) AppPermissionStatus.GRANTED else {
                    if (deniedFlag(AppPermissionKind.OVERLAY)) AppPermissionStatus.DENIED else AppPermissionStatus.NOT_REQUESTED
                },
                opensSystemSettings = true
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.INSTALL_UPDATES,
                titleEn = "Install updates",
                titleHi = "अपडेट इंस्टॉल करें",
                summaryEn = "Needed only when installing a signed Nova Browser APK update from your configured repository.",
                summaryHi = "केवल सत्यापित Nova Browser APK अपडेट इंस्टॉल करने के लिए आवश्यक।",
                status = if (isInstallUpdatesGranted()) AppPermissionStatus.GRANTED else {
                    if (deniedFlag(AppPermissionKind.INSTALL_UPDATES)) AppPermissionStatus.DENIED else AppPermissionStatus.NOT_REQUESTED
                },
                opensSystemSettings = true
            ),
            AppPermissionItemState(
                kind = AppPermissionKind.BIOMETRICS,
                titleEn = "Biometrics",
                titleHi = "बायोमेट्रिक्स",
                summaryEn = "Used for App Lock, Private Bookmarks, Password Manager, and Media Vault.",
                summaryHi = "ऐप लॉक, निजी बुकमार्क, पासवर्ड मैनेजर और मीडिया वॉल्ट को सुरक्षित रखने के लिए।",
                status = if (bioAvailable) AppPermissionStatus.GRANTED else AppPermissionStatus.UNAVAILABLE,
                opensSystemSettings = true
            )
        )
    }

    fun buildRationale(
        kind: AppPermissionKind,
        onAllow: () -> Unit,
        onDismiss: () -> Unit = {}
    ): PermissionRationaleRequest = when (kind) {
        AppPermissionKind.CAMERA -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Allow Camera access?",
            titleHi = "कैमरा अनुमति दें?",
            messageEn = "A website or web app wants to use your camera. Nova Browser never uses your camera in the background.",
            messageHi = "एक वेबसाइट या वेब ऐप आपका कैमरा उपयोग करना चाहता है। Nova Browser पृष्ठभूमि में कभी कैमरे का उपयोग नहीं करता।",
            onAllow = onAllow,
            onDismiss = onDismiss
        )
        AppPermissionKind.MICROPHONE -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Allow Microphone access?",
            titleHi = "माइक्रोफ़ोन अनुमति दें?",
            messageEn = "A website or web app wants to use your microphone to record audio or start a voice call.",
            messageHi = "एक वेबसाइट या वेब ऐप ऑडियो रिकॉर्ड करने या कॉल के लिए आपका माइक्रोफ़ोन उपयोग करना चाहता है।",
            onAllow = onAllow,
            onDismiss = onDismiss
        )
        AppPermissionKind.LOCATION -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Allow Location access?",
            titleHi = "लोकेशन अनुमति दें?",
            messageEn = "Nova Browser needs approximate location permission only to share it with the site you allowed.",
            messageHi = "केवल आपके द्वारा अनुमत वेबसाइट के साथ अनुमानित लोकेशन साझा करने के लिए यह अनुमति चाहिए।",
            onAllow = onAllow,
            onDismiss = onDismiss
        )
        AppPermissionKind.NOTIFICATIONS -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Allow Notifications?",
            titleHi = "नोटिफ़िकेशन अनुमति दें?",
            messageEn = "Turn on notifications so Nova Browser can show download progress, completed downloads, and save alerts.",
            messageHi = "डाउनलोड प्रगति, पूर्ण डाउनलोड और सेव अलर्ट दिखाने के लिए नोटिफ़िकेशन अनुमति आवश्यक है।",
            onAllow = onAllow,
            onDismiss = onDismiss
        )
        AppPermissionKind.OVERLAY -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Display over other apps",
            titleHi = "अन्य ऐप्स के ऊपर दिखाना",
            messageEn = "Android requires this setting so Nova Browser can open pages in a floating window you can drag, resize, and minimize to a bubble.",
            messageHi = "फ़्लोटिंग विंडो और बबल में वेबपेज खोलने के लिए Android की यह अनुमति सेटिंग में चालू करनी होगी।",
            onAllow = onAllow,
            onDismiss = onDismiss
        )
        AppPermissionKind.INSTALL_UPDATES -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Allow installing updates?",
            titleHi = "अपडेट इंस्टॉल करने की अनुमति दें?",
            messageEn = "To install a verified Nova Browser update APK, enable 'Install unknown apps' for Nova Browser in Android settings.",
            messageHi = "सत्यापित Nova Browser अपडेट APK इंस्टॉल करने के लिए Android सेटिंग में 'Install unknown apps' चालू करें।",
            onAllow = onAllow,
            onDismiss = onDismiss
        )
        AppPermissionKind.VPN -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Allow VPN connection?",
            titleHi = "VPN कनेक्शन की अनुमति दें?",
            messageEn = "Android will ask once to let Nova Browser route its own traffic through your configured WireGuard tunnel.",
            messageHi = "Android आपसे केवल Nova Browser का ट्रैफ़िक WireGuard VPN टनल से भेजने की अनुमति मांगेगा।",
            onAllow = onAllow,
            onDismiss = onDismiss
        )
        else -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Permission required",
            titleHi = "अनुमति आवश्यक है",
            messageEn = "Grant this permission in Android Settings to use this feature.",
            messageHi = "इस फ़ीचर का उपयोग करने के लिए Android सेटिंग में यह अनुमति दें।",
            onAllow = onAllow,
            onDismiss = onDismiss
        )
    }

    fun buildDeniedGuide(
        kind: AppPermissionKind,
        onOpenSettings: () -> Unit,
        onDismiss: () -> Unit = {}
    ): PermissionRationaleRequest = when (kind) {
        AppPermissionKind.CAMERA -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Camera permission is off",
            titleHi = "कैमरा अनुमति बंद है",
            messageEn = "You previously denied camera access. You can turn it back on anytime from Settings → Permissions.",
            messageHi = "आपने पहले कैमरा अनुमति अस्वीकार कर दी थी। आप इसे सेटिंग्स → अनुमतियाँ में कभी भी चालू कर सकते हैं।",
            showDeniedGuide = true,
            settingsHintEn = "Open App info → Permissions → Camera → Allow",
            settingsHintHi = "ऐप जानकारी → अनुमतियाँ → कैमरा → अनुमति दें",
            onOpenSettings = onOpenSettings,
            onDismiss = onDismiss
        )
        AppPermissionKind.MICROPHONE -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Microphone permission is off",
            titleHi = "माइक्रोफ़ोन अनुमति बंद है",
            messageEn = "You previously denied microphone access. You can enable it anytime from Settings → Permissions.",
            messageHi = "आपने पहले माइक्रोफ़ोन अनुमति अस्वीकार कर दी थी। इसे सेटिंग्स → अनुमतियाँ से चालू किया जा सकता है।",
            showDeniedGuide = true,
            settingsHintEn = "Open App info → Permissions → Microphone → Allow",
            settingsHintHi = "ऐप जानकारी → अनुमतियाँ → माइक्रोफ़ोन → अनुमति दें",
            onOpenSettings = onOpenSettings,
            onDismiss = onDismiss
        )
        AppPermissionKind.LOCATION -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Location permission is off",
            titleHi = "लोकेशन अनुमति बंद है",
            messageEn = "You previously denied location access. You can enable it anytime from Settings → Permissions.",
            messageHi = "आपने पहले लोकेशन अनुमति अस्वीकार कर दी थी। इसे सेटिंग्स → अनुमतियाँ से चालू किया जा सकता है।",
            showDeniedGuide = true,
            settingsHintEn = "Open App info → Permissions → Location → Allow",
            settingsHintHi = "ऐप जानकारी → अनुमतियाँ → लोकेशन → अनुमति दें",
            onOpenSettings = onOpenSettings,
            onDismiss = onDismiss
        )
        AppPermissionKind.NOTIFICATIONS -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Notifications are blocked",
            titleHi = "नोटिफ़िकेशन ब्लॉक हैं",
            messageEn = "Downloads still work in the background. To see alerts, turn on notifications in Android Settings.",
            messageHi = "डाउनलोड फिर भी काम करते रहेंगे। अलर्ट देखने के लिए Android सेटिंग में नोटिफ़िकेशन चालू करें।",
            showDeniedGuide = true,
            settingsHintEn = "Open App notifications → Allow notifications",
            settingsHintHi = "ऐप नोटिफ़िकेशन → नोटिफ़िकेशन चालू करें",
            onOpenSettings = onOpenSettings,
            onDismiss = onDismiss
        )
        else -> PermissionRationaleRequest(
            kind = kind,
            titleEn = "Permission is disabled",
            titleHi = "अनुमति बंद है",
            messageEn = "Enable this permission in Android Settings to use the feature.",
            messageHi = "इस फ़ीचर के लिए Android सेटिंग में अनुमति चालू करें।",
            showDeniedGuide = true,
            settingsHintEn = "Settings → Permissions",
            settingsHintHi = "सेटिंग्स → अनुमतियाँ",
            onOpenSettings = onOpenSettings,
            onDismiss = onDismiss
        )
    }

    fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openNotificationSettings() {
        NovaNotificationHelper.openAppNotificationSettings(context)
    }

    fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openInstallUnknownAppsSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openBiometricOrSecuritySettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure {
                runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
    }

    fun openSystemSettingsFor(kind: AppPermissionKind) {
        when (kind) {
            AppPermissionKind.NOTIFICATIONS -> openNotificationSettings()
            AppPermissionKind.OVERLAY -> openOverlaySettings()
            AppPermissionKind.INSTALL_UPDATES -> openInstallUnknownAppsSettings()
            AppPermissionKind.BIOMETRICS -> openBiometricOrSecuritySettings()
            AppPermissionKind.VPN -> {
                val intent = Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }.onFailure { openAppDetailsSettings() }
            }
            else -> openAppDetailsSettings()
        }
    }
}
