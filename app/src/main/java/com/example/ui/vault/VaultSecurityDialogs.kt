package com.example.ui.vault

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.security.PinChangeResult
import com.example.security.PinRecoveryResult
import com.example.security.PrivateVaultManager
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultSecuritySettingsDialog(
    vaultManager: PrivateVaultManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalThemeColors.current
    val scope = rememberCoroutineScope()

    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var statusError by remember { mutableStateOf<String?>(null) }
    var statusSuccess by remember { mutableStateOf<String?>(null) }
    var generatedCode by remember { mutableStateOf<String?>(null) }
    var hasRecoveryCode by remember { mutableStateOf(vaultManager.isRecoveryCodeConfigured()) }
    var isBusy by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val dialogShape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 22.dp)
        Box(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .panel3DEnter()
                .clip(dialogShape)
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, dialogShape)
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("vault_security_scroll_container"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Vault Security",
                    color = theme.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Change PIN",
                    color = theme.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) currentPin = it },
                    label = { Text("Current PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("vault_current_pin_input")
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it },
                    label = { Text("New PIN (4 digits)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("vault_new_pin_input")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text("Confirm New PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("vault_confirm_pin_input")
                )

                Button(
                    enabled = !isBusy && currentPin.isNotEmpty() && newPin.isNotEmpty() && confirmPin.isNotEmpty(),
                    onClick = {
                        statusError = null
                        statusSuccess = null
                        if (newPin != confirmPin) {
                            statusError = "New PINs do not match."
                            return@Button
                        }
                        isBusy = true
                        scope.launch(Dispatchers.Main.immediate) {
                            val result = withContext(Dispatchers.Default) {
                                vaultManager.changePin(currentPin, newPin)
                            }
                            isBusy = false
                            when (result) {
                                PinChangeResult.Success -> {
                                    currentPin = ""
                                    newPin = ""
                                    confirmPin = ""
                                    statusSuccess = "PIN updated securely."
                                }
                                PinChangeResult.InvalidNewPin ->
                                    statusError = "PIN must be 4 to 8 digits."
                                is PinChangeResult.CurrentPinIncorrect ->
                                    statusError = "Current PIN incorrect (${result.remainingAttempts} left)."
                                is PinChangeResult.LockedOut ->
                                    statusError = "Locked for ${result.remainingSeconds}s."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .press3D(
                            style = Press3DStyle.BUTTON,
                            enabled = !isBusy && currentPin.isNotEmpty() && newPin.isNotEmpty() && confirmPin.isNotEmpty()
                        )
                        .testTag("vault_change_pin_submit")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.height(18.dp).width(18.dp))
                    } else {
                        Text("Update PIN", color = Color.White, textAlign = TextAlign.Center)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (hasRecoveryCode) "Recovery Code (Active)" else "Recovery Code (Not Set)",
                    color = theme.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Text(
                    text = "Generate a single-use code to reset your PIN if forgotten. Only its salted hash is stored on device.",
                    color = theme.textSecondary,
                    fontSize = 12.sp
                )

                generatedCode?.let { code ->
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(theme.primary.copy(alpha = 0.12f))
                            .border(1.dp, theme.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = code,
                            color = theme.textPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .padding(end = 8.dp)
                                .testTag("vault_generated_recovery_code")
                        )
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Vault Recovery Code", code))
                                Toast.makeText(context, "Recovery code copied", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .press3D(Press3DStyle.BUTTON)
                        ) {
                            Text("Copy", color = theme.primary, textAlign = TextAlign.Center)
                        }
                    }
                }

                TextButton(
                    enabled = !isBusy,
                    onClick = {
                        statusError = null
                        statusSuccess = null
                        isBusy = true
                        scope.launch(Dispatchers.Main.immediate) {
                            val code = withContext(Dispatchers.Default) {
                                vaultManager.setupRecoveryCode()
                            }
                            isBusy = false
                            hasRecoveryCode = true
                            generatedCode = code
                            statusSuccess = "Save this recovery code offline. It is shown only once."
                        }
                    },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.BUTTON, enabled = !isBusy)
                        .testTag("vault_generate_recovery_code")
                ) {
                    Text(
                        text = if (hasRecoveryCode) "Regenerate Recovery Code" else "Generate Recovery Code",
                        color = theme.primary,
                        textAlign = TextAlign.Center
                    )
                }

                statusError?.let {
                    Text(text = it, color = Color(0xFFFF5252), fontSize = 12.sp)
                }
                statusSuccess?.let {
                    Text(text = it, color = theme.primary, fontSize = 12.sp)
                }

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(
                        onClick = { if (!isBusy) onDismiss() },
                        modifier = Modifier.press3D(style = Press3DStyle.BUTTON, enabled = !isBusy)
                    ) {
                        Text("Done", color = theme.primary, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultPinRecoveryDialog(
    vaultManager: PrivateVaultManager,
    onRecovered: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalThemeColors.current
    val scope = rememberCoroutineScope()

    var recoveryCode by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var rotatedCode by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val dialogShape = RoundedCornerShape(if (theme.isPremiumLight) 24.dp else 22.dp)
        Box(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .panel3DEnter()
                .clip(dialogShape)
                .background(theme.dialogBackground)
                .border(1.dp, theme.border, dialogShape)
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("vault_recovery_scroll_container"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (rotatedCode == null) "Recover Vault PIN" else "Save New Recovery Code",
                    color = theme.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                val nextCode = rotatedCode
                if (nextCode != null) {
                    Text(
                        text = "Your PIN has been reset. Your old recovery code is now invalid. Save this new single-use code:",
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = nextCode,
                        color = theme.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        modifier = Modifier.testTag("vault_rotated_recovery_code")
                    )
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Vault Recovery Code", nextCode))
                            Toast.makeText(context, "New recovery code copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.press3D(Press3DStyle.BUTTON)
                    ) {
                        Text("Copy Code", color = theme.primary, textAlign = TextAlign.Center)
                    }
                } else {
                    Text(
                        text = "Enter your saved recovery code to reset your Private Vault PIN.",
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = recoveryCode,
                        onValueChange = { recoveryCode = it },
                        label = { Text("Recovery Code (XXXX-XXXX-XXXX)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("vault_recovery_code_input")
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it },
                        label = { Text("New PIN (4 digits)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("vault_recovery_new_pin_input")
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text("Confirm New PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("vault_recovery_confirm_pin_input")
                    )
                    errorMsg?.let {
                        Text(text = it, color = Color(0xFFFF5252), fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (rotatedCode != null) {
                        Button(
                            onClick = onRecovered,
                            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .press3D(Press3DStyle.BUTTON)
                        ) {
                            Text("Unlock Vault", color = Color.White, textAlign = TextAlign.Center)
                        }
                    } else {
                        TextButton(
                            onClick = { if (!isBusy) onDismiss() },
                            modifier = Modifier.press3D(style = Press3DStyle.BUTTON, enabled = !isBusy)
                        ) {
                            Text("Cancel", color = theme.textSecondary, textAlign = TextAlign.Center)
                        }
                        Button(
                            enabled = !isBusy && recoveryCode.isNotBlank() && newPin.isNotEmpty() && confirmPin.isNotEmpty(),
                            onClick = {
                                errorMsg = null
                                if (newPin != confirmPin) {
                                    errorMsg = "New PINs do not match."
                                    return@Button
                                }
                                isBusy = true
                                scope.launch(Dispatchers.Main.immediate) {
                                    val result = withContext(Dispatchers.Default) {
                                        vaultManager.recoverPinWithCode(recoveryCode, newPin)
                                    }
                                    isBusy = false
                                    when (result) {
                                        is PinRecoveryResult.Success -> rotatedCode = result.newRecoveryCode
                                        PinRecoveryResult.NotConfigured ->
                                            errorMsg = "No recovery code is configured for this vault."
                                        PinRecoveryResult.InvalidNewPin ->
                                            errorMsg = "PIN must be 4 to 8 digits."
                                        is PinRecoveryResult.InvalidCode ->
                                            errorMsg = "Invalid recovery code (${result.remainingAttempts} left)."
                                        is PinRecoveryResult.LockedOut ->
                                            errorMsg = "Locked for ${result.remainingSeconds}s."
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .press3D(
                                    style = Press3DStyle.BUTTON,
                                    enabled = !isBusy && recoveryCode.isNotBlank() && newPin.isNotEmpty() && confirmPin.isNotEmpty()
                                )
                                .testTag("vault_recovery_submit")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.height(18.dp).width(18.dp))
                            } else {
                                Text("Reset PIN", color = Color.White, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}
