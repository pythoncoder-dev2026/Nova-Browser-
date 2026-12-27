package com.python.Nova.model

const val WEB_APP_DOMAIN_SUFFIX = ".webapps.invalid"

val WEB_APP_ICON_COLORS = listOf(
    0xFF4F46E5L, // Indigo
    0xFF0284C7L, // Sky
    0xFF059669L, // Emerald
    0xFFD97706L, // Amber
    0xFFDC2626L, // Red
    0xFF7C3AEDL, // Violet
    0xFFDB2777L, // Pink
    0xFF0F766EL  // Teal
)

val WEB_APP_ICON_EMOJIS = listOf(
    "🌐", "⚡", "🧮", "📝", "🎮", "🎵", "📊", "🛠️", "📷", "📚", "💬", "🗂️"
)

data class WebAppEntry(
    val id: String,
    val name: String,
    val entryFile: String = "index.html",
    val iconEmoji: String = "🌐",
    val iconColorArgb: Long = 0xFF4F46E5L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val totalBytes: Long = 0L,
    val fileCount: Int = 1,
    val isTemporary: Boolean = false
) {
    val host: String
        get() = "$id$WEB_APP_DOMAIN_SUFFIX"

    val originUrl: String
        get() = "https://$host/"

    val launchUrl: String
        get() = if (entryFile.equals("index.html", ignoreCase = true) || entryFile.isBlank()) {
            originUrl
        } else {
            val clean = entryFile.trimStart('/')
            "$originUrl$clean"
        }
}

data class WebAppFileInfo(
    val relativePath: String,
    val sizeBytes: Long,
    val isEditableText: Boolean
)

data class PendingWebAppDraft(
    val tempId: String,
    val suggestedName: String,
    val sourceLabel: String,
    val entryFile: String,
    val totalBytes: Long,
    val fileCount: Int
)

enum class AppPermissionKind {
    CAMERA,
    MICROPHONE,
    LOCATION,
    NOTIFICATIONS,
    PHOTOS_MEDIA,
    FILES_FOLDER,
    BLUETOOTH_NEARBY,
    LOCAL_NETWORK,
    VPN,
    OVERLAY,
    INSTALL_UPDATES,
    BIOMETRICS
}

enum class AppPermissionStatus {
    GRANTED,
    DENIED,
    PERMANENTLY_DENIED,
    NOT_REQUESTED,
    ZERO_PERMISSION,
    NOT_USED,
    UNAVAILABLE
}

data class AppPermissionItemState(
    val kind: AppPermissionKind,
    val titleEn: String,
    val titleHi: String,
    val summaryEn: String,
    val summaryHi: String,
    val status: AppPermissionStatus,
    val detail: String = "",
    val canRequestDirectly: Boolean = false,
    val opensSystemSettings: Boolean = false,
    val opensSiteSettings: Boolean = false,
    val isFolderPicker: Boolean = false
) {
    fun title(isHindi: Boolean): String = if (isHindi) titleHi else titleEn
    fun summary(isHindi: Boolean): String = if (isHindi) summaryHi else summaryEn
}

data class PermissionRationaleRequest(
    val kind: AppPermissionKind,
    val titleEn: String,
    val titleHi: String,
    val messageEn: String,
    val messageHi: String,
    val showDeniedGuide: Boolean = false,
    val settingsHintEn: String = "",
    val settingsHintHi: String = "",
    val onAllow: () -> Unit = {},
    val onOpenSettings: (() -> Unit)? = null,
    val onDismiss: () -> Unit = {}
) {
    fun title(isHindi: Boolean): String = if (isHindi) titleHi else titleEn
    fun message(isHindi: Boolean): String = if (isHindi) messageHi else messageEn
    fun settingsHint(isHindi: Boolean): String = if (isHindi) settingsHintHi else settingsHintEn
}
