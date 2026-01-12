package com.securebox.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.securebox.utils.ClipboardHelper
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.securebox.R
import com.securebox.crypto.HashUtils
import com.securebox.logging.LogManager
import com.securebox.ui.components.*
import com.securebox.ui.theme.*

private const val TAG = "HashScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HashScreen(onNavigateBack: () -> Unit) {
    var inputText by remember { mutableStateOf("") }
    var selectedAlgorithm by remember { mutableStateOf(HashUtils.HashAlgorithm.SHA256) }
    var hashResult by remember { mutableStateOf("") }
    var compareHash by remember { mutableStateOf("") }
    var showComparison by remember { mutableStateOf(false) }

    val context = LocalContext.current

    val isMatch = remember(hashResult, compareHash) {
        hashResult.isNotEmpty() && compareHash.isNotEmpty() &&
                hashResult.equals(compareHash.trim(), ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.hash_generator)) },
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
            // Algorithm Selection
            Text(
                stringResource(R.string.algorithm),
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HashUtils.HashAlgorithm.entries.forEach { algorithm ->
                    FilterChip(
                        selected = selectedAlgorithm == algorithm,
                        onClick = {
                            LogManager.d(TAG, "Algorithm changed to: ${algorithm.displayName}")
                            selectedAlgorithm = algorithm
                        },
                        label = { Text(algorithm.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentGreen,
                            selectedLabelColor = DarkBackground
                        )
                    )
                }
            }

            // Input
            CryptoTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = stringResource(R.string.text_to_hash),
                singleLine = false,
                maxLines = 5
            )

            // Generate Button
            CryptoButton(
                text = stringResource(R.string.generate_hash),
                onClick = {
                    if (inputText.isNotEmpty()) {
                        LogManager.d(TAG, "Generating ${selectedAlgorithm.displayName} hash")
                        hashResult = HashUtils.hash(inputText, selectedAlgorithm)
                        LogManager.i(TAG, "Hash generated successfully")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = inputText.isNotEmpty()
            )

            // Result
            val hashCopiedMsg = stringResource(R.string.hash_copied)
            if (hashResult.isNotEmpty()) {
                ResultCard(
                    title = "${selectedAlgorithm.displayName} Hash",
                    content = hashResult,
                    onCopy = {
                        LogManager.d(TAG, "Hash copied to clipboard")
                        ClipboardHelper.copyWithAutoClear(context, hashResult, "Hash")
                        Toast.makeText(context, hashCopiedMsg, Toast.LENGTH_SHORT).show()
                    }
                )
            }

            // Comparison Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(R.string.compare_hash),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Switch(
                    checked = showComparison,
                    onCheckedChange = {
                        LogManager.d(TAG, "Hash comparison mode: ${if (it) "enabled" else "disabled"}")
                        showComparison = it
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AccentPurple,
                        checkedTrackColor = AccentPurple.copy(alpha = 0.5f)
                    )
                )
            }

            val hashesMatchMsg = stringResource(R.string.hashes_match)
            val hashesDontMatchMsg = stringResource(R.string.hashes_dont_match)

            if (showComparison) {
                CryptoTextField(
                    value = compareHash,
                    onValueChange = { compareHash = it },
                    label = stringResource(R.string.hash_to_compare)
                )

                if (compareHash.isNotEmpty() && hashResult.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isMatch) AccentGreen.copy(alpha = 0.2f)
                            else AccentRed.copy(alpha = 0.2f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isMatch) Icons.Default.Check else Icons.Default.Close,
                                contentDescription = null,
                                tint = if (isMatch) AccentGreen else AccentRed
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isMatch) hashesMatchMsg else hashesDontMatchMsg,
                                color = if (isMatch) AccentGreen else AccentRed,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
