package et.sera.nativeapp
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
@Composable internal fun SeraAdaptiveSettings(){
    val context=LocalContext.current.applicationContext
    val policy by SeraAdaptiveRuntime.policy.collectAsState()
    val prefs by SeraAdaptiveRuntime.preferences.collectAsState()
    var expanded by remember{mutableStateOf(false)}
    Column(Modifier.fillMaxWidth()){
        TextButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){
            Text(stringResource(R.string.sera_adaptive_title)+" · "+stringResource(when(policy.tier){
                SeraDeviceTier.ESSENTIAL->R.string.sera_adaptive_essential
                SeraDeviceTier.BALANCED->R.string.sera_adaptive_balanced
                SeraDeviceTier.PERFORMANCE->R.string.sera_adaptive_performance
            }))
        }
        if(expanded){
            Text(stringResource(if(policy.constrained)R.string.sera_adaptive_constrained else R.string.sera_adaptive_auto),style=MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(stringResource(R.string.sera_adaptive_data),Modifier.weight(1f));Switch(checked=prefs.dataSaver,onCheckedChange={SeraAdaptiveRuntime.update(context,prefs.copy(dataSaver=it))})
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(stringResource(R.string.sera_adaptive_media),Modifier.weight(1f));Switch(checked=prefs.adaptiveMedia,onCheckedChange={SeraAdaptiveRuntime.update(context,prefs.copy(adaptiveMedia=it))})
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(stringResource(R.string.sera_adaptive_motion),Modifier.weight(1f));Switch(checked=prefs.reduceMotion,onCheckedChange={SeraAdaptiveRuntime.update(context,prefs.copy(reduceMotion=it))})
            }
        }
    }
}
