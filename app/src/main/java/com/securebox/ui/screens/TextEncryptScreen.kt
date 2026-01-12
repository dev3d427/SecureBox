package com.securebox.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.securebox.utils.ClipboardHelper
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.securebox.R
import com.securebox.crypto.AESCrypto
import com.securebox.crypto.RSACrypto
import com.securebox.logging.LogManager
import com.securebox.ui.components.*
import com.securebox.ui.theme.*

private const val TAG = "TextEncryptScreen"

enum class EncryptionMode { AES, RSA }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextEncryptScreen(onNavigateBack: () -> Unit) {
    var inputText by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var outputText by remember { mutableStateOf("") }
    var encryptionMode by remember { mutableStateOf(EncryptionMode.AES) }
    var publicKey by remember { mutableStateOf("") }
    var privateKey by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showPasswordGenerator by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }

    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.text_encryption)) },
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
            // Mode Selection
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = encryptionMode == EncryptionMode.AES,
                    onClick = {
                        LogManager.d(TAG, "Encryption mode changed to AES-256")
                        encryptionMode = EncryptionMode.AES
                    },
                    label = { Text("AES-256") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentPurple,
                        selectedLabelColor = DarkBackground
                    )
                )
                FilterChip(
                    selected = encryptionMode == EncryptionMode.RSA,
                    onClick = {
                        LogManager.d(TAG, "Encryption mode changed to RSA")
                        encryptionMode = EncryptionMode.RSA
                    },
                    label = { Text("RSA") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentPurple,
                        selectedLabelColor = DarkBackground
                    )
                )
            }

            // Input Text
            CryptoTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = stringResource(R.string.text_to_encrypt_decrypt),
                singleLine = false,
                maxLines = 5
            )

            val passwordRequiredMsg = stringResource(R.string.password_required)
            val publicKeyRequiredMsg = stringResource(R.string.public_key_required)
            val privateKeyRequiredMsg = stringResource(R.string.private_key_required)
            val keyPairGeneratedMsg = stringResource(R.string.key_pair_generated)

            when (encryptionMode) {
                EncryptionMode.AES -> {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.password)) },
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

                    // Password Generator Dialog
                    if (showPasswordGenerator) {
                        PasswordGeneratorDialog(
                            onDismiss = { showPasswordGenerator = false },
                            onPasswordSelected = {
                                password = it
                                showPasswordGenerator = false
                            }
                        )
                    }
                }
                EncryptionMode.RSA -> {
                    CryptoTextField(
                        value = publicKey,
                        onValueChange = { publicKey = it },
                        label = stringResource(R.string.public_key_for_encryption),
                        singleLine = false,
                        maxLines = 3
                    )
                    CryptoTextField(
                        value = privateKey,
                        onValueChange = { privateKey = it },
                        label = stringResource(R.string.private_key_for_decryption),
                        singleLine = false,
                        maxLines = 3
                    )

                    CryptoButton(
                        text = stringResource(R.string.generate_key_pair),
                        onClick = {
                            LogManager.d(TAG, "Generating RSA key pair")
                            val keyPair = RSACrypto.generateKeyPair()
                            publicKey = keyPair.publicKey
                            privateKey = keyPair.privateKey
                            LogManager.i(TAG, "RSA key pair generated")
                            Toast.makeText(context, keyPairGeneratedMsg, Toast.LENGTH_SHORT).show()
                        },
                        isPrimary = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Action Buttons
            val encryptionFailedMsg = stringResource(R.string.encryption_failed)
            val decryptionFailedMsg = stringResource(R.string.decryption_failed)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CryptoButton(
                    text = stringResource(R.string.encrypt),
                    onClick = {
                        errorMessage = null
                        LogManager.d(TAG, "Encrypting text with $encryptionMode")
                        try {
                            outputText = when (encryptionMode) {
                                EncryptionMode.AES -> {
                                    if (password.isEmpty()) throw Exception(passwordRequiredMsg)
                                    AESCrypto.encrypt(inputText, password)
                                }
                                EncryptionMode.RSA -> {
                                    if (publicKey.isEmpty()) throw Exception(publicKeyRequiredMsg)
                                    RSACrypto.encrypt(inputText, publicKey)
                                }
                            }
                            LogManager.i(TAG, "Text encrypted successfully")
                        } catch (e: Exception) {
                            LogManager.e(TAG, "Encryption failed: ${e.message}")
                            errorMessage = "$encryptionFailedMsg: ${e.message}"
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                CryptoButton(
                    text = stringResource(R.string.decrypt),
                    onClick = {
                        errorMessage = null
                        LogManager.d(TAG, "Decrypting text with $encryptionMode")
                        try {
                            outputText = when (encryptionMode) {
                                EncryptionMode.AES -> {
                                    if (password.isEmpty()) throw Exception(passwordRequiredMsg)
                                    AESCrypto.decrypt(inputText, password)
                                }
                                EncryptionMode.RSA -> {
                                    if (privateKey.isEmpty()) throw Exception(privateKeyRequiredMsg)
                                    RSACrypto.decrypt(inputText, privateKey)
                                }
                            }
                            LogManager.i(TAG, "Text decrypted successfully")
                        } catch (e: Exception) {
                            LogManager.e(TAG, "Decryption failed: ${e.message}")
                            errorMessage = "$decryptionFailedMsg: ${e.message}"
                        }
                    },
                    modifier = Modifier.weight(1f),
                    isPrimary = false
                )
            }

            // Error Message
            errorMessage?.let {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AccentRed.copy(alpha = 0.2f))
                ) {
                    Text(
                        text = it,
                        color = AccentRed,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Output
            val copiedToClipboardMsg = stringResource(R.string.copied_to_clipboard)
            if (outputText.isNotEmpty()) {
                ResultCard(
                    title = stringResource(R.string.result),
                    content = outputText,
                    onCopy = {
                        LogManager.d(TAG, "Result copied to clipboard")
                        ClipboardHelper.copyWithAutoClear(context, outputText, "Encrypted Text")
                        Toast.makeText(context, copiedToClipboardMsg, Toast.LENGTH_SHORT).show()
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
