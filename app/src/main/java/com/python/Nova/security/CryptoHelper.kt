package com.python.Nova.security

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Base64
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Hardware-backed Android Keystore cryptography helpers (StrongBox when available, TEE fallback):
 * - Password Manager (AES-256-GCM, reads legacy v1 alias seamlessly)
 * - Encrypted Media Vault files (AES-256-GCM with 12-byte prepended IV)
 * - Proxy passwords & WireGuard VPN credentials in DataStore (AES-256-GCM)
 * - BiometricPrompt CryptoObject-bound unlock key (requires user authentication)
 * - Vault PIN hashing (PBKDF2WithHmacSHA256 + random salt + constant-time verify)
 * - Exact HTTPS origin normalization for strict autofill matching
 */
object CryptoHelper {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"

    private const val PASSWORD_KEY_ALIAS_V1 = "nova_passwords_aes256_v1"
    private const val PASSWORD_KEY_ALIAS = "nova_passwords_aes256_v2"
    private const val VAULT_KEY_ALIAS_V1 = "nova_vault_aes256_v1"
    private const val VAULT_KEY_ALIAS = "nova_vault_aes256_v2"
    private const val SECRETS_KEY_ALIAS = "nova_secrets_aes256_v1"
    private const val BIOMETRIC_KEY_ALIAS = "nova_biometric_gate_aes256_v1"

    private const val ENC_PREFIX = "enc_v1:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_LENGTH = 12
    private const val PIN_ITERATIONS = 120_000
    private const val PIN_KEY_BITS = 256

    @Volatile
    private var strongBoxSupported: Boolean = false

