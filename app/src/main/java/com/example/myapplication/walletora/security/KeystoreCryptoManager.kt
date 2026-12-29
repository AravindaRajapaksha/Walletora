package com.example.myapplication.walletora.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Provides vetted AES-256-GCM authenticated encryption backed by Android Keystore
 * for the local SQLCipher database passphrase and encrypted local attachments,
 * plus PBKDF2-HMAC-SHA256 key derivation for password-protected portable backups and PIN verifiers.
 *
 * Never hardcodes secret keys or logs secret material.
 */
class KeystoreCryptoManager(
    private val context: Context? = null,
) {
    private val secureRandom = SecureRandom()

    /** Ephemeral random 256-bit key used strictly when context == null (JVM unit tests only). */
    private val ephemeralJvmTestKey: SecretKey by lazy {
        SecretKeySpec(ByteArray(32).also { secureRandom.nextBytes(it) }, "AES")
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val MASTER_KEY_ALIAS = "walletora_master_aes_gcm_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val DB_KEY_FILE_NAME = "walletora_db_key.bin"
        const val PBKDF2_BACKUP_ITERATIONS = 210_000
        const val PBKDF2_PIN_ITERATIONS = 120_000
        const val KEY_LENGTH_BITS = 256
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        if (context == null) return ephemeralJvmTestKey
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_LENGTH_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    /**
     * Returns or generates a 32-byte random passphrase for SQLCipher, wrapped with Android Keystore
     * AES-256-GCM and stored in app-private noBackupFilesDir.
     */
    fun getOrCreateDatabasePassphrase(): ByteArray {
        val ctx = requireNotNull(context) { "Android Context required for Keystore passphrase" }
        val keyDir = ctx.noBackupFilesDir ?: ctx.filesDir
        val keyFile = File(keyDir, DB_KEY_FILE_NAME)
        if (keyFile.exists()) {
            val wrapped = keyFile.readBytes()
            return decryptWithKeystore(wrapped)
        }
        val rawPassphrase = ByteArray(32).also { secureRandom.nextBytes(it) }
        val wrapped = encryptWithKeystore(rawPassphrase)
        keyFile.writeBytes(wrapped)
        return rawPassphrase
    }

    fun encryptWithKeystore(plaintext: ByteArray, associatedData: ByteArray? = null): ByteArray {
        val key = getOrCreateKeystoreKey()
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        if (context == null) {
            val iv = ByteArray(GCM_IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        } else {
            cipher.init(Cipher.ENCRYPT_MODE, key)
        }
        if (associatedData != null) cipher.updateAAD(associatedData)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        return ByteBuffer.allocate(4 + iv.size + ciphertext.size)
            .putInt(iv.size)
            .put(iv)
            .put(ciphertext)
            .array()
    }

    fun decryptWithKeystore(payload: ByteArray, associatedData: ByteArray? = null): ByteArray {
        val key = getOrCreateKeystoreKey()
        val buffer = ByteBuffer.wrap(payload)
        require(buffer.remaining() > 4) { "Invalid encrypted payload" }
        val ivLen = buffer.int
        require(ivLen in 12..16 && buffer.remaining() > ivLen) { "Invalid IV length" }
        val iv = ByteArray(ivLen).also { buffer.get(it) }
        val ciphertext = ByteArray(buffer.remaining()).also { buffer.get(it) }
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        if (associatedData != null) cipher.updateAAD(associatedData)
        return cipher.doFinal(ciphertext)
    }

    // Password-based AES-256-GCM (pure JCA, fully unit-testable on JVM + Android)
    fun deriveAesKeyFromPassword(
        password: CharArray,
        salt: ByteArray,
        iterations: Int = PBKDF2_BACKUP_ITERATIONS,
    ): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
        val secret = factory.generateSecret(spec)
        spec.clearPassword()
        val encoded = secret.encoded
        return SecretKeySpec(encoded, "AES")
    }

    fun generateRandomBytes(length: Int): ByteArray = ByteArray(length).also { secureRandom.nextBytes(it) }

    fun encryptAesGcm(
        key: SecretKey,
        plaintext: ByteArray,
        associatedData: ByteArray? = null,
    ): Pair<ByteArray, ByteArray> {
        val iv = generateRandomBytes(GCM_IV_LENGTH_BYTES)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        if (associatedData != null) cipher.updateAAD(associatedData)
        val ciphertext = cipher.doFinal(plaintext)
        return iv to ciphertext
    }

    fun decryptAesGcm(
        key: SecretKey,
        iv: ByteArray,
        ciphertext: ByteArray,
        associatedData: ByteArray? = null,
    ): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        if (associatedData != null) cipher.updateAAD(associatedData)
        return cipher.doFinal(ciphertext)
    }

    fun hashPinVerifier(pin: CharArray, salt: ByteArray): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pin, salt, PBKDF2_PIN_ITERATIONS, KEY_LENGTH_BITS)
        val hash = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return hash
    }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
