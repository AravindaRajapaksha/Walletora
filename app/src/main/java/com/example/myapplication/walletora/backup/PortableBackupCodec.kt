package com.example.myapplication.walletora.backup

import com.example.myapplication.walletora.data.local.WalletoraDatabase
import com.example.myapplication.walletora.data.local.entity.*
import com.example.myapplication.walletora.security.KeystoreCryptoManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException

/**
 * Storage transport abstraction designed so a future Google Account encrypted backup provider
 * (e.g., Google Drive AppData) can plug in without modifying financial business logic or format.
 */
interface BackupStorageProvider {
    val providerId: String
    val displayName: String
    val isOfflineLocal: Boolean
}

class LocalSafBackupProvider : BackupStorageProvider {
    override val providerId: String = "local_saf"
    override val displayName: String = "Local Encrypted File (Device Storage)"
    override val isOfflineLocal: Boolean = true
}

@Serializable
data class WalletoraBackupManifest(
    val formatVersion: Int = PortableBackupCodec.FORMAT_VERSION,
    val databaseSchemaVersion: Int = WalletoraDatabase.CURRENT_VERSION,
    val appVersionName: String = "1.0.0",
    val createdAtMillis: Long,
    val accountCount: Int,
    val transactionCount: Int,
    val loanCount: Int,
    val installmentPlanCount: Int,
    val recurringBillCount: Int,
    val budgetCount: Int,
    val savingsGoalCount: Int,
    val attachmentCount: Int,
    val snapshotSha256: String,
    val isPracticeWorkspace: Boolean = false,
)

@Serializable
data class WalletoraDatabaseSnapshot(
    val schemaVersion: Int = WalletoraDatabase.CURRENT_VERSION,
    val exportedAtMillis: Long,
    val isPracticeWorkspace: Boolean = false,
    val userProfile: UserProfileEntity? = null,
    val appSettings: AppSettingsEntity? = null,
    val accounts: List<AccountEntity> = emptyList(),
    val cards: List<CardEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactionHeaders: List<TransactionHeaderEntity> = emptyList(),
    val ledgerPostings: List<LedgerPostingEntity> = emptyList(),
    val recipients: List<RecipientEntity> = emptyList(),
    val transactionTemplates: List<TransactionTemplateEntity> = emptyList(),
    val attachments: List<AttachmentEntity> = emptyList(),
    val loans: List<LoanEntity> = emptyList(),
    val loanRepayments: List<LoanRepaymentEntity> = emptyList(),
    val installmentPlans: List<InstallmentPlanEntity> = emptyList(),
    val installmentSchedules: List<InstallmentScheduleEntity> = emptyList(),
    val installmentPayments: List<InstallmentPaymentEntity> = emptyList(),
    val recurringBills: List<RecurringBillEntity> = emptyList(),
    val billOccurrences: List<BillOccurrenceEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val savingsAllocations: List<SavingsAllocationEntity> = emptyList(),
    val reminderPreferences: List<ReminderPreferenceEntity> = emptyList(),
    val auditEvents: List<AuditEventEntity> = emptyList(),
)

data class DecodedBackupBundle(
    val manifest: WalletoraBackupManifest,
    val snapshot: WalletoraDatabaseSnapshot,
    val attachmentPayloads: Map<String, ByteArray>,
)

sealed class BackupDecodeResult {
    data class Success(val bundle: DecodedBackupBundle) : BackupDecodeResult()
    data class WrongPassword(val message: String = "Incorrect backup password or modified file.") : BackupDecodeResult()
    data class CorruptedOrInvalid(val message: String) : BackupDecodeResult()
    data class IncompatibleSchema(val message: String) : BackupDecodeResult()
}