    fun init(context: Context) {
        strongBoxSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
        } else {
            false
        }
    }

    private fun getExistingKey(alias: String): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        ks.getKey(alias, null) as? SecretKey
    }.getOrNull()

    private fun deleteKey(alias: String) {
        runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        }
    }

    private fun getOrCreateKey(
        alias: String,
        requireUserAuth: Boolean = false
    ): SecretKey {
        getExistingKey(alias)?.let { return it }
        return if (strongBoxSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                generateAesKey(alias, requireUserAuth, useStrongBox = true)
            } catch (_: StrongBoxUnavailableException) {
                generateAesKey(alias, requireUserAuth, useStrongBox = false)
            } catch (_: Exception) {
                generateAesKey(alias, requireUserAuth, useStrongBox = false)
            }
        } else {
            generateAesKey(alias, requireUserAuth, useStrongBox = false)
        }
    }

    private fun generateAesKey(
        alias: String,
        requireUserAuth: Boolean,
        useStrongBox: Boolean
    ): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)

        if (useStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setIsStrongBoxBacked(true)
        }
        if (requireUserAuth) {
            builder.setUserAuthenticationRequired(true)
            builder.setInvalidatedByBiometricEnrollment(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            }
        }
        generator.init(builder.build())
        return generator.generateKey()
    }

    /**
     * Creates an initialized AES-256-GCM cipher backed by a user-authentication-required Keystore key
     * for binding to BiometricPrompt.CryptoObject. Recreates key once if permanently invalidated.
     */
    fun createBiometricUnlockCipher(): Cipher? {
        return try {
            val key = getOrCreateKey(BIOMETRIC_KEY_ALIAS, requireUserAuth = true)
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        } catch (_: KeyPermanentlyInvalidatedException) {
            deleteKey(BIOMETRIC_KEY_ALIAS)
            runCatching {
                val fresh = getOrCreateKey(BIOMETRIC_KEY_ALIAS, requireUserAuth = true)
                Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, fresh) }
            }.getOrNull()
        } catch (_: Exception) {
            null
        }
    }

    fun resetBiometricUnlockKey() {
        deleteKey(BIOMETRIC_KEY_ALIAS)
    }

    data class EncryptedPayload(val ciphertextBase64: String, val ivBase64: String)

    fun encryptPassword(plainText: String): EncryptedPayload {
        val key = getOrCreateKey(PASSWORD_KEY_ALIAS)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ciphertextBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        )
    }

    fun decryptPassword(ciphertextBase64: String, ivBase64: String): Result<String> {
        val iv = runCatching { Base64.decode(ivBase64, Base64.NO_WRAP) }.getOrElse { return Result.failure(it) }
        val ciphertext = runCatching { Base64.decode(ciphertextBase64, Base64.NO_WRAP) }.getOrElse { return Result.failure(it) }
        // Try v2 StrongBox-preferred key first, fall back to v1 key for existing user passwords.
        val v2Result = runCatching { decryptWithKey(getOrCreateKey(PASSWORD_KEY_ALIAS), ciphertext, iv) }
        if (v2Result.isSuccess) return v2Result
        val legacyKey = getExistingKey(PASSWORD_KEY_ALIAS_V1) ?: return v2Result
        return runCatching { decryptWithKey(legacyKey, ciphertext, iv) }
    }

    private fun decryptWithKey(key: SecretKey, ciphertext: ByteArray, iv: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    /**
     * Encrypts sensitive preferences (proxy password, WireGuard VPN config) using StrongBox/Keystore AES-GCM.
     * Blank input stays blank so empty fields are distinguishable.
     */
    fun encryptSecret(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return runCatching {
            val key = getOrCreateKey(SECRETS_KEY_ALIAS)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
            "$ENC_PREFIX$ivB64:$ctB64"
        }.getOrDefault("")
    }

    /**
     * Decrypts a DataStore secret previously protected with [encryptSecret].
     * Legacy plaintext values (without prefix) are returned unchanged and upgraded on next save.
     */
    fun decryptSecret(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(ENC_PREFIX)) return stored
        val parts = stored.removePrefix(ENC_PREFIX).split(":")
        if (parts.size != 2) return ""
        return runCatching {
            val key = getOrCreateKey(SECRETS_KEY_ALIAS)
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            decryptWithKey(key, ct, iv)
        }.getOrDefault("")
    }

    /**
     * Encrypts a file into the hidden vault folder with format:
     * [12-byte random IV][AES-256-GCM ciphertext stream + 16-byte tag].
     */
    fun encryptFileToVault(source: File, destEncrypted: File): Result<String> = runCatching {
        destEncrypted.parentFile?.mkdirs()
        val key = getOrCreateKey(VAULT_KEY_ALIAS)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv.size == IV_LENGTH) { "Unexpected GCM IV length" }

        FileInputStream(source).use { input ->
            FileOutputStream(destEncrypted).use { rawOut ->
                rawOut.write(iv)
                javax.crypto.CipherOutputStream(rawOut, cipher).use { cipherOut ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        cipherOut.write(buf, 0, read)
                    }
                }
            }
        }
        Base64.encodeToString(iv, Base64.NO_WRAP)
    }

    fun encryptStreamToVault(inputStream: java.io.InputStream, destEncrypted: File): Result<Pair<String, Long>> = runCatching {
        destEncrypted.parentFile?.mkdirs()
        val key = getOrCreateKey(VAULT_KEY_ALIAS)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        var total = 0L

        inputStream.use { input ->
            FileOutputStream(destEncrypted).use { rawOut ->
                rawOut.write(iv)
                javax.crypto.CipherOutputStream(rawOut, cipher).use { cipherOut ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        cipherOut.write(buf, 0, read)
                        total += read
                    }
                }
            }
        }
        Base64.encodeToString(iv, Base64.NO_WRAP) to total
    }

    fun decryptVaultFileTo(encryptedFile: File, destPlainFile: File): Result<File> {
        val v2Result = runCatching { decryptVaultWithKey(getOrCreateKey(VAULT_KEY_ALIAS), encryptedFile, destPlainFile) }
        if (v2Result.isSuccess) return v2Result
        val legacyKey = getExistingKey(VAULT_KEY_ALIAS_V1) ?: return v2Result
        return runCatching { decryptVaultWithKey(legacyKey, encryptedFile, destPlainFile) }
    }

    private fun decryptVaultWithKey(key: SecretKey, encryptedFile: File, destPlainFile: File): File {
        require(encryptedFile.exists()) { "Encrypted vault file not found" }
        destPlainFile.parentFile?.mkdirs()
        FileInputStream(encryptedFile).use { rawIn ->
            val iv = ByteArray(IV_LENGTH)
            var offset = 0
            while (offset < IV_LENGTH) {
                val read = rawIn.read(iv, offset, IV_LENGTH - offset)
                if (read == -1) error("Corrupted vault file header")
                offset += read
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            javax.crypto.CipherInputStream(rawIn, cipher).use { cipherIn ->
                FileOutputStream(destPlainFile).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = cipherIn.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                    }
                }
            }
        }
        return destPlainFile
    }

    data class PinHash(val hashBase64: String, val saltBase64: String)

    fun hashPin(pin: String): PinHash {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val spec = PBEKeySpec(pin.toCharArray(), salt, PIN_ITERATIONS, PIN_KEY_BITS)
        val hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return PinHash(
            hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP),
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        )
    }

    fun verifyPin(pin: String, storedHashBase64: String, storedSaltBase64: String): Boolean {
        if (pin.isBlank() || storedHashBase64.isBlank() || storedSaltBase64.isBlank()) return false
        return runCatching {
            val salt = Base64.decode(storedSaltBase64, Base64.NO_WRAP)
            val expected = Base64.decode(storedHashBase64, Base64.NO_WRAP)
            val spec = PBEKeySpec(pin.toCharArray(), salt, PIN_ITERATIONS, PIN_KEY_BITS)
            val actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    /**
     * Strict HTTPS origin extractor for password autofill/save:
     * Returns null for http://, file://, nova://, or malformed URLs.
     */
    fun extractExactHttpsOrigin(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val uri = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase()?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.port
        return if (port == -1 || port == 443) "https://$host" else "https://$host:$port"
    }
}
