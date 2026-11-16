package et.sera.nativeapp

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Sera's optional *local privacy screen*. Supabase Auth remains authoritative.
 * Never mint or refresh a backend session merely because this screen was unlocked.
 * PIN/pattern matching is delegated to Android's credential UI and lockout policy.
 */
internal object SeraUnlockPolicy {
    const val OFF = "off"
    const val BIOMETRIC = "biometric"
    const val DEVICE = "device"

    // Explicitly allowlisted preferences. Invalid/future values fail safe
    // to immediate locking instead of unexpectedly disabling app privacy.
    const val IMMEDIATE = 0L
    const val THIRTY_SECONDS = 30_000L
    const val ONE_MINUTE = 60_000L
    const val FIVE_MINUTES = 300_000L

    fun normalizeDelay(value: Long): Long =
        if (value in setOf(IMMEDIATE, THIRTY_SECONDS, ONE_MINUTE, FIVE_MINUTES)) value else IMMEDIATE

    fun shouldLockAfterBackground(backgroundAt: Long, now: Long, delay: Long): Boolean {
        if (backgroundAt <= 0L) return false
        // Elapsed realtime can reset after device reboot; never interpret
        // a negative elapsed duration as permission to bypass the lock.
        return now < backgroundAt || now - backgroundAt >= normalizeDelay(delay)
    }

    fun normalize(value: String?): String = when (value) {
        null, OFF -> OFF // Fresh install, or explicitly opted out of app locking.
        BIOMETRIC, DEVICE -> value
        else -> DEVICE // Unknown stored method must never silently disable the lock.
    }

    fun belongsToUser(configuredOwner: String?, authenticatedUser: String): Boolean =
        authenticatedUser.isNotBlank() && authenticatedUser == configuredOwner

    fun needsLocalUnlock(method: String?, owner: String?, authenticatedUser: String): Boolean =
        normalize(method) != OFF && belongsToUser(owner, authenticatedUser)
}

/**
 * Only opt-in and account binding are stored, never biometric data, PINs,
 * patterns, password hashes, passkeys, or unlock attempt counters.
 */