/**
 * Encodes and decodes portable, password-protected `.walletora` backup files.
 *
 * Binary format (WLTRBK01):
 * - Bytes 0..7   : ASCII magic "WLTRBK01"
 * - Bytes 8..11  : Format version (Int, big-endian)
 * - Bytes 12..15 : Database schema version (Int, big-endian)
 * - Bytes 16..19 : PBKDF2 iteration count (Int, big-endian)
 * - Bytes 20..35 : 16-byte random salt
 * - Bytes 36..47 : 12-byte random AES-GCM IV
 * - Bytes 48..N  : AES-256-GCM ciphertext + 128-bit authentication tag
 *                  (Bytes 0..47 are authenticated via GCM AAD!)
 *
 * Plaintext inside AES-GCM is a ZIP archive containing:
 * - manifest.json
 * - database_snapshot.json
 * - attachments/<attachmentId>
 */
class PortableBackupCodec(
    private val cryptoManager: KeystoreCryptoManager,
) {
    companion object {
        val MAGIC_BYTES = "WLTRBK01".toByteArray(Charsets.US_ASCII)
        const val FORMAT_VERSION = 1
        private const val HEADER_SIZE_BYTES = 8 + 4 + 4 + 4 + 16 + 12 // 48 bytes
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = false
        }
    }

    fun isValidBackupHeader(bytes: ByteArray): Pair<Boolean, Int> {
        if (bytes.size <= HEADER_SIZE_BYTES + 16) return false to -1
        for (i in MAGIC_BYTES.indices) {
            if (bytes[i] != MAGIC_BYTES[i]) return false to -1
        }
        val buf = ByteBuffer.wrap(bytes, 8, 8)
        val formatVer = buf.int
        val schemaVer = buf.int
        return (formatVer == FORMAT_VERSION) to schemaVer
    }

    fun encode(
        snapshot: WalletoraDatabaseSnapshot,
        attachmentPayloads: Map<String, ByteArray>,
        password: CharArray,
        appVersionName: String = "1.0.0",
        iterations: Int = KeystoreCryptoManager.PBKDF2_BACKUP_ITERATIONS,
    ): ByteArray {
        require(password.size >= 6) { "Backup password must be at least 6 characters" }

        val snapshotJsonBytes = json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
        val snapshotSha256 = cryptoManager.sha256Hex(snapshotJsonBytes)
        val manifest = WalletoraBackupManifest(
            formatVersion = FORMAT_VERSION,
            databaseSchemaVersion = snapshot.schemaVersion,
            appVersionName = appVersionName,
            createdAtMillis = snapshot.exportedAtMillis,
            accountCount = snapshot.accounts.count { !it.isSystem },
            transactionCount = snapshot.transactionHeaders.count { it.status == com.example.myapplication.walletora.domain.model.TransactionStatus.POSTED },
            loanCount = snapshot.loans.size,
            installmentPlanCount = snapshot.installmentPlans.size,
            recurringBillCount = snapshot.recurringBills.size,
            budgetCount = snapshot.budgets.size,
            savingsGoalCount = snapshot.savingsGoals.size,
            attachmentCount = attachmentPayloads.size,
            snapshotSha256 = snapshotSha256,
            isPracticeWorkspace = snapshot.isPracticeWorkspace,
        )
        val manifestJsonBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(manifestJsonBytes)
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("database_snapshot.json"))
                zos.write(snapshotJsonBytes)
                zos.closeEntry()

                attachmentPayloads.forEach { (attId, data) ->
                    zos.putNextEntry(ZipEntry("attachments/$attId"))
                    zos.write(data)
                    zos.closeEntry()
                }
            }
            baos.toByteArray()
        }

        val salt = cryptoManager.generateRandomBytes(16)
        val key = cryptoManager.deriveAesKeyFromPassword(password.copyOf(), salt, iterations)
        val iv = cryptoManager.generateRandomBytes(12)

        val header = ByteBuffer.allocate(HEADER_SIZE_BYTES)
            .put(MAGIC_BYTES)
            .putInt(FORMAT_VERSION)
            .putInt(snapshot.schemaVersion)
            .putInt(iterations)
            .put(salt)
            .put(iv)
            .array()

        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(zipBytes)

        return ByteBuffer.allocate(header.size + ciphertext.size)
            .put(header)
            .put(ciphertext)
            .array()
    }

    fun decode(
        encryptedBytes: ByteArray,
        password: CharArray,
        maxSupportedSchemaVersion: Int = WalletoraDatabase.CURRENT_VERSION,
    ): BackupDecodeResult {
        if (encryptedBytes.size <= HEADER_SIZE_BYTES + 16) {
            return BackupDecodeResult.CorruptedOrInvalid("File is not a valid Walletora backup.")
        }
        for (i in MAGIC_BYTES.indices) {
            if (encryptedBytes[i] != MAGIC_BYTES[i]) {
                return BackupDecodeResult.CorruptedOrInvalid("Unrecognized backup file format.")
            }
        }

        val header = encryptedBytes.copyOfRange(0, HEADER_SIZE_BYTES)
        val buf = ByteBuffer.wrap(header, 8, HEADER_SIZE_BYTES - 8)
        val formatVer = buf.int
        val schemaVer = buf.int
        val iterations = buf.int
        val salt = ByteArray(16).also { buf.get(it) }
        val iv = ByteArray(12).also { buf.get(it) }
        val ciphertext = encryptedBytes.copyOfRange(HEADER_SIZE_BYTES, encryptedBytes.size)

        if (formatVer != FORMAT_VERSION) {
            return BackupDecodeResult.IncompatibleSchema("Unsupported backup format version ($formatVer).")
        }
        if (schemaVer > maxSupportedSchemaVersion) {
            return BackupDecodeResult.IncompatibleSchema(
                "This backup was created by a newer version of Walletora (schema v$schemaVer). Update the app before restoring."
            )
        }
        if (iterations !in 10_000..2_000_000) {
            return BackupDecodeResult.CorruptedOrInvalid("Backup header parameters are corrupted.")
        }

        val key = cryptoManager.deriveAesKeyFromPassword(password.copyOf(), salt, iterations)
        val zipBytes = try {
            cryptoManager.decryptAesGcm(key, iv, ciphertext, associatedData = header)
        } catch (_: AEADBadTagException) {
            return BackupDecodeResult.WrongPassword("Incorrect password or backup file was tampered with.")
        } catch (_: Exception) {
            return BackupDecodeResult.CorruptedOrInvalid("Failed to decrypt backup file.")
        }

        return try {
            var manifestBytes: ByteArray? = null
            var snapshotBytes: ByteArray? = null
            val attachments = mutableMapOf<String, ByteArray>()

            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && !name.contains("..")) {
                        val content = zis.readBytes()
                        when {
                            name == "manifest.json" -> manifestBytes = content
                            name == "database_snapshot.json" -> snapshotBytes = content
                            name.startsWith("attachments/") -> {
                                val attId = name.removePrefix("attachments/")
                                if (attId.isNotBlank()) attachments[attId] = content
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val mBytes = manifestBytes ?: return BackupDecodeResult.CorruptedOrInvalid("Backup manifest is missing.")
            val sBytes = snapshotBytes ?: return BackupDecodeResult.CorruptedOrInvalid("Backup database snapshot is missing.")

            val manifest = json.decodeFromString<WalletoraBackupManifest>(mBytes.toString(Charsets.UTF_8))
            val actualSha = cryptoManager.sha256Hex(sBytes)
            if (actualSha != manifest.snapshotSha256) {
                return BackupDecodeResult.CorruptedOrInvalid("Backup integrity checksum mismatch.")
            }

            val snapshot = json.decodeFromString<WalletoraDatabaseSnapshot>(sBytes.toString(Charsets.UTF_8))
            BackupDecodeResult.Success(DecodedBackupBundle(manifest, snapshot, attachments))
        } catch (e: Exception) {
            BackupDecodeResult.CorruptedOrInvalid("Backup contents are corrupted: ${e.message ?: "parse error"}")
        }
    }
}
