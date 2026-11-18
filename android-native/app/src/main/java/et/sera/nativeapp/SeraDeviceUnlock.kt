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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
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
    label: String,
    offerLegacyFallback: Boolean = false,
    autoStart: Boolean = false,
    premium: Boolean = false
) {
    val latestSuccess by rememberUpdatedState(onSuccess)
    var error by remember { mutableStateOf("") }
    val unavailable = stringResource(R.string.sera_unlock_unavailable)
    val tryAgain = stringResource(R.string.sera_unlock_try_again)
    val promptTitle = stringResource(R.string.sera_unlock_prompt_title)
    val promptSubtitle = stringResource(R.string.sera_unlock_prompt_subtitle)
    val cancel = stringResource(R.string.sera_unlock_cancel)
    val deviceReady = deviceCredentialsReady(activity)
    val biometricReady = strongBiometricsReady(activity)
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
                    // Never treat a canceled OS challenge as account sign-out.
                    error = errString.toString()
                }
                override fun onAuthenticationFailed() {
                    error = tryAgain
                }
            })
    }
    fun launchDeviceCredential() {
        if (!deviceReady) {
            error = unavailable
            return
        }
        if (Build.VERSION.SDK_INT >= 30) {
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(promptTitle).setSubtitle(promptSubtitle)
                .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(info)
        } else {
            @Suppress("DEPRECATION")
            val intent = (activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager)
                .createConfirmDeviceCredentialIntent(promptTitle, promptSubtitle)
            if (intent != null) launcher.launch(intent) else error = unavailable
        }
    }
    fun launchPrimary() {
        error = ""
        when (method) {
            SeraUnlockPolicy.BIOMETRIC -> {
                when {
                    Build.VERSION.SDK_INT >= 30 && deviceReady -> {
                        // Let Android own the biometric -> PIN/pattern fallback
                        // within ONE system prompt, not three Sera buttons.
                        val allowed = if (biometricReady) {
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        } else BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        val info = BiometricPrompt.PromptInfo.Builder()
                            .setTitle(promptTitle).setSubtitle(promptSubtitle)
                            .setAllowedAuthenticators(allowed)
                            .build()
                        prompt.authenticate(info)
                    }
                    biometricReady -> {
                        val info = BiometricPrompt.PromptInfo.Builder()
                            .setTitle(promptTitle).setSubtitle(promptSubtitle)
                            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                            .setNegativeButtonText(cancel).build()
                        prompt.authenticate(info)
                    }
                    deviceReady -> launchDeviceCredential()
                    else -> error = unavailable
                }
            }
            SeraUnlockPolicy.DEVICE -> launchDeviceCredential()
            else -> error = unavailable
        }
    }

    // One prompt on opening the app; recomposition must never reopen it.
    // The user can tap the illuminated ring to retry after cancellation.
    LaunchedEffect(autoStart, method, activity) {
        if (autoStart) {
            delay(260)
            launchPrimary()
        }
    }

    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (premium) 12.dp else 6.dp)
    ) {
        if (premium) {
            SeraUnlockOrb(
                method = if (method == SeraUnlockPolicy.BIOMETRIC && !biometricReady)
                    SeraUnlockPolicy.DEVICE else method,
                onClick = ::launchPrimary
            )
        } else {
            Button(
                onClick = ::launchPrimary,
                modifier = Modifier.fillMaxWidth().height(54.dp)
                    .testTag("sera_unlock_primary"),
                shape = RoundedCornerShape(16.dp)
            ) { Text(label, fontWeight = FontWeight.SemiBold) }
        }

        // Explicit fallback is secondary; the system still owns credential
        // validation, retry limits and any Android biometric lockout.
        if ((premium || offerLegacyFallback) &&
            method == SeraUnlockPolicy.BIOMETRIC && deviceReady &&
            (premium || Build.VERSION.SDK_INT < 30)) {
            if (premium) {
                OutlinedButton(
                    onClick = ::launchDeviceCredential,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("sera_unlock_device_fallback"),
                    shape = RoundedCornerShape(32.dp),
                    border = BorderStroke(1.dp, seraUnlockWhite.copy(alpha = 0.36f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = seraUnlockWhite,
                        containerColor = seraUnlockWhite.copy(alpha = 0.065f)
                    )
                ) {
                    Text(
                        stringResource(R.string.sera_unlock_device_short),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                TextButton(
                    onClick = ::launchDeviceCredential,
                    modifier = Modifier.testTag("sera_unlock_legacy_fallback")
                ) {
                    Text(stringResource(R.string.sera_unlock_device_short))
                }
            }
        }
        if (error.isNotBlank()) {
            Text(
                error,
                color = if (premium) Color(0xFFFFC1C3) else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * One-action privacy gate: brand + brief context + a single primary action.
 * Recovery is contextual, not a competing full-size unlock button.
 */
@Composable
internal fun SeraUnlockEntryLayout(
    onHelp: () -> Unit,
    method: String = SeraUnlockPolicy.BIOMETRIC,
    unlockAction: @Composable () -> Unit
) {
    // Full-screen opaque privacy gate: nothing from a cached chat can show
    // through while Android is awaiting user verification.
    Surface(
        Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) { },
        color = Color(0xFF062535)
    ) {
        Box(Modifier.fillMaxSize()) {
            SeraUnlockBackdrop()
            BoxWithConstraints(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                val compact = maxHeight < 680.dp
                Column(
                    Modifier.fillMaxSize().padding(
                        horizontal = if (compact) 24.dp else 30.dp,
                        vertical = if (compact) 18.dp else 28.dp
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 9.dp)
                    ) {
                        SeraOfficialMark(if (compact) 65.dp else 83.dp, description = "Sera")
                        Text(
                            "Sera", color = seraUnlockWhite,
                            fontSize = if (compact) 32.sp else 39.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.sera_unlock_tagline),
                            color = seraUnlockMuted,
                            fontSize = if (compact) 12.sp else 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 15.dp)
                    ) {
                        Text(
                            stringResource(R.string.sera_unlock_hero_title),
                            color = seraUnlockWhite,
                            fontSize = if (compact) 26.sp else 31.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("sera_unlock_heading")
                        )
                        Text(
                            stringResource(
                                if (method == SeraUnlockPolicy.BIOMETRIC)
                                    R.string.sera_unlock_hero_biometric
                                else R.string.sera_unlock_hero_device
                            ),
                            color = seraUnlockMuted,
                            fontSize = if (compact) 13.sp else 15.sp,
                            lineHeight = if (compact) 19.sp else 22.sp,
                            textAlign = TextAlign.Center
                        )
                        Box(
                            Modifier.widthIn(max = 330.dp).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) { unlockAction() }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            Modifier.widthIn(max = 300.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            HorizontalDivider(
                                Modifier.weight(1f),
                                color = seraUnlockMuted.copy(alpha = 0.28f)
                            )
                            Text(
                                stringResource(R.string.sera_unlock_or),
                                color = seraUnlockMuted,
                                fontSize = 12.sp
                            )
                            HorizontalDivider(
                                Modifier.weight(1f),
                                color = seraUnlockMuted.copy(alpha = 0.28f)
                            )
                        }
                        TextButton(
                            onClick = onHelp,
                            modifier = Modifier.testTag("sera_unlock_help"),
                            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF42E9E6))
                        ) {
                            Text(
                                stringResource(R.string.sera_unlock_signin_short),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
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
    var recoveryOpen by remember { mutableStateOf(false) }
    // Match the real Android system bars to the dark native security screen;
    // restore the normal light/dark app configuration after a verified unlock.
    DisposableEffect(activity) {
        val window = activity.window
        val previousStatusColor = window.statusBarColor
        val previousNavigationColor = window.navigationBarColor
        val systemBars = WindowInsetsControllerCompat(window, window.decorView)
        val previousStatusIcons = systemBars.isAppearanceLightStatusBars
        val previousNavigationIcons = systemBars.isAppearanceLightNavigationBars
        window.statusBarColor = android.graphics.Color.rgb(5, 34, 48)
        window.navigationBarColor = android.graphics.Color.rgb(6, 27, 46)
        systemBars.isAppearanceLightStatusBars = false
        systemBars.isAppearanceLightNavigationBars = false
        onDispose {
            window.statusBarColor = previousStatusColor
            window.navigationBarColor = previousNavigationColor
            systemBars.isAppearanceLightStatusBars = previousStatusIcons
            systemBars.isAppearanceLightNavigationBars = previousNavigationIcons
        }
    }
    SeraUnlockEntryLayout(
        onHelp = { recoveryOpen = true },
        method = method
    ) {
        SeraUnlockChallenge(
            method = method,
            activity = activity,
            onSuccess = onUnlocked,
            label = stringResource(R.string.sera_unlock_primary),
            autoStart = true,
            premium = true
        )
    }
    if (recoveryOpen) {
        AlertDialog(
            onDismissRequest = { recoveryOpen = false },
            title = { Text(stringResource(R.string.sera_unlock_recovery_title)) },
            text = { Text(stringResource(R.string.sera_unlock_recovery_description)) },
            confirmButton = {
                TextButton(onClick = {
                    recoveryOpen = false
                    onAccountSignIn()
                }) { Text(stringResource(R.string.sera_unlock_signin)) }
            },
            dismissButton = {
                TextButton(onClick = { recoveryOpen = false }) {
                    Text(stringResource(R.string.sera_unlock_cancel))
                }
            }
        )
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