internal class SeraDeviceUnlockStore(context: Context) {
    private val preferences = EncryptedSharedPreferences.create(
        context.applicationContext,
        "sera_device_unlock_v1",
        MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun mode(): String = SeraUnlockPolicy.normalize(preferences.getString("mode", null))
    fun owner(): String? = preferences.getString("owner", null)

    fun lockDelayMs(): Long =
        SeraUnlockPolicy.normalizeDelay(preferences.getLong("lock_delay_ms", 0L))

    fun setLockDelayMs(value: Long) {
        require(SeraUnlockPolicy.normalizeDelay(value) == value)
        require(mode() != SeraUnlockPolicy.OFF)
        preferences.edit().putLong("lock_delay_ms", value).commit()
    }

    fun enable(ownerId: String, mode: String) {
        require(ownerId.isNotBlank())
        require(mode == SeraUnlockPolicy.BIOMETRIC || mode == SeraUnlockPolicy.DEVICE)
        preferences.edit().putString("owner", ownerId).putString("mode", mode).commit()
    }

    fun clear() {
        preferences.edit().clear().commit()
    }
}

private fun deviceCredentialsReady(context: Context): Boolean =
    (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

private fun strongBiometricsReady(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG
    ) == BiometricManager.BIOMETRIC_SUCCESS

/**
 * Native challenge. Android 11+ supports credential-only BiometricPrompt;
 * API 26–29 use the platform confirmation Activity because the authenticator
 * combinations are not uniformly supported on those releases.
 */
@Composable
private fun SeraUnlockChallenge(
    method: String,
    activity: AppCompatActivity,
    onSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    label: String
) {
    val latestSuccess by rememberUpdatedState(onSuccess)
    val context = activity
    var error by remember { mutableStateOf("") }
    val unavailable = stringResource(R.string.sera_unlock_unavailable)
    val tryAgain = stringResource(R.string.sera_unlock_try_again)
    val promptTitle = stringResource(R.string.sera_unlock_prompt_title)
    val promptSubtitle = stringResource(R.string.sera_unlock_prompt_subtitle)
    val cancel = stringResource(R.string.sera_unlock_cancel)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            error = ""
            latestSuccess()
        } else {
            error = tryAgain
        }
    }
    val prompt = remember(activity) {
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    error = ""
                    latestSuccess()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    // Cancellation is not a session failure and must never sign the user out.
                    error = errString.toString()
                }
                override fun onAuthenticationFailed() {
                    error = tryAgain
                }
            })
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            onClick = {
                error = ""
                when (method) {
                    SeraUnlockPolicy.BIOMETRIC -> {
                        if (!strongBiometricsReady(context)) {
                            error = unavailable
                        } else {
                            val info = BiometricPrompt.PromptInfo.Builder()
                                .setTitle(promptTitle).setSubtitle(promptSubtitle)
                                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                                .setNegativeButtonText(cancel).build()
                            prompt.authenticate(info)
                        }
                    }
                    SeraUnlockPolicy.DEVICE -> {
                        if (!deviceCredentialsReady(context)) {
                            error = unavailable
                        } else if (Build.VERSION.SDK_INT >= 30) {
                            val info = BiometricPrompt.PromptInfo.Builder()
                                .setTitle(promptTitle).setSubtitle(promptSubtitle)
                                .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                                .build()
                            prompt.authenticate(info)
                        } else {
                            @Suppress("DEPRECATION")
                            val intent = (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager)
                                .createConfirmDeviceCredentialIntent(promptTitle, promptSubtitle)
                            if (intent != null) launcher.launch(intent) else error = unavailable
                        }
                    }
                    else -> error = unavailable
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(16.dp)
        ) { Text(label, fontWeight = FontWeight.SemiBold) }
        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun SeraDeviceUnlockScreen(
    activity: AppCompatActivity,
    method: String,
    onUnlocked: () -> Unit,
    onAccountSignIn: () -> Unit
) {
    // An opaque clickable surface prevents touch-through to the live workspace.
    Surface(
        Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) { },
        color = MaterialTheme.colorScheme.background
    ) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                SeraOfficialMark(68.dp)
                Text(stringResource(R.string.sera_unlock_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center)
                Text(stringResource(R.string.sera_unlock_description),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                SeraUnlockChallenge(
                    method = method, activity = activity, onSuccess = onUnlocked,
                    label = if (method == SeraUnlockPolicy.BIOMETRIC)
                        stringResource(R.string.sera_unlock_biometric)
                    else stringResource(R.string.sera_unlock_device)
                )
                if (method == SeraUnlockPolicy.BIOMETRIC && deviceCredentialsReady(activity)) {
                    SeraUnlockChallenge(
                        method = SeraUnlockPolicy.DEVICE, activity = activity,
                        onSuccess = onUnlocked,
                        label = stringResource(R.string.sera_unlock_device)
                    )
                }
                TextButton(onClick = onAccountSignIn) {
                    Text(stringResource(R.string.sera_unlock_signin))
                }
            }
        }
    }
}

/**
 * Only an authenticated account owner can enable app unlock. Every change
 * requires successful verification by the operating system first.
 */
