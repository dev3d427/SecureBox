package com.securebox.secureshare

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.securebox.logging.LogManager
import com.securebox.secureshare.models.ShareInfo
import com.securebox.secureshare.models.SharedFile
import com.securebox.secureshare.models.TransferState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Manages file selection and ZIP preparation for SecureShare.
 * Like OnionShare: bundles selected files into a single ZIP for transfer.
 */
object FileShareManager {
    private const val TAG = "FileShareManager"
    private const val ZIP_FILE_NAME = "secureshare.zip"

    // Selected files for sharing
    val selectedFiles = mutableStateListOf<SharedFile>()

    // Transfer state
    val transferState = mutableStateOf(TransferState.IDLE)
    val errorMessage = mutableStateOf<String?>(null)

    // Prepared ZIP file (null if not prepared)
    private var zipFile: File? = null
    private var shareInfo: ShareInfo? = null

    // Cache directory reference
    private var cacheDir: File? = null

    /**
     * Initialize with context (call once at startup).
     */
    fun init(context: Context) {
        cacheDir = context.cacheDir
        LogManager.d(TAG, "Initialized with cacheDir: ${cacheDir?.absolutePath}")
    }

    /**
     * Add a file to the share list.
     */
    fun addFile(context: Context, uri: Uri): Boolean {
        return try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = it.getColumnIndex(OpenableColumns.SIZE)

                    val name = if (nameIndex >= 0) it.getString(nameIndex) else "unknown"
                    val size = if (sizeIndex >= 0) it.getLong(sizeIndex) else 0L
                    val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"

                    val sharedFile = SharedFile(
                        uri = uri,
                        name = name,
                        size = size,
                        mimeType = mimeType
                    )

                    // Avoid duplicates
                    if (selectedFiles.none { f -> f.uri == uri }) {
                        selectedFiles.add(sharedFile)
                        LogManager.i(TAG, "Added file: $name (${sharedFile.getSizeHuman()})")
                        true
                    } else {
                        LogManager.w(TAG, "File already added: $name")
                        false
                    }
                } else {
                    LogManager.e(TAG, "Could not read file info from URI")
                    false
                }
            } ?: false
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to add file: ${e.message}", e)
            false
        }
    }

    /**
     * Remove a file from the share list.
     */
    fun removeFile(id: String) {
        val file = selectedFiles.find { it.id == id }
        if (file != null) {
            selectedFiles.remove(file)
            LogManager.i(TAG, "Removed file: ${file.name}")
        }
    }

    /**
     * Clear all selected files.
     */
    fun clearFiles() {
        selectedFiles.clear()
        LogManager.i(TAG, "Cleared all selected files")
    }

    /**
     * Get total size of all selected files.
     */
    fun getTotalSize(): Long {
        return selectedFiles.sumOf { it.size }
    }

    /**
     * Get human-readable total size.
     */
    fun getTotalSizeHuman(): String {
        val size = getTotalSize()
        return when {
            size < 1024 -> "$size B"
            size < 1024 * 1024 -> "${size / 1024} KB"
            size < 1024 * 1024 * 1024 -> "${size / (1024 * 1024)} MB"
            else -> "${size / (1024 * 1024 * 1024)} GB"
        }
    }

    /**
     * Prepare files for sharing by creating a ZIP archive.
     * Must be called before starting the server.
     */
    suspend fun prepareShare(context: Context): Result<ShareInfo> = withContext(Dispatchers.IO) {
        try {
            if (selectedFiles.isEmpty()) {
                return@withContext Result.failure(Exception("No files selected"))
            }

            transferState.value = TransferState.PREPARING
            errorMessage.value = null

            LogManager.i(TAG, "Preparing ${selectedFiles.size} files for sharing...")

            // Create ZIP file in cache directory
            val cache = cacheDir ?: context.cacheDir
            val zip = File(cache, ZIP_FILE_NAME)

            // Delete old ZIP if exists
            if (zip.exists()) {
                zip.delete()
            }

            // Create ZIP archive
            ZipOutputStream(FileOutputStream(zip)).use { zos ->
                for (file in selectedFiles) {
                    LogManager.d(TAG, "Adding to ZIP: ${file.name}")

                    val entry = ZipEntry(file.name)
                    zos.putNextEntry(entry)

                    context.contentResolver.openInputStream(file.uri)?.use { input ->
                        input.copyTo(zos, bufferSize = 8192)
                    } ?: throw Exception("Cannot read file: ${file.name}")

                    zos.closeEntry()
                }
            }

            zipFile = zip
            val zipSize = zip.length()

            LogManager.i(TAG, "ZIP created: ${zip.absolutePath} (${formatSize(zipSize)})")

            // Create share info
            val info = ShareInfo(
                fileName = ZIP_FILE_NAME,
                fileSize = zipSize,
                fileCount = selectedFiles.size,
                fileSizeHuman = formatSize(zipSize)
            )
            shareInfo = info

            transferState.value = TransferState.READY
            Result.success(info)

        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to prepare share: ${e.message}", e)
            transferState.value = TransferState.ERROR
            errorMessage.value = e.message
            Result.failure(e)
        }
    }

    /**
     * Get the prepared ZIP file for serving.
     */
    fun getZipFile(): File? = zipFile

    /**
     * Get share info for the /files endpoint.
     */
    fun getShareInfo(): ShareInfo? = shareInfo

    /**
     * Check if share is prepared and ready.
     */
    fun isReady(): Boolean = transferState.value == TransferState.READY && zipFile?.exists() == true

    /**
     * Clean up after session ends.
     */
    fun cleanup() {
        LogManager.i(TAG, "Cleaning up...")

        // Delete ZIP file
        zipFile?.let {
            if (it.exists()) {
                it.delete()
                LogManager.d(TAG, "Deleted ZIP file")
            }
        }
        zipFile = null
        shareInfo = null

        // Clear files
        selectedFiles.clear()

        // Reset state
        transferState.value = TransferState.IDLE
        errorMessage.value = null

        LogManager.i(TAG, "Cleanup complete")
    }

    /**
     * Mark transfer as in progress.
     */
    fun markTransferring() {
        transferState.value = TransferState.TRANSFERRING
    }

    /**
     * Mark transfer as completed.
     */
    fun markCompleted() {
        transferState.value = TransferState.COMPLETED
        LogManager.i(TAG, "Transfer completed")
    }

    /**
     * Format file size for display.
     */
    private fun formatSize(size: Long): String {
        return when {
            size < 1024 -> "$size B"
            size < 1024 * 1024 -> "${size / 1024} KB"
            size < 1024 * 1024 * 1024 -> "${size / (1024 * 1024)} MB"
            else -> "${size / (1024 * 1024 * 1024)} GB"
        }
    }
}
