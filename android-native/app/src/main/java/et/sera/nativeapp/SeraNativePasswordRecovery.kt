package et.sera.nativeapp


import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class RecoveryMessage(val resource:Int,val httpCode:Int?=null)
private fun requestNativePasswordReset(email: String): RecoveryMessage {
    var connection: HttpURLConnection? = null
    return try {
        connection = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') + "/auth/v1/recover")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12000
            readTimeout = 16000
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Content-Type", "application/json")
        }
        connection.outputStream.use {
            it.write(JSONObject().put("email", email.trim()).toString().toByteArray())
        }
        if (connection.responseCode in 200..299)
            RecoveryMessage(R.string.auth_recovery_requested)
        else if (connection.responseCode == 429)
            RecoveryMessage(R.string.auth_recovery_rate)
        else RecoveryMessage(R.string.auth_recovery_failed,connection.responseCode)
    } catch (_: Exception) { RecoveryMessage(R.string.auth_recovery_connection) }
    finally { connection?.disconnect() }
}

@Composable
internal fun SeraNativePasswordRecovery(onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<RecoveryMessage?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.auth_back_signin)) }
        Text(stringResource(R.string.auth_recover), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.auth_recover_hint),
            style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = email, onValueChange = { email = it.take(254) },
            label = { Text(stringResource(R.string.email_address)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true, modifier = Modifier.fillMaxWidth(), textStyle = seraInputTextStyle(), shape = SeraInputShape
        )
        Button(
            onClick = {
                busy = true
                message = null
                scope.launch {
                    message = withContext(Dispatchers.IO) { requestNativePasswordReset(email) }
                    busy = false
                }
            },
            enabled = !busy && email.contains("@") && email.substringAfter("@").contains("."),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) { Text(stringResource(if(busy)R.string.auth_requesting else R.string.auth_send_recovery)) }
        message?.let { result -> Text(if(result.httpCode==null)stringResource(result.resource) else stringResource(result.resource,result.httpCode), style=MaterialTheme.typography.bodyMedium) }
        Text(stringResource(R.string.auth_recovery_browser),
            style = MaterialTheme.typography.bodySmall)
    }
}
