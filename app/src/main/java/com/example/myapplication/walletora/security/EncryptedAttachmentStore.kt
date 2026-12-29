package com.example.myapplication.walletora.security

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.myapplication.walletora.data.local.entity.AttachmentEntity
import java.io.File
import java.util.UUID

sealed class AttachmentImportResult {
    data class Success(val entity: AttachmentEntity) : AttachmentImportResult()
    data class Error(val message: String) : AttachmentImportResult()
}

/**
 * Stores receipt images and PDF documents encrypted at rest (AES-256-GCM backed by Android Keystore)
 * inside app-private storage (`filesDir/attachments/`).
 * Validates MIME types and enforces a 15 MB size limit. Handles missing files gracefully.
 */
class EncryptedAttachmentStore(
    private val context: Context,
    private val cryptoManager: KeystoreCryptoManager,
    private val directoryName: String = DEFAULT_ATTACHMENTS_DIR,
) {
    companion object {
        const val MAX_ATTACHMENT_BYTES = 15L * 1024L * 1024L // 15 MB
        val ALLOWED_MIME_TYPES = setOf(
            "image/jpeg",
            "image/png",
            "image/webp",
            "image/heic",
            "image/heif",
            "application/pdf",
        )
        const val DEFAULT_ATTACHMENTS_DIR = "attachments"
        const val PRACTICE_ATTACHMENTS_DIR = "attachments_practice"
    }

    private fun attachmentsDir(): File {
        val dir = File(context.filesDir, directoryName)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun importFromUri(
        uri: Uri,
        transactionId: String?,
        entityType: String = "TRANSACTION",
        entityId: String = transactionId ?: UUID.randomUUID().toString(),
    ): AttachmentImportResult {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)?.lowercase() ?: "application/octet-stream"
        if (mimeType !in ALLOWED_MIME_TYPES) {
            return AttachmentImportResult.Error("Unsupported file type ($mimeType). Attach a JPG, PNG, WebP, HEIC image or PDF.")
        }

        val displayName = resolveDisplayName(uri) ?: "receipt_${System.currentTimeMillis()}"
        val rawBytes = try {
            resolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_ATTACHMENT_BYTES) {
                        return AttachmentImportResult.Error("Attachment exceeds the 15 MB size limit.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: return AttachmentImportResult.Error("Could not read selected file.")
        } catch (_: Exception) {
            return AttachmentImportResult.Error("Unable to open the selected receipt file.")
        }

        if (rawBytes.isEmpty()) {
            return AttachmentImportResult.Error("Selected file is empty.")
        }

        return saveRawBytes(
            rawBytes = rawBytes,
            displayFileName = displayName,
            mimeType = mimeType,
            transactionId = transactionId,
            entityType = entityType,
            entityId = entityId,
        )
    }

    fun saveRawBytes(
        rawBytes: ByteArray,
        displayFileName: String,
        mimeType: String,
        transactionId: String?,
        entityType: String = "TRANSACTION",
        entityId: String = transactionId ?: UUID.randomUUID().toString(),
        forcedId: String? = null,
    ): AttachmentImportResult {
        if (rawBytes.size > MAX_ATTACHMENT_BYTES) {
            return AttachmentImportResult.Error("Attachment exceeds the 15 MB size limit.")
        }
        val id = forcedId ?: UUID.randomUUID().toString()
        val relativePath = "$directoryName/$id.enc"
        val outFile = File(context.filesDir, relativePath)
        outFile.parentFile?.mkdirs()

        val checksum = cryptoManager.sha256Hex(rawBytes)
        val encrypted = cryptoManager.encryptWithKeystore(rawBytes, associatedData = id.toByteArray(Charsets.UTF_8))
        outFile.writeBytes(encrypted)

        return AttachmentImportResult.Success(
            AttachmentEntity(
                id = id,
                transactionId = transactionId,
                entityType = entityType,
                entityId = entityId,
                displayFileName = displayFileName,
                relativePath = relativePath,
                mimeType = mimeType,
                sizeBytes = rawBytes.size.toLong(),
                isEncrypted = true,
                sha256Checksum = checksum,
                createdAtMillis = System.currentTimeMillis(),
            )
        )
    }

    /**
     * Decrypts an attachment into memory. Returns null gracefully if the file is missing or unreadable.
     */
    fun readDecryptedBytes(entity: AttachmentEntity): ByteArray? {
        val file = File(context.filesDir, entity.relativePath)
        if (!file.exists()) return null
        return try {
            val bytes = file.readBytes()
            if (entity.isEncrypted) {
                cryptoManager.decryptWithKeystore(bytes, associatedData = entity.id.toByteArray(Charsets.UTF_8))
            } else {
                bytes
            }
        } catch (_: Exception) {
            null
        }
    }

    fun exists(entity: AttachmentEntity): Boolean = File(context.filesDir, entity.relativePath).exists()

    fun deleteFile(entity: AttachmentEntity) {
        val file = File(context.filesDir, entity.relativePath)
        if (file.exists()) {
            file.delete()
        }
    }

    fun deleteFiles(entities: List<AttachmentEntity>) {
        entities.forEach { deleteFile(it) }
    }

    fun countFiles(): Int = attachmentsDir().listFiles()?.count { it.isFile } ?: 0

    fun clearAllAttachments() {
        attachmentsDir().listFiles()?.forEach { it.delete() }
    }

    /**
     * Writes a temporary decrypted copy into cacheDir/receipt_previews for opening a PDF via FileProvider.
     */
    fun writeTempPreviewFile(entity: AttachmentEntity): File? {
        val bytes = readDecryptedBytes(entity) ?: return null
        val previewDir = File(context.cacheDir, "receipt_previews").apply { mkdirs() }
        // Clean stale previews
        previewDir.listFiles()?.forEach { it.delete() }
        val ext = when (entity.mimeType) {
            "application/pdf" -> "pdf"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val outFile = File(previewDir, "receipt_${entity.id}.$ext")
        outFile.writeBytes(bytes)
        return outFile
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
