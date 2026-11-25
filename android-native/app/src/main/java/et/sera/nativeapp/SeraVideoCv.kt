package et.sera.nativeapp
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable internal fun SeraVideoCvEditor(token:String,video:SeraHubVideo,onSaved:()->Unit){
 var open by remember(video.id){mutableStateOf(false)}
 var title by remember(video.id,video.cvTitle){mutableStateOf(video.cvTitle)}
 var busy by remember{mutableStateOf(false)}
 var failed by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 TextButton(onClick={open=true;failed=false}){Text(stringResource(if(video.status=="published")R.string.sera_vh_cv_remove else R.string.sera_vh_cv_edit))}
 if(open)AlertDialog(onDismissRequest={if(!busy)open=false},title={Text(stringResource(R.string.sera_vh_video_cv))},text={
  Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
   Text(stringResource(R.string.sera_vh_cv_visibility),style=MaterialTheme.typography.bodySmall)
   if(video.status=="pending_review")OutlinedTextField(title,{title=it.take(100)},label={Text(stringResource(R.string.sera_vh_cv_title))},singleLine=true)
   else Text(stringResource(R.string.sera_vh_cv_remove_notice))
   if(failed)Text(stringResource(R.string.sera_vh_error),color=MaterialTheme.colorScheme.error)
  }
 },confirmButton={TextButton(enabled=!busy,onClick={
   busy=true;failed=false
   val value=if(video.status=="published")JSONObject.NULL else title.trim().takeIf{it.isNotBlank()}?:JSONObject.NULL
   val body=JSONObject().put("p_video",video.id).put("p_title",value)
   scope.launch{val ok=withContext(Dispatchers.IO){runCatching{videoRpc(token,"sera_video_cv_set",body)}.isSuccess}
    busy=false;if(ok){open=false;onSaved()}else failed=true}
 }){Text(stringResource(if(video.status=="published")R.string.sera_vh_remove else R.string.sera_vh_save))}},dismissButton={TextButton(enabled=!busy,onClick={open=false}){Text(stringResource(R.string.close))}})
}