@Composable
internal fun SeraDeviceSecuritySettings(
    activity: AppCompatActivity,
    userId: String,
    store: SeraDeviceUnlockStore,
    currentMode: String,
    currentDelayMs: Long,
    onChanged: (String) -> Unit,
    onDelayChanged: (Long) -> Unit,
    onLockNow: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var pendingMode by remember { mutableStateOf<String?>(null) }
    var pendingDelayMs by remember { mutableStateOf<Long?>(null) }
    val biometric = strongBiometricsReady(activity)
    val device = deviceCredentialsReady(activity)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                TextButton(onClick = { expanded = !expanded },
                    modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.sera_unlock_settings),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Start,
                        fontWeight = FontWeight.Bold)
                    Text(if (expanded) "−" else "+")
                }
                Text(
                    when (currentMode) {
                        SeraUnlockPolicy.BIOMETRIC -> stringResource(R.string.sera_unlock_biometric)
                        SeraUnlockPolicy.DEVICE -> stringResource(R.string.sera_unlock_device)
                        else -> stringResource(R.string.sera_unlock_off)
                    },
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium
                )
                if (expanded) {
                    Text(stringResource(R.string.sera_unlock_settings_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (userId.isBlank()) {
                        Text(stringResource(R.string.sera_unlock_unavailable))
                    } else {
                        if (biometric) {
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = currentMode != SeraUnlockPolicy.BIOMETRIC,
                                onClick = { pendingMode = SeraUnlockPolicy.BIOMETRIC }
                            ) { Text(stringResource(R.string.sera_unlock_choose_biometric)) }
                        }
                        if (device) {
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = currentMode != SeraUnlockPolicy.DEVICE,
                                onClick = { pendingMode = SeraUnlockPolicy.DEVICE }
                            ) { Text(stringResource(R.string.sera_unlock_choose_device)) }
                        }
                        if (currentMode != SeraUnlockPolicy.OFF) {
                            Text(stringResource(R.string.sera_unlock_delay_title),
                                style = MaterialTheme.typography.titleSmall)
                            val delayOptions = listOf(
                                SeraUnlockPolicy.IMMEDIATE to stringResource(R.string.sera_unlock_delay_now),
                                SeraUnlockPolicy.THIRTY_SECONDS to stringResource(R.string.sera_unlock_delay_30),
                                SeraUnlockPolicy.ONE_MINUTE to stringResource(R.string.sera_unlock_delay_60),
                                SeraUnlockPolicy.FIVE_MINUTES to stringResource(R.string.sera_unlock_delay_300)
                            )
                            delayOptions.chunked(2).forEach { pair ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { (delay, name) ->
                                        FilterChip(
                                            selected = currentDelayMs == delay,
                                            onClick = { if (currentDelayMs != delay) pendingDelayMs = delay },
                                            label = { Text(name) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                            TextButton(onClick = { pendingMode = SeraUnlockPolicy.OFF }) {
                                Text(stringResource(R.string.sera_unlock_disable))
                            }
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = onLockNow
                            ) { Text(stringResource(R.string.sera_unlock_now)) }
                        }
                        if (!biometric && !device) {
                            Text(stringResource(R.string.sera_unlock_setup_device),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    pendingDelayMs?.let { delay ->
        AlertDialog(
            onDismissRequest = { pendingDelayMs = null },
            title = { Text(stringResource(R.string.sera_unlock_verify_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.sera_unlock_verify_description))
                    SeraUnlockChallenge(
                        method = currentMode,
                        activity = activity,
                        onSuccess = {
                            store.setLockDelayMs(delay)
                            onDelayChanged(delay)
                            pendingDelayMs = null
                        },
                        label = stringResource(R.string.sera_unlock_verify_button)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingDelayMs = null }) {
                    Text(stringResource(R.string.sera_unlock_cancel))
                }
            }
        )
    }
    pendingMode?.let { next ->
        AlertDialog(
            onDismissRequest = { pendingMode = null },
            title = { Text(stringResource(R.string.sera_unlock_verify_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.sera_unlock_verify_description))
                    SeraUnlockChallenge(
                        method = if (next == SeraUnlockPolicy.OFF) currentMode else next,
                        activity = activity,
                        onSuccess = {
                            if (next == SeraUnlockPolicy.OFF) store.clear()
                            else store.enable(userId, next)
                            onChanged(next)
                            pendingMode = null
                        },
                        label = stringResource(R.string.sera_unlock_verify_button)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingMode = null }) {
                    Text(stringResource(R.string.sera_unlock_cancel))
                }
            }
        )
    }
}
