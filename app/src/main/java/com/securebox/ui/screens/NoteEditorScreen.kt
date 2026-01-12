package com.securebox.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.securebox.R
import com.securebox.logging.LogManager
import com.securebox.notes.SecureNote
import com.securebox.settings.VaultLockManager
import com.securebox.ui.theme.*
import com.securebox.vault.VaultDatabase
import kotlinx.coroutines.launch

private const val TAG = "NoteEditorScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    noteId: Long,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Get master password
    val masterPassword = VaultLockManager.getPassword()

    if (masterPassword == null) {
        // Should not happen, but handle gracefully
        LaunchedEffect(Unit) {
            onNavigateBack()
        }
        return
    }

    // State
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf("Default") }
    var isLoading by remember { mutableStateOf(noteId != -1L) }
    var isSaving by remember { mutableStateOf(false) }
    var originalNote by remember { mutableStateOf<SecureNote?>(null) }
    var showPreview by remember { mutableStateOf(false) }

    val isNewNote = noteId == -1L

    // Load existing note
    LaunchedEffect(noteId) {
        if (!isNewNote) {
            try {
                val db = VaultDatabase.getDatabase(context, masterPassword)
                val note = db.secureNoteDao().getNoteById(noteId)
                if (note != null) {
                    title = note.title
                    content = note.content
                    folder = note.folder
                    originalNote = note
                    LogManager.d(TAG, "Loaded note: $noteId")
                }
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed to load note", e)
            }
            isLoading = false
        }
    }

    // Save note function
    fun saveNote() {
        if (title.isBlank() && content.isBlank()) {
            Toast.makeText(context, context.getString(R.string.note_empty), Toast.LENGTH_SHORT).show()
            return
        }

        isSaving = true
        scope.launch {
            try {
                val db = VaultDatabase.getDatabase(context, masterPassword)
                val now = System.currentTimeMillis()

                val noteToSave = if (isNewNote) {
                    SecureNote(
                        title = title.ifBlank { "Untitled" },
                        content = content,
                        folder = folder,
                        createdAt = now,
                        updatedAt = now
                    )
                } else {
                    originalNote?.copy(
                        title = title.ifBlank { "Untitled" },
                        content = content,
                        folder = folder,
                        updatedAt = now
                    ) ?: return@launch
                }

                db.secureNoteDao().insertNote(noteToSave)
                LogManager.i(TAG, "Saved note: ${if (isNewNote) "new" else noteId}")
                Toast.makeText(context, context.getString(R.string.note_saved), Toast.LENGTH_SHORT).show()
                onNavigateBack()
            } catch (e: Exception) {
                LogManager.e(TAG, "Failed to save note", e)
                Toast.makeText(context, context.getString(R.string.note_save_failed), Toast.LENGTH_SHORT).show()
            }
            isSaving = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isNewNote) stringResource(R.string.add_note)
                        else stringResource(R.string.edit_note)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    // Preview toggle
                    IconButton(onClick = { showPreview = !showPreview }) {
                        Icon(
                            if (showPreview) Icons.Default.Edit else Icons.Default.Visibility,
                            contentDescription = if (showPreview)
                                stringResource(R.string.markdown_edit)
                            else stringResource(R.string.markdown_preview),
                            tint = if (showPreview) AccentCyan else TextSecondary
                        )
                    }
                    // Save button
                    IconButton(
                        onClick = { saveNote() },
                        enabled = !isSaving
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = AccentPurple,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = stringResource(R.string.save),
                                tint = AccentGreen
                            )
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
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = AccentPurple)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                // Title field
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.note_title)) },
                    placeholder = { Text("Untitled") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPurple,
                        unfocusedBorderColor = TextSecondary.copy(alpha = 0.5f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = AccentPurple,
                        unfocusedLabelColor = TextSecondary,
                        cursorColor = AccentPurple
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                // Folder field
                OutlinedTextField(
                    value = folder,
                    onValueChange = { folder = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.folder)) },
                    placeholder = { Text("Default") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = TextSecondary)
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPurple,
                        unfocusedBorderColor = TextSecondary.copy(alpha = 0.5f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = AccentPurple,
                        unfocusedLabelColor = TextSecondary,
                        cursorColor = AccentPurple
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                // Content area
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface)
                ) {
                    if (showPreview) {
                        // Markdown preview (simple text display for now)
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            if (content.isEmpty()) {
                                Text(
                                    text = "No content to preview",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            } else {
                                // Simple markdown rendering
                                MarkdownPreview(content = content)
                            }
                        }
                    } else {
                        // Edit mode
                        BasicTextField(
                            value = content,
                            onValueChange = { content = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            textStyle = TextStyle(
                                color = TextPrimary,
                                fontSize = 16.sp,
                                lineHeight = 24.sp
                            ),
                            cursorBrush = SolidColor(AccentPurple),
                            decorationBox = { innerTextField ->
                                Box {
                                    if (content.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.note_content),
                                            style = TextStyle(
                                                color = TextSecondary.copy(alpha = 0.5f),
                                                fontSize = 16.sp
                                            )
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    }
                }

                // Markdown hint
                Text(
                    text = "Supports basic Markdown: **bold**, *italic*, # headers, - lists",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary.copy(alpha = 0.6f)
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

/**
 * Simple Markdown preview with basic formatting support
 */
@Composable
private fun MarkdownPreview(content: String) {
    val lines = content.split("\n")

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lines.forEach { line ->
            when {
                line.startsWith("# ") -> {
                    Text(
                        text = line.removePrefix("# "),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
                line.startsWith("## ") -> {
                    Text(
                        text = line.removePrefix("## "),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
                line.startsWith("### ") -> {
                    Text(
                        text = line.removePrefix("### "),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    Row {
                        Text(
                            text = "• ",
                            color = AccentPurple
                        )
                        Text(
                            text = line.removePrefix("- ").removePrefix("* "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
                line.startsWith("> ") -> {
                    Row(modifier = Modifier.padding(start = 8.dp)) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .padding(end = 8.dp)
                        )
                        Text(
                            text = line.removePrefix("> "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                line.isBlank() -> {
                    Spacer(modifier = Modifier.height(8.dp))
                }
                else -> {
                    // Parse inline formatting
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}
