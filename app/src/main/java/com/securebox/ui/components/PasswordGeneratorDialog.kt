package com.securebox.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import com.securebox.utils.ClipboardHelper
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.securebox.R
import com.securebox.crypto.PasswordGenerator
import com.securebox.crypto.PasswordOptions
import com.securebox.crypto.PasswordStrength
import com.securebox.logging.LogManager
import com.securebox.ui.theme.*
import kotlin.math.roundToInt

private const val TAG = "PasswordGeneratorDialog"

@Composable
fun PasswordGeneratorDialog(
    onDismiss: () -> Unit,
    onPasswordSelected: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var passwordLength by remember { mutableFloatStateOf(16f) }
    var includeLowercase by remember { mutableStateOf(true) }
    var includeUppercase by remember { mutableStateOf(true) }
    var includeDigits by remember { mutableStateOf(true) }
    var includeSymbols by remember { mutableStateOf(true) }
    var excludeSimilar by remember { mutableStateOf(false) }
    var selectedPreset by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current

    // Calculate strength
    val strength = remember(password) {
        if (password.isEmpty()) PasswordStrength.WEAK
        else PasswordGenerator.calculateStrength(password)
    }
    val entropy = remember(password) {
        PasswordGenerator.calculateEntropy(password)
    }
    val strengthProgress = remember(password) {
        PasswordGenerator.getStrengthProgress(password)
    }

    // Animated values
    val animatedProgress by animateFloatAsState(
        targetValue = strengthProgress,
        animationSpec = tween(300),
        label = "progress"
    )
    val strengthColor by animateColorAsState(
        targetValue = when (strength) {
            PasswordStrength.WEAK -> AccentRed
            PasswordStrength.FAIR -> AccentOrange
            PasswordStrength.STRONG -> AccentGreen
            PasswordStrength.VERY_STRONG -> AccentCyan
        },
        animationSpec = tween(300),
        label = "color"
    )

    fun generatePassword(shouldVibrate: Boolean = true) {
        val options = PasswordOptions(
            includeLowercase = includeLowercase,
            includeUppercase = includeUppercase,
            includeDigits = includeDigits,
            includeSymbols = includeSymbols,
            excludeSimilar = excludeSimilar
        )
        password = PasswordGenerator.generate(passwordLength.roundToInt(), options)
        if (shouldVibrate) vibrate(context)
    }

    fun applyPreset(preset: String) {
        selectedPreset = preset
        when (preset) {
            "pin" -> {
                includeLowercase = false
                includeUppercase = false
                includeDigits = true
                includeSymbols = false
                excludeSimilar = false
                passwordLength = 6f
                password = PasswordGenerator.generatePin(6)
            }
            "passphrase" -> {
                password = PasswordGenerator.generatePassphrase(4, "-", true)
            }
            "complex" -> {
                includeLowercase = true
                includeUppercase = true
                includeDigits = true
                includeSymbols = true
                excludeSimilar = false
                passwordLength = 24f
                generatePassword()
            }
        }
        vibrate(context)
    }

    // Generate initial password
    LaunchedEffect(Unit) {
        generatePassword(shouldVibrate = false)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.9f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = DarkBackground)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.password_generator),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Scrollable content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Password Display Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Password Text
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = password.ifEmpty { "---" },
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        if (selectedPreset == "passphrase") {
                                            password = PasswordGenerator.generatePassphrase(4, "-", true)
                                            vibrate(context)
                                        } else {
                                            generatePassword()
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.generate),
                                        tint = AccentCyan
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (password.isNotEmpty()) {
                                            ClipboardHelper.copyWithAutoClear(context, password, "Password")
                                            Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                                            vibrate(context)
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = stringResource(R.string.copied),
                                        tint = AccentPurple
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Strength Bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(DarkSurfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animatedProgress)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(strengthColor, strengthColor.copy(alpha = 0.7f))
                                            )
                                        )
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Strength Text and Entropy
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = when (strength) {
                                        PasswordStrength.WEAK -> stringResource(R.string.strength_weak)
                                        PasswordStrength.FAIR -> stringResource(R.string.strength_fair)
                                        PasswordStrength.STRONG -> stringResource(R.string.strength_strong)
                                        PasswordStrength.VERY_STRONG -> stringResource(R.string.strength_very_strong)
                                    },
                                    color = strengthColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = stringResource(R.string.entropy_bits, entropy),
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    // Length Slider
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(stringResource(R.string.length), color = TextPrimary)
                                Text(
                                    "${passwordLength.roundToInt()} ${stringResource(R.string.characters)}",
                                    color = AccentPurple,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Slider(
                                value = passwordLength,
                                onValueChange = {
                                    passwordLength = it
                                    selectedPreset = null
                                },
                                onValueChangeFinished = {
                                    generatePassword()
                                },
                                valueRange = 4f..128f,
                                steps = 123,
                                colors = SliderDefaults.colors(
                                    thumbColor = AccentPurple,
                                    activeTrackColor = AccentPurple,
                                    inactiveTrackColor = DarkSurfaceVariant
                                )
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("4", color = TextSecondary, fontSize = 11.sp)
                                Text("128", color = TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }

                    // Options
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                stringResource(R.string.character_sets),
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )

                            OptionSwitch(
                                label = stringResource(R.string.uppercase),
                                checked = includeUppercase,
                                onCheckedChange = {
                                    includeUppercase = it
                                    selectedPreset = null
                                    generatePassword()
                                }
                            )
                            OptionSwitch(
                                label = stringResource(R.string.lowercase),
                                checked = includeLowercase,
                                onCheckedChange = {
                                    includeLowercase = it
                                    selectedPreset = null
                                    generatePassword()
                                }
                            )
                            OptionSwitch(
                                label = stringResource(R.string.digits),
                                checked = includeDigits,
                                onCheckedChange = {
                                    includeDigits = it
                                    selectedPreset = null
                                    generatePassword()
                                }
                            )
                            OptionSwitch(
                                label = stringResource(R.string.symbols),
                                checked = includeSymbols,
                                onCheckedChange = {
                                    includeSymbols = it
                                    selectedPreset = null
                                    generatePassword()
                                }
                            )

                            Divider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = DarkSurfaceVariant
                            )

                            OptionSwitch(
                                label = stringResource(R.string.exclude_similar),
                                checked = excludeSimilar,
                                onCheckedChange = {
                                    excludeSimilar = it
                                    selectedPreset = null
                                    generatePassword()
                                }
                            )
                        }
                    }

                    // Presets
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                stringResource(R.string.presets),
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PresetChip(
                                    label = stringResource(R.string.pin),
                                    icon = Icons.Default.Pin,
                                    selected = selectedPreset == "pin",
                                    onClick = { applyPreset("pin") },
                                    modifier = Modifier.weight(1f)
                                )
                                PresetChip(
                                    label = stringResource(R.string.passphrase),
                                    icon = Icons.Default.TextFields,
                                    selected = selectedPreset == "passphrase",
                                    onClick = { applyPreset("passphrase") },
                                    modifier = Modifier.weight(1f)
                                )
                                PresetChip(
                                    label = stringResource(R.string.complex),
                                    icon = Icons.Default.Security,
                                    selected = selectedPreset == "complex",
                                    onClick = { applyPreset("complex") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = TextSecondary
                        )
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(
                        onClick = {
                            LogManager.d(TAG, "Password selected, length=${password.length}")
                            onPasswordSelected(password)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentPurple
                        ),
                        enabled = password.isNotEmpty()
                    ) {
                        Text(stringResource(R.string.apply))
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextSecondary, fontSize = 14.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AccentPurple,
                checkedTrackColor = AccentPurple.copy(alpha = 0.5f),
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = DarkSurfaceVariant
            )
        )
    }
}

@Composable
private fun PresetChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AccentPurple else DarkSurfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) DarkBackground else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                label,
                color = if (selected) DarkBackground else TextSecondary,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

private fun vibrate(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            val vibrator = vibratorManager.defaultVibrator
            vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(50)
            }
        }
    } catch (e: Exception) {
        LogManager.w(TAG, "Vibration not available: ${e.message}")
    }
}
