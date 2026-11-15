package et.sera.nativeapp

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun SeraControlCenter(
    modifier: Modifier, user: String, token: String, onClear: () -> Unit,
    onProfile: () -> Unit, onLanguage: () -> Unit,
    updateStatus: String, updateVersion: String?, updateProgress: Int?,
    updateNotice: String, updateChecking: Boolean, updateCanInstall: Boolean,
    updatePermission: Boolean, onCheckUpdates: () -> Unit, onInstallUpdate: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var section by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    val title = stringResource(R.string.settings)
    val language = stringResource(R.string.language)
    val updates = stringResource(R.string.app_updates)
    val entries = listOf(
        Triple("account", stringResource(R.string.sera_settings_account), Icons.Outlined.AccountCircle),
        Triple("storage", stringResource(R.string.sera_settings_storage), Icons.Outlined.Dashboard),
        Triple("language", language, Icons.Outlined.Language),
        Triple("device", stringResource(R.string.sera_settings_device), Icons.Outlined.Settings),
        Triple("updates", updates, Icons.Outlined.SystemUpdate)
    )
    BackHandler(section.isNotEmpty()) { section = "" }
    Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (section.isNotEmpty()) IconButton(onClick = { section = "" }) {
                Icon(Icons.Outlined.ArrowBack, stringResource(R.string.close))
            }
            Text(if (section.isEmpty()) title else entries.firstOrNull { it.first == section }?.second ?: title,
                style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
        }
        when (section) {
            "" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.sera_settings_tagline), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text(stringResource(R.string.sera_settings_search)) }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp))
                val visible = entries.filter { it.second.contains(query.trim(), ignoreCase = true) }
                visible.forEach { (key, label, icon) ->
                    Surface(shape = RoundedCornerShape(18.dp), color = colors.surfaceVariant.copy(alpha = .42f)) {
                        Row(Modifier.fillMaxWidth().clickable { if (key == "language") onLanguage() else section = key }
                            .heightIn(min = 64.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(shape = RoundedCornerShape(12.dp), color = colors.primaryContainer) {
                                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                                    Icon(icon, null, tint = colors.onPrimaryContainer)
                                }
                            }
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant)
                        }
                    }
                }
                if (visible.isEmpty()) Text(stringResource(R.string.sera_settings_empty), color = colors.onSurfaceVariant)
                Text("Sera · v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            "account" -> SeraContentSettings(token, Modifier.weight(1f), onProfile)
            "storage" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SeraCacheSettings(user, onClear)
            }
            "device" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.sera_settings_permissions), color = colors.onSurfaceVariant)
                Button(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sera_settings_open)) }
            }
            "updates" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SeraDrawerUpdateCard(updateStatus, updateVersion, updateProgress, updateNotice, updateChecking,
                    updateCanInstall, updatePermission, onCheckUpdates, onInstallUpdate)
            }
        }
    }
}
