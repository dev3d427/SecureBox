package com.securebox.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.securebox.R
import com.securebox.logging.LogManager
import com.securebox.media.ExifUtils
import com.securebox.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ExifViewerScreen"

data class UnifiedMetadataTag(
    val name: String,
    val displayName: String,
    val value: String,
    val category: String,
    val isSensitive: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExifViewerScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var metadataTags by remember { mutableStateOf<List<UnifiedMetadataTag>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var sensitiveCount by remember { mutableStateOf(0) }
    var showStripDialog by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var processingStatus by remember { mutableStateOf("") }
    var stripAsPng by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            selectedUri = it
            isLoading = true
            scope.launch {
                val tags = withContext(Dispatchers.IO) {
                    ExifUtils.readExifData(context, it)
                }
                metadataTags = tags.map { tag ->
                    UnifiedMetadataTag(tag.name, tag.displayName, tag.value, tag.category.displayName, tag.isSensitive)
                }
                sensitiveCount = tags.count { tag -> tag.isSensitive }
                isLoading = false
            }
        }
    }

    val saveJpegLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri ->
        uri?.let { outputUri ->
            selectedUri?.let { inputUri ->
                isProcessing = true
                processingStatus = "Processing..."
                scope.launch {
                    val success = withContext(Dispatchers.IO) {
                        try {
                            context.contentResolver.openOutputStream(outputUri)?.use { outputStream ->
                                ExifUtils.stripAllMetadataForensic(context, inputUri, outputStream, 95)
                            } ?: false
                        } catch (e: Exception) {
                            LogManager.e(TAG, "Failed to save stripped image", e)
                            false
                        }
                    }
                    isProcessing = false
                    Toast.makeText(context, context.getString(if (success) R.string.exif_saved else R.string.exif_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val savePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        uri?.let { outputUri ->
            selectedUri?.let { inputUri ->
                isProcessing = true
                processingStatus = "Processing..."
                scope.launch {
                    val success = withContext(Dispatchers.IO) {
                        try {
                            context.contentResolver.openOutputStream(outputUri)?.use { outputStream ->
                                ExifUtils.stripAllMetadataForensicPng(context, inputUri, outputStream)
                            } ?: false
                        } catch (e: Exception) {
                            LogManager.e(TAG, "Failed to save stripped PNG", e)
                            false
                        }
                    }
                    isProcessing = false
                    Toast.makeText(context, context.getString(if (success) R.string.exif_saved else R.string.exif_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Strip Dialog
    if (showStripDialog) {
        AlertDialog(
            onDismissRequest = { if (!isProcessing) showStripDialog = false },
            title = { Text("Strip Metadata", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Choose output format:", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !stripAsPng,
                            onClick = { stripAsPng = false },
                            label = { Text("JPEG") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentPurple.copy(alpha = 0.2f),
                                selectedLabelColor = AccentPurple
                            )
                        )
                        FilterChip(
                            selected = stripAsPng,
                            onClick = { stripAsPng = true },
                            label = { Text("PNG (lossless)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentPurple.copy(alpha = 0.2f),
                                selectedLabelColor = AccentPurple
                            )
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStripDialog = false
                        if (stripAsPng) savePngLauncher.launch("clean_image.png")
                        else saveJpegLauncher.launch("clean_image.jpg")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
                ) {
                    Text("Save Clean Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStripDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = DarkSurfaceVariant
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.exif_viewer)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    if (selectedUri != null && metadataTags.isNotEmpty() && !isProcessing) {
                        TextButton(
                            onClick = { showStripDialog = true }
                        ) {
                            Text("Clean", color = AccentPurple)
                        }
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Select Image button
            Button(
                onClick = { imagePickerLauncher.launch(arrayOf("image/*")) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DarkSurface)
            ) {
                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Select Image", color = TextPrimary)
            }

            // Processing indicator
            if (isProcessing) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(processingStatus, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                        Spacer(modifier = Modifier.height(16.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = AccentPurple,
                            trackColor = DarkSurfaceVariant
                        )
                    }
                }
            }

            if (selectedUri != null && !isProcessing) {
                // Preview Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface)
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(selectedUri).crossfade(true).build(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                // Stats Row
                if (!isLoading && metadataTags.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatCard(
                            value = metadataTags.size.toString(),
                            label = "Total",
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            value = sensitiveCount.toString(),
                            label = "Sensitive",
                            highlight = sensitiveCount > 0,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            value = metadataTags.groupBy { it.category }.size.toString(),
                            label = "Categories",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Content
                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = AccentPurple, strokeWidth = 3.dp)
                        }
                    }
                    metadataTags.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .background(AccentGreen.copy(alpha = 0.1f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(32.dp))
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Text("Clean", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                Text("No metadata found", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val groupedTags = metadataTags.groupBy { it.category }
                            groupedTags.forEach { (category, tags) ->
                                item {
                                    CategoryHeader(category, tags.size, tags.count { it.isSensitive })
                                }
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = DarkSurface)
                                    ) {
                                        Column(modifier = Modifier.padding(4.dp)) {
                                            tags.forEachIndexed { index, tag ->
                                                MetadataRow(tag)
                                                if (index < tags.size - 1) {
                                                    Divider(
                                                        modifier = Modifier.padding(horizontal = 12.dp),
                                                        color = DarkSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                item { Spacer(modifier = Modifier.height(4.dp)) }
                            }
                            item { Spacer(modifier = Modifier.height(16.dp)) }
                        }
                    }
                }
            } else if (!isProcessing) {
                // Empty State
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .background(DarkSurface, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.ImageSearch, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(40.dp))
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Text("Select a file", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Analyze and clean metadata", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    value: String,
    label: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) AccentRed.copy(alpha = 0.1f) else DarkSurface
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (highlight) AccentRed else TextPrimary
            )
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun CategoryHeader(category: String, total: Int, sensitive: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            category,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$total", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            if (sensitive > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(AccentRed.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("$sensitive", style = MaterialTheme.typography.labelSmall, color = AccentRed)
                }
            }
        }
    }
}

@Composable
private fun MetadataRow(tag: UnifiedMetadataTag) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(0.45f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tag.isSensitive) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(AccentRed, CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                tag.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = if (tag.isSensitive) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            tag.value,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.55f),
            textAlign = TextAlign.End
        )
    }
}
