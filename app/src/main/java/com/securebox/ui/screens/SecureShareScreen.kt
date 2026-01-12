package com.securebox.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.securebox.R
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.securebox.logging.LogManager
import com.securebox.qr.QRCodeUtils
import com.securebox.secureshare.FileShareManager
import com.securebox.secureshare.SecureShareManager
import com.securebox.secureshare.TorManager
import com.securebox.secureshare.models.ConnectionInfo
import com.securebox.secureshare.models.SessionState
import com.securebox.secureshare.models.SharedFile
import com.securebox.secureshare.models.ShareInfo
import com.securebox.ui.theme.*
import kotlinx.coroutines.launch

private const val TAG = "SecureShareScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecureShareScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    // Initialize TorManager and SecureShareManager
    LaunchedEffect(Unit) {
        TorManager.init(context)
        SecureShareManager.init(context)
    }

    // Observe states
    val sessionState by SecureShareManager.sessionState
    val connectionInfo by SecureShareManager.connectionInfo
    val peerConnected by SecureShareManager.peerConnected
    val errorMessage by SecureShareManager.errorMessage
    val peerJustDisconnected by SecureShareManager.peerJustDisconnected
    val shareInfo by SecureShareManager.shareInfo
    val isHost by SecureShareManager.isHost

    val bootstrapProgress by TorManager.bootstrapProgress
    val bootstrapMessage by TorManager.bootstrapMessage

    // Selected files (observe from FileShareManager)
    val selectedFiles = FileShareManager.selectedFiles

    // QR Code bitmap
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Download state
    var isDownloading by remember { mutableStateOf(false) }
    var downloadComplete by remember { mutableStateOf(false) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadedBytes by remember { mutableStateOf(0L) }

    // Link obfuscation state
    var useObfuscatedLink by remember { mutableStateOf(false) }

    // File picker launcher
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            // Take persistent permission for the URI
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                LogManager.w(TAG, "Could not take persistent permission: ${e.message}")
            }
            FileShareManager.addFile(context, uri)
        }
    }

    // Generate QR when connection info is available
    LaunchedEffect(connectionInfo) {
        connectionInfo?.let { info ->
            qrBitmap = QRCodeUtils.generateQRCode(info.toUri(), 300)
            LogManager.d(TAG, "Generated QR code for: ${info.toUri()}")
        }
    }

    // Fetch file info when connected as client
    LaunchedEffect(sessionState, isHost) {
        if (sessionState == SessionState.CONNECTED && !isHost) {
            connectionInfo?.let { info ->
                SecureShareManager.fetchFileInfo(info)
            }
        }
    }

    // Join dialog state
    var showJoinDialog by remember { mutableStateOf(false) }
    var joinUri by remember { mutableStateOf("") }

    // Notification permission launcher (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            LogManager.i(TAG, "Notification permission granted, enabling background hosting")
            SecureShareManager.enableBackgroundHosting(context)
        } else {
            LogManager.w(TAG, "Notification permission denied")
            Toast.makeText(context, context.getString(R.string.notification_permission_required), Toast.LENGTH_LONG).show()
        }
    }

    // Function to check and request notification permission
    fun enableBackgroundHostingWithPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ needs runtime permission
            when {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED -> {
                    // Permission already granted
                    SecureShareManager.enableBackgroundHosting(context)
                }
                else -> {
                    // Request permission
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        } else {
            // Android 12 and below don't need runtime permission
            SecureShareManager.enableBackgroundHosting(context)
        }
    }

    // Animation
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Private Share") },
                navigationIcon = {
                    IconButton(onClick = {
                        SecureShareManager.stopSession()
                        onNavigateBack()
                    }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null)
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
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (sessionState) {
                SessionState.IDLE -> {
                    IdleContent(
                        selectedFiles = selectedFiles,
                        onAddFiles = {
                            filePickerLauncher.launch(arrayOf("*/*"))
                        },
                        onRemoveFile = { id ->
                            FileShareManager.removeFile(id)
                        },
                        onHost = {
                            if (selectedFiles.isNotEmpty()) {
                                SecureShareManager.startHosting()
                            } else {
                                Toast.makeText(context, context.getString(R.string.please_select_files), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onJoin = { showJoinDialog = true }
                    )
                }

                SessionState.STARTING_TOR -> {
                    StartingContent(
                        progress = bootstrapProgress,
                        message = bootstrapMessage,
                        pulseScale = pulseScale,
                        onCancel = { SecureShareManager.stopSession() }
                    )
                }

                SessionState.HOSTING -> {
                    HostingContent(
                        connectionInfo = connectionInfo,
                        qrBitmap = qrBitmap,
                        shareInfo = shareInfo,
                        peerJustDisconnected = peerJustDisconnected,
                        backgroundHostingEnabled = SecureShareManager.backgroundHostingEnabled.value,
                        useObfuscatedLink = useObfuscatedLink,
                        onToggleObfuscation = { useObfuscatedLink = !useObfuscatedLink },
                        onToggleBackgroundHosting = {
                            if (SecureShareManager.backgroundHostingEnabled.value) {
                                // Disable - no permission needed
                                SecureShareManager.disableBackgroundHosting(context)
                            } else {
                                // Enable - check permission first
                                enableBackgroundHostingWithPermission()
                            }
                        },
                        onCopyUri = {
                            connectionInfo?.let { info ->
                                val textToCopy = if (useObfuscatedLink) {
                                    info.toObfuscatedCode()
                                } else {
                                    info.toUri()
                                }
                                clipboardManager.setText(AnnotatedString(textToCopy))
                                Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onShare = {
                            connectionInfo?.let { info ->
                                val textToShare = if (useObfuscatedLink) {
                                    info.toObfuscatedCode()
                                } else {
                                    info.toUri()
                                }
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, textToShare)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Private Share Link"))
                            }
                        },
                        onStop = {
                            SecureShareManager.disableBackgroundHosting(context)
                            SecureShareManager.stopSession()
                        }
                    )
                }

                SessionState.CONNECTING -> {
                    ConnectingContent(
                        address = connectionInfo?.getShortAddress() ?: "",
                        onCancel = { SecureShareManager.stopSession() }
                    )
                }

                SessionState.CONNECTED -> {
                    ConnectedContent(
                        connectionInfo = connectionInfo,
                        shareInfo = shareInfo,
                        isHost = isHost,
                        isDownloading = isDownloading,
                        downloadComplete = downloadComplete,
                        downloadError = downloadError,
                        downloadProgress = downloadProgress,
                        downloadedBytes = downloadedBytes,
                        onDownload = {
                            connectionInfo?.let { info ->
                                isDownloading = true
                                downloadError = null
                                downloadProgress = 0f
                                downloadedBytes = 0L
                                coroutineScope.launch {
                                    val result = SecureShareManager.downloadFile(
                                        context = context,
                                        info = info,
                                        onProgress = { progress, bytes, _ ->
                                            downloadProgress = progress
                                            downloadedBytes = bytes
                                        }
                                    )
                                    isDownloading = false
                                    if (result.isSuccess) {
                                        downloadComplete = true
                                        Toast.makeText(context, context.getString(R.string.downloaded_to_downloads), Toast.LENGTH_LONG).show()
                                    } else {
                                        downloadError = result.exceptionOrNull()?.message
                                    }
                                }
                            }
                        },
                        onDisconnect = { SecureShareManager.stopSession() }
                    )
                }

                SessionState.ERROR -> {
                    ErrorContent(
                        message = errorMessage ?: "Unknown error",
                        onRetry = { SecureShareManager.stopSession() }
                    )
                }
            }
        }
    }

    // Join Dialog
    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join Session") },
            text = {
                Column {
                    Text(
                        "Paste the Private Share URI or scan QR code:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = joinUri,
                        onValueChange = { joinUri = it },
                        label = { Text("Link or CRYPT-code") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val info = ConnectionInfo.parse(joinUri)
                        if (info != null) {
                            showJoinDialog = false
                            SecureShareManager.connectToHost(info)
                        } else {
                            Toast.makeText(context, context.getString(R.string.invalid_link_or_code), Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = joinUri.startsWith("secureshare://") || joinUri.startsWith("CRYPT-")
                ) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text("Cancel")
                }
            },
            containerColor = DarkSurface
        )
    }
}

@Composable
private fun IdleContent(
    selectedFiles: List<SharedFile>,
    onAddFiles: () -> Unit,
    onRemoveFile: (String) -> Unit,
    onHost: () -> Unit,
    onJoin: () -> Unit
) {
    Spacer(modifier = Modifier.height(24.dp))

    // Icon
    Box(
        modifier = Modifier
            .size(100.dp)
            .background(AccentPurple.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Shield,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = AccentPurple
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = "Private Share",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = TextPrimary
    )

    Text(
        text = "Anonymous file sharing over Tor",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
    )

    Spacer(modifier = Modifier.height(24.dp))

    // File Selection Section
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Files to Share",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                TextButton(onClick = onAddFiles) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = AccentCyan)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Files", color = AccentCyan)
                }
            }

            if (selectedFiles.isEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .background(DarkSurfaceVariant, RoundedCornerShape(8.dp))
                        .clickable { onAddFiles() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Outlined.FileUpload,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Tap to select files",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                selectedFiles.forEach { file ->
                    FileListItem(
                        file = file,
                        onRemove = { onRemoveFile(file.id) }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${selectedFiles.size} file(s) - ${FileShareManager.getTotalSizeHuman()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AccentCyan
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(24.dp))

    // Host Button
    Button(
        onClick = onHost,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
        enabled = selectedFiles.isNotEmpty()
    ) {
        Icon(Icons.Outlined.Upload, contentDescription = null)
        Spacer(modifier = Modifier.width(12.dp))
        Text("Share Files", fontWeight = FontWeight.SemiBold)
    }

    // Join Button
    OutlinedButton(
        onClick = onJoin,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Icon(Icons.Outlined.Download, contentDescription = null, tint = AccentCyan)
        Spacer(modifier = Modifier.width(12.dp))
        Text("Receive Files", color = AccentCyan, fontWeight = FontWeight.SemiBold)
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Info
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = DarkSurface.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp)) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                "Files are bundled into a ZIP and shared securely via Tor. Both parties need SecureBox.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun FileListItem(file: SharedFile, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Outlined.InsertDriveFile,
            contentDescription = null,
            tint = AccentCyan,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = file.getSizeHuman(),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Remove",
                tint = AccentRed,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StartingContent(
    progress: Int,
    message: String,
    pulseScale: Float,
    onCancel: () -> Unit
) {
    Spacer(modifier = Modifier.height(48.dp))

    Box(
        modifier = Modifier
            .size(120.dp)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .background(AccentPurple.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Shield,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = AccentPurple
        )
    }

    Spacer(modifier = Modifier.height(24.dp))

    Text(
        text = "Connecting to Tor...",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = TextPrimary
    )

    Text(
        text = message.ifEmpty { "Initializing..." },
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(24.dp))

    LinearProgressIndicator(
        progress = progress / 100f,
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp)),
        color = AccentPurple,
        trackColor = DarkSurfaceVariant
    )

    Text(
        text = "$progress%",
        style = MaterialTheme.typography.titleMedium,
        color = AccentPurple,
        fontWeight = FontWeight.Bold
    )

    Spacer(modifier = Modifier.height(32.dp))

    OutlinedButton(
        onClick = onCancel,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text("Cancel", color = TextSecondary)
    }
}

@Composable
private fun HostingContent(
    connectionInfo: ConnectionInfo?,
    qrBitmap: Bitmap?,
    shareInfo: ShareInfo?,
    peerJustDisconnected: Boolean,
    backgroundHostingEnabled: Boolean,
    useObfuscatedLink: Boolean,
    onToggleObfuscation: () -> Unit,
    onToggleBackgroundHosting: () -> Unit,
    onCopyUri: () -> Unit,
    onShare: () -> Unit,
    onStop: () -> Unit
) {
    // Show disconnect notification if peer just left
    if (peerJustDisconnected) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AccentRed.copy(alpha = 0.15f)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.PersonOff,
                    contentDescription = null,
                    tint = AccentRed,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        "Peer Disconnected",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AccentRed
                    )
                    Text(
                        "Waiting for new connection...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    Text(
        text = "Waiting for peer...",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = TextPrimary
    )

    Text(
        text = "Share this QR code or link with your peer",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
    )

    // Share info
    shareInfo?.let { info ->
        Spacer(modifier = Modifier.height(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AccentGreen.copy(alpha = 0.15f)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.FolderZip,
                    contentDescription = null,
                    tint = AccentGreen,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        "${info.fileCount} file(s) ready",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        "Total size: ${info.fileSizeHuman}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // QR Code
    Card(
        modifier = Modifier.size(250.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            qrBitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "QR Code",
                    modifier = Modifier.fillMaxSize()
                )
            } ?: CircularProgressIndicator(color = AccentPurple)
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Connection URI
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (useObfuscatedLink) "Disguised Code" else "Connection Link",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (useObfuscatedLink) {
                    connectionInfo?.toObfuscatedCode() ?: ""
                } else {
                    connectionInfo?.toUri() ?: ""
                },
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = if (useObfuscatedLink) AccentGreen else AccentCyan
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Obfuscation Toggle
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DarkSurface.copy(alpha = 0.5f))
            .clickable { onToggleObfuscation() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (useObfuscatedLink) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            contentDescription = null,
            tint = if (useObfuscatedLink) AccentGreen else TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Disguise Link",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Text(
                if (useObfuscatedLink) "Link looks like a license key" else "Show original .onion link",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Switch(
            checked = useObfuscatedLink,
            onCheckedChange = { onToggleObfuscation() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = AccentGreen,
                checkedTrackColor = AccentGreen.copy(alpha = 0.5f)
            )
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Copy + Share Buttons
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Copy Button
        OutlinedButton(
            onClick = onCopyUri,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = AccentCyan)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Copy", color = AccentCyan)
        }

        // Share Button
        Button(
            onClick = onShare,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
        ) {
            Icon(Icons.Outlined.Share, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Share")
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Background Hosting Toggle
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (backgroundHostingEnabled) AccentCyan.copy(alpha = 0.15f) else DarkSurface
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (backgroundHostingEnabled) Icons.Filled.Cloud else Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = if (backgroundHostingEnabled) AccentCyan else TextSecondary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Background Hosting",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Text(
                    if (backgroundHostingEnabled)
                        "Session stays active when app is minimized"
                    else
                        "Enable to keep hosting when leaving the app",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Switch(
                checked = backgroundHostingEnabled,
                onCheckedChange = { onToggleBackgroundHosting() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AccentCyan,
                    checkedTrackColor = AccentCyan.copy(alpha = 0.5f)
                )
            )
        }
    }

    // Battery warning when enabled
    if (backgroundHostingEnabled) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.BatteryAlert,
                contentDescription = null,
                tint = AccentRed.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "Uses more battery while active",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }

    Spacer(modifier = Modifier.height(24.dp))

    // Stop Button
    Button(
        onClick = onStop,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
    ) {
        Icon(Icons.Filled.Stop, contentDescription = null)
        Spacer(modifier = Modifier.width(12.dp))
        Text("Stop Hosting", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ConnectingContent(address: String, onCancel: () -> Unit) {
    Spacer(modifier = Modifier.height(48.dp))

    CircularProgressIndicator(color = AccentPurple, modifier = Modifier.size(64.dp))

    Spacer(modifier = Modifier.height(24.dp))

    Text(
        text = "Connecting...",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = TextPrimary
    )

    Text(
        text = "Connecting to $address",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
    )

    Spacer(modifier = Modifier.height(32.dp))

    OutlinedButton(
        onClick = onCancel,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text("Cancel", color = TextSecondary)
    }
}

@Composable
private fun ConnectedContent(
    connectionInfo: ConnectionInfo?,
    shareInfo: ShareInfo?,
    isHost: Boolean,
    isDownloading: Boolean,
    downloadComplete: Boolean,
    downloadError: String?,
    downloadProgress: Float,
    downloadedBytes: Long,
    onDownload: () -> Unit,
    onDisconnect: () -> Unit
) {
    // Helper to format bytes
    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
    Spacer(modifier = Modifier.height(32.dp))

    Box(
        modifier = Modifier
            .size(100.dp)
            .background(AccentGreen.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = AccentGreen
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = "Connected!",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = AccentGreen
    )

    Text(
        text = "Secure connection established",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
    )

    Spacer(modifier = Modifier.height(24.dp))

    // Peer info
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.Person,
                contentDescription = null,
                tint = AccentCyan,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    if (isHost) "You are sharing" else "Connected to",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Text(
                    connectionInfo?.getShortAddress() ?: "Unknown",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // File info and download section
    if (isHost) {
        // Host view - show what's being shared
        shareInfo?.let { info ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AccentCyan.copy(alpha = 0.15f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.FolderZip,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            "Sharing ${info.fileCount} file(s)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Text(
                            "Size: ${info.fileSizeHuman}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            "Waiting for peer to download...",
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentCyan
                        )
                    }
                }
            }
        }
    } else {
        // Client view - show download option
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = when {
                    downloadComplete -> AccentGreen.copy(alpha = 0.15f)
                    downloadError != null -> AccentRed.copy(alpha = 0.15f)
                    else -> DarkSurface
                }
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when {
                            downloadComplete -> Icons.Filled.CheckCircle
                            downloadError != null -> Icons.Filled.Error
                            else -> Icons.Outlined.FolderZip
                        },
                        contentDescription = null,
                        tint = when {
                            downloadComplete -> AccentGreen
                            downloadError != null -> AccentRed
                            else -> AccentCyan
                        },
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (shareInfo != null) {
                            Text(
                                "${shareInfo.fileCount} file(s) available",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            Text(
                                "Size: ${shareInfo.fileSizeHuman}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        } else {
                            Text(
                                "Fetching file info...",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextSecondary
                            )
                        }

                        if (downloadComplete) {
                            Text(
                                stringResource(R.string.downloaded_to_downloads),
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentGreen
                            )
                        }
                        if (downloadError != null) {
                            Text(
                                "Error: $downloadError",
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentRed
                            )
                        }
                    }
                }

                if (!downloadComplete && shareInfo != null) {
                    Spacer(modifier = Modifier.height(16.dp))

                    if (isDownloading) {
                        // Progress bar during download
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LinearProgressIndicator(
                                progress = downloadProgress,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = AccentCyan,
                                trackColor = DarkSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${(downloadProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AccentCyan,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "${formatBytes(downloadedBytes)} / ${shareInfo.fileSizeHuman}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    } else {
                        // Download Button
                        Button(
                            onClick = onDownload,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Download Files", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(32.dp))

    Button(
        onClick = onDisconnect,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
    ) {
        Icon(Icons.Filled.Stop, contentDescription = null)
        Spacer(modifier = Modifier.width(12.dp))
        Text("Disconnect", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ErrorContent(message: String, onRetry: () -> Unit) {
    Spacer(modifier = Modifier.height(48.dp))

    Box(
        modifier = Modifier
            .size(120.dp)
            .background(AccentRed.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Error,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = AccentRed
        )
    }

    Spacer(modifier = Modifier.height(24.dp))

    Text(
        text = "Connection Failed",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = AccentRed
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AccentRed.copy(alpha = 0.1f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp)) {
            Icon(
                Icons.Outlined.Warning,
                contentDescription = null,
                tint = AccentRed,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = AccentRed)
        }
    }

    Spacer(modifier = Modifier.height(32.dp))

    Button(
        onClick = onRetry,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
    ) {
        Text("Try Again", fontWeight = FontWeight.SemiBold)
    }
}
