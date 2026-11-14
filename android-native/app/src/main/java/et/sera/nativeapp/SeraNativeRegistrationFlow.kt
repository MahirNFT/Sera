package et.sera.nativeapp


import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val authTeal = Color(0xFF087E83)
private val authInk = Color(0xFF15383D)
private val authGray = Color(0xFF64787B)
private val nativeLocales = listOf(
    "en" to "English",
    "am" to "አማርኛ",
    "om" to "Afaan Oromoo"
)

/**
 * All registration fields and requests remain in Android.
 * External confirmation is controlled by Supabase Auth's configured email template;
 * never suggest a message was delivered just because the request was accepted.
 */
@Composable
fun SeraNativeRegistrationFlow(
    onBack: () -> Unit,
    onSignIn: (String) -> Unit,
    onAuthenticated: (String, String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var journey by remember { mutableStateOf("candidate") }
    var locale by remember { mutableStateOf(SeraLocalePreferences.current(context)) }
    var termsAccepted by remember { mutableStateOf(false) }
    var emailPending by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<Int?>(null) }
    var resendMessage by remember { mutableStateOf("") }
    var resendBusy by remember { mutableStateOf(false) }
    var lastResendAt by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()

    BackHandler { if (emailPending) emailPending = false else onBack() }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TextButton(onClick = { if (emailPending) emailPending = false else onBack() },
            contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.auth_back), color = authTeal) }
        if (emailPending) {
            Surface(color = Color(0xFF163D40), shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.auth_one_step), fontSize = 10.sp, letterSpacing = 1.5.sp,
                        color = Color(0xFF91E8D9), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.auth_future), fontSize = 23.sp,
                        fontWeight = FontWeight.Bold, color = Color.White)
                    Text(stringResource(R.string.auth_verify_identity),
                        fontSize = 13.sp, color = Color(0xFFCAE4E0))
                }
            }
            Text(stringResource(R.string.auth_check_inbox), fontSize = 31.sp, fontWeight = FontWeight.Bold, color = authInk)
            Text(stringResource(R.string.auth_request_received), color = authGray)
            Text(email.trim(), fontWeight = FontWeight.SemiBold, color = authInk)
            Surface(
                color = Color(0xFFE2F6F0),
                shape = RoundedCornerShape(19.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("✓   "+stringResource(R.string.auth_registered), color = authTeal, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.auth_verify_instructions),
                        color = authInk,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(stringResource(R.string.auth_delivery_notice),
                        color = authGray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (resendMessage.isNotEmpty()) {
                Text(resendMessage, color = if (resendMessage.startsWith("Too many") || resendMessage.startsWith("Connection")) MaterialTheme.colorScheme.error else authTeal)
            }
            OutlinedButton(
                onClick = {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastResendAt < 60_000L && lastResendAt != 0L) {
                        resendMessage = context.seraString(R.string.auth_resend_recent)
                    } else {
                        resendBusy = true
                        resendMessage = ""
                        scope.launch {
                            val response = withContext(Dispatchers.IO) { resendSeraConfirmation(email) }
                            resendMessage = response.message
                            if (response.success) lastResendAt = android.os.SystemClock.elapsedRealtime()
                            resendBusy = false
                        }
                    }
                },
                enabled = !resendBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                border = BorderStroke(1.dp, authTeal)
            ) {
                if (resendBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.auth_resend), color = authTeal)
            }
            Button(
                onClick = { onSignIn(email.trim()) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = authTeal),
                shape = RoundedCornerShape(16.dp)
            ) { Text(stringResource(R.string.auth_verified_signin)) }
        } else {
            Surface(color = Color(0xFF163D40), shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(stringResource(R.string.auth_join), fontSize = 10.sp, letterSpacing = 1.4.sp,
                        color = Color(0xFF9AE8DB), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.auth_build_profile), fontSize = 27.sp,
                        lineHeight = 33.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(stringResource(R.string.auth_together),
                        fontSize = 13.sp, color = Color(0xFFD1E8E4))
                }
            }
            Text(stringResource(R.string.create_account), fontSize = 25.sp, color = authInk,
                fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.auth_essentials),
                color = authGray, fontSize = 13.sp)
            OutlinedTextField(
                value = name, onValueChange = { if (it.length <= 100) name = it },
                label = { Text(stringResource(R.string.auth_full_name)) }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), textStyle = seraInputTextStyle()
            )
            OutlinedTextField(
                value = email, onValueChange = { if (it.length <= 254) email = it },
                label = { Text(stringResource(R.string.email_address)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), textStyle = seraInputTextStyle()
            )
            OutlinedTextField(
                value = password, onValueChange = { if (it.length <= 128) password = it },
                label = { Text(stringResource(R.string.password)) },
                supportingText = { Text(stringResource(R.string.auth_password_hint)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true, modifier = Modifier.fillMaxWidth(), textStyle = seraInputTextStyle(), shape = SeraInputShape
            )
            OutlinedTextField(
                value = confirm, onValueChange = { if (it.length <= 128) confirm = it },
                label = { Text(stringResource(R.string.auth_confirm_password)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true, modifier = Modifier.fillMaxWidth(), textStyle = seraInputTextStyle(), shape = SeraInputShape
            )
            Text(stringResource(R.string.auth_professional_path), color = authGray, fontSize = 11.sp,
                letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.auth_how_use), color = authInk, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = journey == "candidate",
                    onClick = { journey = "candidate" },
                    label = { Text(stringResource(R.string.auth_professional)) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = journey == "employer",
                    onClick = { journey = "employer" },
                    label = { Text(stringResource(R.string.auth_employer)) },
                    modifier = Modifier.weight(1f)
                )
            }
            Text(stringResource(R.string.auth_preferred_language), color = authInk, fontWeight = FontWeight.SemiBold)
            var languageMenu by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { languageMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(16.dp)) {
                    Text(nativeLocales.first { it.first == locale }.second + "  ▾", color = authInk)
                }
                DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                    nativeLocales.forEach { (code, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = { locale = code; languageMenu = false }
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = termsAccepted, onCheckedChange = { termsAccepted = it })
                Text(stringResource(R.string.auth_terms_agree),
                    style = MaterialTheme.typography.bodySmall, color = authInk)
            }
            validationError?.let { Text(stringResource(it),color=MaterialTheme.colorScheme.error) }
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            Button(
                onClick = {
                    error = ""
                    validationError = when {
                        name.trim().length !in 2..100 -> R.string.auth_error_name
                        email.trim().length < 5 || !email.contains("@") -> R.string.auth_error_email
                        password.length !in 12..128 -> R.string.auth_error_password
                        password != confirm -> R.string.auth_error_confirm
                        !termsAccepted -> R.string.auth_error_terms
                        else -> null
                    }
                    if (validationError == null && !busy) {
                        busy = true
                        scope.launch {
                            val response = withContext(Dispatchers.IO) {
                                registerSeraAccount(name, email, password, locale, journey)
                            }
                            busy = false
                            if (!response.success) error = response.message
                            else {
                                password = ""
                                confirm = ""
                                val token = response.accessToken
                                val refresh = response.refreshToken
                                if (token != null && refresh != null) onAuthenticated(token, refresh)
                                else emailPending = true
                            }
                        }
                    }
                },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = authTeal),
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(21.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.auth_creating))
                } else Text(stringResource(R.string.create_account), fontWeight = FontWeight.Bold)
            }
            Text(stringResource(R.string.auth_secure_account),
                style = MaterialTheme.typography.bodySmall,
                color = authGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(onClick = { onSignIn(email.trim()) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.auth_already), color = authTeal)
            }
        }
    }
}
