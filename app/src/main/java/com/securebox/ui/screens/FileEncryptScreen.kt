package com.securebox.ui.screens

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.securebox.R
import com.securebox.crypto.AESStreamCrypto
import com.securebox.crypto.HashUtils
import com.securebox.crypto.PasswordGenerator
import com.securebox.crypto.PasswordStrength
import com.securebox.logging.LogManager
import com.securebox.ui.components.*
import com.securebox.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat

private const val TAG = "FileEncryptScreen"

// Data class for batch file selection
private data class SelectedFile(
    val uri: Uri,
    val name: String,
    val size: Long,
    val extension: String,
    var status: FileStatus = FileStatus.PENDING
)

private enum class FileStatus {
    PENDING, PROCESSING, COMPLETED, FAILED
}

// Helper function to format file size
private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
    val df = DecimalFormat("#,##0.#")
    return "${df.format(bytes / Math.pow(1024.0, digitGroups.toDouble()))} ${units[digitGroups]}"
}

// Helper function to get available storage space
private fun getAvailableStorage(): Long {
    val stat = StatFs(Environment.getDataDirectory().path)
    return stat.availableBlocksLong * stat.blockSizeLong
}

// Helper function to get file icon based on extension
@Composable
private fun getFileIcon(extension: String): androidx.compose.ui.graphics.vector.ImageVector {
    return when (extension.lowercase()) {
        // Images
        "jpg", "jpeg", "png", "gif", "bmp", "webp", "svg" -> Icons.Default.Image
        // Videos
        "mp4", "avi", "mkv", "mov", "wmv", "flv", "webm" -> Icons.Default.VideoFile
        // Audio
        "mp3", "wav", "flac", "aac", "ogg", "m4a" -> Icons.Default.AudioFile
        // Documents
        "pdf" -> Icons.Default.PictureAsPdf
        "doc", "docx", "odt", "rtf" -> Icons.Default.Description
        "xls", "xlsx", "ods", "csv" -> Icons.Default.TableChart
        "ppt", "pptx", "odp" -> Icons.Default.Slideshow
        "txt", "md", "log" -> Icons.Default.TextSnippet
        // Archives
        "zip", "rar", "7z", "tar", "gz" -> Icons.Default.FolderZip
        // Code
        "kt", "java", "py", "js", "html", "css", "xml", "json" -> Icons.Default.Code
        // Encrypted
        "enc" -> Icons.Default.Lock
        // Default
        else -> Icons.Default.InsertDriveFile
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileEncryptScreen(onNavigateBack: () -> Unit) {
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf("") }
    var selectedFileExtension by remember { mutableStateOf("") }
    var selectedFileSize by remember { mutableStateOf(0L) }
    var password by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var showPasswordGenerator by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPassword by remember { mutableStateOf("") }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var currentJob by remember { mutableStateOf<Job?>(null) }
    var isCancelled by remember { mutableStateOf(false) }
    var lastOutputUri by remember { mutableStateOf<Uri?>(null) }
    var fileHash by remember { mutableStateOf("") }
    var isHashingFile by remember { mutableStateOf(false) }
    var passwordHint by remember { mutableStateOf("") }
    var peekedHint by remember { mutableStateOf("") }

    // Batch mode state
    var isBatchMode by remember { mutableStateOf(false) }
    var selectedFiles by remember { mutableStateOf<List<SelectedFile>>(emptyList()) }
    var batchProgress by remember { mutableStateOf(0) }
    var currentBatchFile by remember { mutableStateOf("") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val fileEncryptedMsg = stringResource(R.string.file_encrypted)
    val fileDecryptedMsg = stringResource(R.string.file_decrypted)
    val encryptionFailedMsg = stringResource(R.string.encryption_failed)
    val decryptionFailedMsg = stringResource(R.string.decryption_failed)

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            selectedFileUri = it

            // Get real filename and size from ContentResolver
            var displayName = "Selected file"
            var fileSize = 0L
            context.contentResolver.query(
                it,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0) {
                        displayName = cursor.getString(nameIndex) ?: displayName
                    }
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0) {
                        fileSize = cursor.getLong(sizeIndex)
                    }
                }
            }
            selectedFileName = displayName
            selectedFileSize = fileSize

            // Extract file extension from real filename
            val lastDot = displayName.lastIndexOf('.')
            selectedFileExtension = if (lastDot > 0 && lastDot < displayName.length - 1) {
                displayName.substring(lastDot + 1).lowercase()
            } else {
                ""
            }
            LogManager.d(TAG, "Selected file: $displayName, extension: $selectedFileExtension, size: $fileSize")

            // Reset hint when new file selected
            peekedHint = ""
            passwordHint = ""

            // If it's an encrypted file, peek the hint
            if (selectedFileExtension == "enc") {
                scope.launch {
                    try {
                        val header = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(it)?.use { input ->
                                AESStreamCrypto.peekHeader(input)
                            }
                        }
                        peekedHint = header?.hint ?: ""
                        LogManager.d(TAG, "Peeked hint: ${if (peekedHint.isNotEmpty()) "found" else "empty"}")
                    } catch (e: Exception) {
                        LogManager.e(TAG, "Failed to peek header", e)
                        peekedHint = ""
                    }
                }
            }

            // Compute file hash in background
            fileHash = ""
            isHashingFile = true
            scope.launch {
                try {
                    val hash = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(it)?.use { input ->
                            HashUtils.hashStream(input, HashUtils.HashAlgorithm.SHA256)
                        } ?: ""
                    }
                    fileHash = hash
                } catch (e: Exception) {
                    LogManager.e(TAG, "Failed to compute file hash", e)
                    fileHash = ""
                } finally {
                    isHashingFile = false
                }
            }
        }
    }

    // Multi-file picker for batch mode
    val batchFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            isBatchMode = true
            // Clear single file selection
            selectedFileUri = null
            selectedFileName = ""
            selectedFileSize = 0L
            selectedFileExtension = ""
            fileHash = ""
            peekedHint = ""

            val files = uris.mapNotNull { uri ->
                var displayName = "Unknown"
                var fileSize = 0L
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex >= 0) {
                            displayName = cursor.getString(nameIndex) ?: displayName
                        }
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIndex >= 0) {
                            fileSize = cursor.getLong(sizeIndex)
                        }
                    }
                }
                val lastDot = displayName.lastIndexOf('.')
                val extension = if (lastDot > 0 && lastDot < displayName.length - 1) {
                    displayName.substring(lastDot + 1).lowercase()
                } else ""

                SelectedFile(uri, displayName, fileSize, extension)
            }
            selectedFiles = files
            LogManager.d(TAG, "Batch mode: selected ${files.size} files")
        }
    }

    // Function to encrypt all files in batch
    fun encryptBatch() {
        if (selectedFiles.isEmpty() || password.isEmpty() || password != confirmPassword) return

        LogManager.i(TAG, "Starting batch encryption: ${selectedFiles.size} files")

        scope.launch {
            isProcessing = true
            isCancelled = false
            batchProgress = 0

            for ((index, file) in selectedFiles.withIndex()) {
                LogManager.d(TAG, "Encrypting file ${index + 1}/${selectedFiles.size}: ${file.name}")
                if (isCancelled) break

                currentBatchFile = file.name
                selectedFiles = selectedFiles.toMutableList().also {
                    it[index] = file.copy(status = FileStatus.PROCESSING)
                }

                try {
                    withContext(Dispatchers.IO) {
                        // Create output file with .enc extension
                        val baseName = file.name.substringBeforeLast(".")
                        val outputFileName = "$baseName.enc"

                        // Use MediaStore API for Android 10+
                        val contentValues = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, outputFileName)
                            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                            }
                        }

                        val outputUri = context.contentResolver.insert(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            contentValues
                        ) ?: throw Exception("Failed to create output file")

                        context.contentResolver.openInputStream(file.uri)?.use { input ->
                            context.contentResolver.openOutputStream(outputUri)?.use { output ->
                                AESStreamCrypto.encryptStream(
                                    inputStream = input,
                                    outputStream = output,
                                    password = password,
                                    extension = file.extension,
                                    fileSize = file.size,
                                    hint = passwordHint,
                                    onProgress = { p -> progress = p }
                                )
                            }
                        }
                    }
                    selectedFiles = selectedFiles.toMutableList().also {
                        it[index] = file.copy(status = FileStatus.COMPLETED)
                    }
                } catch (e: Exception) {
                    LogManager.e(TAG, "Failed to encrypt ${file.name}: ${e.javaClass.simpleName} - ${e.message}", e)
                    selectedFiles = selectedFiles.toMutableList().also {
                        it[index] = file.copy(status = FileStatus.FAILED)
                    }
                }

                batchProgress = index + 1
                progress = 0f
            }

            isProcessing = false
            currentBatchFile = ""

            val completed = selectedFiles.count { it.status == FileStatus.COMPLETED }
            val failed = selectedFiles.count { it.status == FileStatus.FAILED }
            statusMessage = if (failed == 0) {
                context.getString(R.string.batch_completed, completed)
            } else {
                context.getString(R.string.batch_completed_with_errors, completed, failed)
            }
            isError = failed > 0
            LogManager.i(TAG, "Batch encryption completed: $completed success, $failed failed")
        }
    }

    // Function to decrypt all files in batch
    fun decryptBatch() {
        if (selectedFiles.isEmpty() || password.isEmpty()) return

        LogManager.i(TAG, "Starting batch decryption: ${selectedFiles.size} files")

        scope.launch {
            isProcessing = true
            isCancelled = false
            batchProgress = 0

            for ((index, file) in selectedFiles.withIndex()) {
                LogManager.d(TAG, "Decrypting file ${index + 1}/${selectedFiles.size}: ${file.name}")
                if (isCancelled) break

                currentBatchFile = file.name
                selectedFiles = selectedFiles.toMutableList().also {
                    it[index] = file.copy(status = FileStatus.PROCESSING)
                }

                try {
                    withContext(Dispatchers.IO) {
                        // First peek the original extension
                        val originalExtension = context.contentResolver.openInputStream(file.uri)?.use { input ->
                            AESStreamCrypto.peekExtension(input)
                        } ?: ""

                        // Create output filename with original extension
                        val baseName = file.name.removeSuffix(".enc").substringBeforeLast(".")
                        val outputFileName = if (originalExtension.isNotEmpty()) {
                            "$baseName.$originalExtension"
                        } else {
                            baseName
                        }

                        // Determine MIME type based on extension
                        val mimeType = when (originalExtension.lowercase()) {
                            "jpg", "jpeg" -> "image/jpeg"
                            "png" -> "image/png"
                            "gif" -> "image/gif"
                            "pdf" -> "application/pdf"
                            "mp4" -> "video/mp4"
                            "mp3" -> "audio/mpeg"
                            "txt" -> "text/plain"
                            else -> "application/octet-stream"
                        }

                        // Use MediaStore API for Android 10+
                        val contentValues = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, outputFileName)
                            put(MediaStore.Downloads.MIME_TYPE, mimeType)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                            }
                        }

                        val outputUri = context.contentResolver.insert(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            contentValues
                        ) ?: throw Exception("Failed to create output file")

                        context.contentResolver.openInputStream(file.uri)?.use { input ->
                            context.contentResolver.openOutputStream(outputUri)?.use { output ->
                                AESStreamCrypto.decryptStream(
                                    inputStream = input,
                                    outputStream = output,
                                    password = password,
                                    onProgress = { p -> progress = p }
                                )
                            }
                        }
                    }
                    selectedFiles = selectedFiles.toMutableList().also {
                        it[index] = file.copy(status = FileStatus.COMPLETED)
                    }
                } catch (e: Exception) {
                    LogManager.e(TAG, "Failed to decrypt ${file.name}: ${e.javaClass.simpleName} - ${e.message}", e)
                    selectedFiles = selectedFiles.toMutableList().also {
                        it[index] = file.copy(status = FileStatus.FAILED)
                    }
                }

                batchProgress = index + 1
                progress = 0f
            }

            isProcessing = false
            currentBatchFile = ""

            val completed = selectedFiles.count { it.status == FileStatus.COMPLETED }
            val failed = selectedFiles.count { it.status == FileStatus.FAILED }
            statusMessage = if (failed == 0) {
                context.getString(R.string.batch_decrypt_completed, completed)
            } else {
                context.getString(R.string.batch_decrypt_completed_with_errors, completed, failed)
            }
            isError = failed > 0
            LogManager.i(TAG, "Batch decryption completed: $completed success, $failed failed")
        }
    }

    val createFile = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let { outputUri ->
            isCancelled = false
            currentJob = scope.launch {
                isProcessing = true
                progress = 0f
                LogManager.i(TAG, "Starting streaming encryption, ext=$selectedFileExtension, size=$selectedFileSize")
                try {
                    withContext(Dispatchers.IO) {
                        val inputStream = context.contentResolver.openInputStream(selectedFileUri!!)
                            ?: throw Exception("Could not open input file")
                        val outputStream = context.contentResolver.openOutputStream(outputUri)
                            ?: throw Exception("Could not open output file")

                        inputStream.use { input ->
                            outputStream.use { output ->
                                AESStreamCrypto.encryptStream(
                                    inputStream = input,
                                    outputStream = output,
                                    password = password,
                                    extension = selectedFileExtension,
                                    fileSize = selectedFileSize,
                                    hint = passwordHint,
                                    onProgress = { p -> progress = p }
                                )
                            }
                        }
                    }
                    if (!isCancelled) {
                        statusMessage = fileEncryptedMsg
                        isError = false
                        progress = 1f
                        lastOutputUri = outputUri
                        LogManager.i(TAG, "Streaming encryption completed successfully")
                    }
                } catch (e: Exception) {
                    if (!isCancelled) {
                        LogManager.e(TAG, "Streaming encryption failed", e)
                        statusMessage = "$encryptionFailedMsg: ${e.message}"
                        isError = true
                    }
                }
                isProcessing = false
                currentJob = null
            }
        }
    }

    // Function to decrypt single file directly to Downloads (like batch mode)
    fun decryptAndSave() {
        scope.launch {
            isProcessing = true
            progress = 0f
            LogManager.i(TAG, "Starting single file decryption")
            try {
                withContext(Dispatchers.IO) {
                    // First peek the extension
                    val originalExtension = context.contentResolver.openInputStream(selectedFileUri!!)?.use { input ->
                        AESStreamCrypto.peekExtension(input)
                    } ?: ""
                    LogManager.d(TAG, "Peeked extension: $originalExtension")

                    // Create output filename with original extension
                    val baseName = selectedFileName.removeSuffix(".enc").substringBeforeLast(".")
                    val outputFileName = if (originalExtension.isNotEmpty()) {
                        "$baseName.$originalExtension"
                    } else {
                        baseName
                    }
                    LogManager.d(TAG, "Output filename: $outputFileName")

                    // Determine MIME type based on extension
                    val mimeType = when (originalExtension.lowercase()) {
                        "jpg", "jpeg" -> "image/jpeg"
                        "png" -> "image/png"
                        "gif" -> "image/gif"
                        "webp" -> "image/webp"
                        "pdf" -> "application/pdf"
                        "mp4" -> "video/mp4"
                        "mp3" -> "audio/mpeg"
                        "txt" -> "text/plain"
                        "zip" -> "application/zip"
                        else -> "application/octet-stream"
                    }

                    // Use MediaStore API for Android 10+
                    val contentValues = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, outputFileName)
                        put(MediaStore.Downloads.MIME_TYPE, mimeType)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        }
                    }

                    val outputUri = context.contentResolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        contentValues
                    ) ?: throw Exception("Failed to create output file")

                    context.contentResolver.openInputStream(selectedFileUri!!)?.use { input ->
                        context.contentResolver.openOutputStream(outputUri)?.use { output ->
                            AESStreamCrypto.decryptStream(
                                inputStream = input,
                                outputStream = output,
                                password = password,
                                onProgress = { p -> progress = p }
                            )
                        }
                    }

                    lastOutputUri = outputUri
                }

                statusMessage = fileDecryptedMsg
                isError = false
                progress = 1f
                LogManager.i(TAG, "Single file decryption completed successfully")

            } catch (e: Exception) {
                LogManager.e(TAG, "Decryption failed: ${e.javaClass.simpleName} - ${e.message}", e)
                statusMessage = "$decryptionFailedMsg: ${e.message}"
                isError = true
            } finally {
                isProcessing = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.file_encryption)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DarkBackground,
                    titleContentColor = TextPrimary,
                    navigationIconContentColor = TextPrimary
                ),
                windowInsets = WindowInsets(0.dp)
            )
        },
        containerColor = DarkBackground
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Batch Mode Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.batch_mode),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                Switch(
                    checked = isBatchMode,
                    onCheckedChange = {
                        isBatchMode = it
                        if (!it) {
                            selectedFiles = emptyList()
                            batchProgress = 0
                        } else {
                            selectedFileUri = null
                            selectedFileName = ""
                            selectedFileSize = 0L
                            selectedFileExtension = ""
                            fileHash = ""
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AccentPurple,
                        checkedTrackColor = AccentPurple.copy(alpha = 0.5f),
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = DarkSurfaceVariant
                    )
                )
            }

            // File Selection (Single Mode)
            if (!isBatchMode) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { filePicker.launch(arrayOf("*/*")) },
                    colors = CardDefaults.cardColors(containerColor = DarkSurface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (selectedFileUri != null) getFileIcon(selectedFileExtension)
                            else Icons.Default.FileUpload,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedFileUri != null) stringResource(R.string.selected_file) else stringResource(R.string.select_file),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (selectedFileUri != null) selectedFileName else stringResource(R.string.tap_to_choose),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            if (selectedFileUri != null && selectedFileSize > 0) {
                                Text(
                                    text = formatFileSize(selectedFileSize),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AccentCyan
                                )
                            }
                        }
                    }
                }
            }

            // Batch File Selection
            if (isBatchMode) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { batchFilePicker.launch(arrayOf("*/*")) },
                    colors = CardDefaults.cardColors(containerColor = DarkSurface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileCopy,
                            contentDescription = null,
                            tint = AccentPurple,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedFiles.isNotEmpty())
                                    stringResource(R.string.files_selected, selectedFiles.size)
                                else stringResource(R.string.select_files),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (selectedFiles.isNotEmpty())
                                    formatFileSize(selectedFiles.sumOf { it.size })
                                else stringResource(R.string.tap_to_choose_multiple),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }

                // Batch file list
                if (selectedFiles.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            selectedFiles.forEachIndexed { index, file ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp, horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when (file.status) {
                                            FileStatus.COMPLETED -> Icons.Default.CheckCircle
                                            FileStatus.FAILED -> Icons.Default.Error
                                            FileStatus.PROCESSING -> Icons.Default.Sync
                                            else -> getFileIcon(file.extension)
                                        },
                                        contentDescription = null,
                                        tint = when (file.status) {
                                            FileStatus.COMPLETED -> AccentGreen
                                            FileStatus.FAILED -> AccentRed
                                            FileStatus.PROCESSING -> AccentPurple
                                            else -> TextSecondary
                                        },
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = formatFileSize(file.size),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    if (!isProcessing) {
                                        IconButton(
                                            onClick = {
                                                selectedFiles = selectedFiles.filterIndexed { i, _ -> i != index }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(R.string.delete),
                                                tint = AccentRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                if (index < selectedFiles.size - 1) {
                                    Divider(
                                        color = DarkSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Storage Warning
            if (selectedFileUri != null && selectedFileSize > 0) {
                val availableStorage = getAvailableStorage()
                val requiredStorage = selectedFileSize * 2 // Need roughly 2x for encryption overhead
                if (availableStorage < requiredStorage) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = AccentOrange.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = AccentOrange
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.low_storage_warning, formatFileSize(availableStorage)),
                                color = AccentOrange,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // File Hash Display
            if (selectedFileUri != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Fingerprint,
                            contentDescription = null,
                            tint = AccentPurple,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SHA-256",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            if (isHashingFile) {
                                Text(
                                    text = stringResource(R.string.computing_hash),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            } else if (fileHash.isNotEmpty()) {
                                Text(
                                    text = fileHash.take(32) + "...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AccentCyan,
                                    maxLines = 1
                                )
                            }
                        }
                        if (fileHash.isNotEmpty() && !isHashingFile) {
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("SHA-256", fileHash))
                                    Toast.makeText(context, context.getString(R.string.copied_to_clipboard), Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = stringResource(R.string.copy),
                                    tint = AccentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Password with Generator Button
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.encryption_password)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (!passwordVisible) PasswordVisualTransformation()
                                      else VisualTransformation.None,
                trailingIcon = {
                    Row {
                        IconButton(onClick = { showPasswordGenerator = true }) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.generate),
                                tint = AccentCyan
                            )
                        }
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff
                                              else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentPurple,
                    unfocusedBorderColor = DarkSurfaceVariant,
                    focusedLabelColor = AccentPurple,
                    unfocusedLabelColor = TextSecondary,
                    cursorColor = AccentPurple
                ),
                shape = RoundedCornerShape(12.dp)
            )

            // Confirm Password Field (for encryption)
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                label = { Text(stringResource(R.string.confirm_password)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (!confirmPasswordVisible) PasswordVisualTransformation()
                                      else VisualTransformation.None,
                trailingIcon = {
                    IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                        Icon(
                            imageVector = if (confirmPasswordVisible) Icons.Default.VisibilityOff
                                          else Icons.Default.Visibility,
                            contentDescription = null
                        )
                    }
                },
                isError = confirmPassword.isNotEmpty() && password != confirmPassword,
                supportingText = if (confirmPassword.isNotEmpty() && password != confirmPassword) {
                    { Text(stringResource(R.string.passwords_dont_match), color = AccentRed) }
                } else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentPurple,
                    unfocusedBorderColor = DarkSurfaceVariant,
                    focusedLabelColor = AccentPurple,
                    unfocusedLabelColor = TextSecondary,
                    cursorColor = AccentPurple,
                    errorBorderColor = AccentRed
                ),
                shape = RoundedCornerShape(12.dp)
            )

            // Password Strength Indicator
            if (password.isNotEmpty()) {
                val strength = PasswordGenerator.calculateStrength(password)
                val strengthProgress = PasswordGenerator.getStrengthProgress(password)
                val (strengthColor, strengthText) = when (strength) {
                    PasswordStrength.WEAK -> AccentRed to stringResource(R.string.strength_weak)
                    PasswordStrength.FAIR -> AccentOrange to stringResource(R.string.strength_fair)
                    PasswordStrength.STRONG -> AccentCyan to stringResource(R.string.strength_strong)
                    PasswordStrength.VERY_STRONG -> AccentGreen to stringResource(R.string.strength_very_strong)
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(
                        progress = strengthProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                        color = strengthColor,
                        trackColor = DarkSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strengthText,
                        style = MaterialTheme.typography.bodySmall,
                        color = strengthColor
                    )
                }
            }

            // Password Hint Input (for encryption)
            OutlinedTextField(
                value = passwordHint,
                onValueChange = { passwordHint = it.take(500) },
                label = { Text(stringResource(R.string.password_hint_optional)) },
                placeholder = { Text(stringResource(R.string.password_hint_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = {
                    Icon(
                        Icons.Default.Lightbulb,
                        contentDescription = null,
                        tint = AccentOrange
                    )
                },
                supportingText = {
                    Text(
                        text = stringResource(R.string.password_hint_info),
                        color = TextSecondary
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentOrange,
                    unfocusedBorderColor = DarkSurfaceVariant,
                    focusedLabelColor = AccentOrange,
                    unfocusedLabelColor = TextSecondary,
                    cursorColor = AccentOrange
                ),
                shape = RoundedCornerShape(12.dp)
            )

            // Display peeked hint (for decryption of .enc files)
            if (peekedHint.isNotEmpty() && selectedFileExtension == "enc") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AccentOrange.copy(alpha = 0.15f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Lightbulb,
                            contentDescription = null,
                            tint = AccentOrange,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.password_hint_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentOrange
                            )
                            Text(
                                text = peekedHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // Password Generator Dialog
            if (showPasswordGenerator) {
                PasswordGeneratorDialog(
                    onDismiss = { showPasswordGenerator = false },
                    onPasswordSelected = {
                        password = it
                        confirmPassword = it  // Auto-fill confirm password when generated
                        showPasswordGenerator = false
                    }
                )
            }

            // Action Buttons
            if (isBatchMode) {
                // Batch Mode: Encrypt All and Decrypt All buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CryptoButton(
                        text = stringResource(R.string.encrypt_all),
                        onClick = { encryptBatch() },
                        modifier = Modifier.weight(1f),
                        enabled = selectedFiles.isNotEmpty() && password.isNotEmpty() && password == confirmPassword && !isProcessing
                    )

                    CryptoButton(
                        text = stringResource(R.string.decrypt_all),
                        onClick = { decryptBatch() },
                        modifier = Modifier.weight(1f),
                        enabled = selectedFiles.isNotEmpty() && password.isNotEmpty() && !isProcessing,
                        isPrimary = false
                    )
                }
            } else {
                // Single Mode: Encrypt and Decrypt buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CryptoButton(
                        text = stringResource(R.string.encrypt),
                        onClick = {
                            // Use original filename with .enc extension
                            val baseName = selectedFileName.substringBeforeLast(".")
                            createFile.launch("$baseName.enc")
                        },
                        modifier = Modifier.weight(1f),
                        enabled = selectedFileUri != null && password.isNotEmpty() && password == confirmPassword && !isProcessing
                    )

                    CryptoButton(
                        text = stringResource(R.string.decrypt),
                        onClick = { decryptAndSave() },
                        modifier = Modifier.weight(1f),
                        enabled = selectedFileUri != null && password.isNotEmpty() && !isProcessing,
                        isPrimary = false
                    )
                }
            }

            // Processing Indicator with Progress
            if (isProcessing) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = AccentPurple,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                if (isBatchMode && currentBatchFile.isNotEmpty()) {
                                    Text(
                                        stringResource(R.string.batch_progress, batchProgress + 1, selectedFiles.size),
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        currentBatchFile,
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1
                                    )
                                } else {
                                    Text(
                                        "${stringResource(R.string.processing)} ${(progress * 100).toInt()}%",
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    isCancelled = true
                                    currentJob?.cancel()
                                    isProcessing = false
                                    statusMessage = context.getString(R.string.cancelled)
                                    isError = true
                                    LogManager.i(TAG, "Operation cancelled by user")
                                }
                            ) {
                                Text(stringResource(R.string.cancel), color = AccentRed)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = progress,
                            modifier = Modifier.fillMaxWidth(),
                            color = AccentPurple,
                            trackColor = DarkSurface
                        )
                        if (isBatchMode) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = if (selectedFiles.isNotEmpty()) batchProgress.toFloat() / selectedFiles.size else 0f,
                                modifier = Modifier.fillMaxWidth(),
                                color = AccentGreen,
                                trackColor = DarkSurface
                            )
                        }
                    }
                }
            }

            // Status Message
            statusMessage?.let {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isError) AccentRed.copy(alpha = 0.2f)
                        else AccentGreen.copy(alpha = 0.2f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isError) Icons.Default.Error else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (isError) AccentRed else AccentGreen
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = it,
                            color = if (isError) AccentRed else AccentGreen,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        // Share button on success
                        if (!isError && lastOutputUri != null) {
                            IconButton(
                                onClick = {
                                    try {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "*/*"
                                            putExtra(Intent.EXTRA_STREAM, lastOutputUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share)))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, context.getString(R.string.share_failed), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = stringResource(R.string.share),
                                    tint = AccentGreen
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
