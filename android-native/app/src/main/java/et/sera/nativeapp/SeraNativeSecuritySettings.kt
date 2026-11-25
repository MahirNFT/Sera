package et.sera.nativeapp

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

@Composable
internal fun SeraNativeSecuritySettings(
    modifier: Modifier = Modifier,
    lockEnabled: Boolean,
    onLockEnabledChanged: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    var pendingLockChange by remember { mutableStateOf<Boolean?>(null) }
    var message by remember { mutableStateOf("") }
    androidx.activity.compose.BackHandler{onBack()}

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SeraFluidPageHeading("Security & privacy",onBack)

        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("App lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Ask for your fingerprint or phone screen lock when you return to Sera.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = lockEnabled,
                        onCheckedChange = { pendingLockChange = it; message = "" }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Protected by your device", fontWeight = FontWeight.Medium)
                        Text(
                            "Sera uses Android authentication. Your fingerprint, face, PIN, or password stays on your phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (pendingLockChange != null) {
            val desired = pendingLockChange!!
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (desired) "Confirm app lock" else "Confirm lock removal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (desired) "Verify your identity to protect Sera with your device lock."
                        else "Verify your identity before turning off app lock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SeraDeviceAuthButtons(
                        title = if (desired) "Enable Sera app lock" else "Disable Sera app lock",
                        subtitle = "Confirm it's you to continue",
                        onAuthenticated = {
                            val change = pendingLockChange
                            if (change != null) {
                                onLockEnabledChanged(change)
                                pendingLockChange = null
                                message = if (change) "App lock is on." else "App lock is off."
                            }
                        },
                        onMessage = { message = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { pendingLockChange = null; message = "" }) { Text("Cancel") }
                }
            }
        }

        if (message.isNotBlank()) {
            Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }

        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Sign-in security", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Sera keeps your account session in encrypted app storage. App lock adds a device-authentication check when the app returns from the background.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun SeraNativeLockScreen(
    onUnlock: () -> Unit,
    onSignOut: () -> Unit
) {
    var message by remember { mutableStateOf("") }
    Box(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(30.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                Modifier.padding(horizontal = 24.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Text("Sera", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("Your account is protected", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "Unlock securely to continue.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (message.isNotBlank()) {
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                SeraDeviceAuthButtons(
                    title = "Unlock Sera",
                    subtitle = "Verify it's you to return to your account",
                    onAuthenticated = { message = ""; onUnlock() },
                    onMessage = { message = it },
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = onSignOut) {
                    Text("Sign out", color = MaterialTheme.colorScheme.onSurface.copy(alpha = .82f))
                }
            }
        }
    }
}

@Composable
private fun SeraDeviceAuthButtons(
    title: String,
    subtitle: String,
    onAuthenticated: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val keyguard = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    }
    val deviceSecure = remember(context) { keyguard.isDeviceSecure }
    val biometricReady = remember(context) {
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }
    val latestAuthenticated by rememberUpdatedState(onAuthenticated)
    val latestMessage by rememberUpdatedState(onMessage)
    val credentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) latestAuthenticated()
        else latestMessage("Verification was cancelled. No change was made.")
    }

    fun startSystemPrompt(allowedAuthenticators: Int, allowCancel: Boolean) {
        val activity = context as? FragmentActivity
        if (activity == null) {
            latestMessage("Sera could not open Android authentication.")
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    latestAuthenticated()
                }

                override fun onAuthenticationFailed() {
                    latestMessage("That didn't match. Try again.")
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) latestMessage(errString.toString())
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(allowedAuthenticators)
        if (allowCancel) info.setNegativeButtonText("Cancel")
        prompt.authenticate(info.build())
    }

    @Suppress("DEPRECATION")
    fun useDeviceCredential() {
        if (!deviceSecure) {
            latestMessage("Set up a phone screen lock in Android Settings first.")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startSystemPrompt(BiometricManager.Authenticators.DEVICE_CREDENTIAL, allowCancel = false)
            return
        }
        val intent = keyguard.createConfirmDeviceCredentialIntent(title, subtitle)
        if (intent == null) {
            latestMessage("A phone PIN, pattern, or password is not available.")
        } else {
            credentialLauncher.launch(intent)
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (biometricReady) {
            Button(
                onClick = {
                    startSystemPrompt(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG,
                        allowCancel = true
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text("Use biometrics")
            }
        }

        if (deviceSecure) {
            TextButton(onClick = { useDeviceCredential() }, modifier = Modifier.fillMaxWidth()) {
                Text(if (biometricReady) "Use phone PIN, pattern, or password" else "Continue with phone screen lock")
            }
        }

        if (!biometricReady && !deviceSecure) {
            Text(
                "Set up a phone screen lock or fingerprint in Android Settings before enabling app lock.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
