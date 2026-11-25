package et.sera.nativeapp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private data class VideoPlaylist(val id:String,val name:String,val count:Int)
private fun playlists(token:String):List<VideoPlaylist>{
 val list=JSONArray(videoRpc(token,"sera_video_playlist_list",JSONObject()))
 return (0 until list.length()).map{list.getJSONObject(it).let{j->VideoPlaylist(j.getString("id"),j.getString("name"),j.optInt("item_count"))}}
}
internal fun playlistSet(token:String,list:String,video:String,add:Boolean){
 videoRpc(token,"sera_video_playlist_set",JSONObject().put("p_playlist",list).put("p_video",video).put("p_add",add))
}
@Composable internal fun SeraPlaylistPanel(token:String,selected:String?,onChoose:(String?)->Unit,onChanged:()->Unit){
 val scope=rememberCoroutineScope()
 var rows by remember(token){mutableStateOf<List<VideoPlaylist>>(emptyList())}
 var name by remember{mutableStateOf("")}
 var busy by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf(false)}
 fun update(method:String?=null,args:JSONObject=JSONObject()){
  if(busy)return;busy=true;error=false
  scope.launch{
   val result=withContext(Dispatchers.IO){runCatching{if(method!=null)videoRpc(token,method,args);playlists(token)}}
   result.onSuccess{rows=it;if(method=="sera_video_playlist_create")name="";if(method!=null)onChanged()}.onFailure{error=true};busy=false
  }
 }
 LaunchedEffect(token){update()}
 Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
  OutlinedTextField(name,{name=it.take(80)},label={Text(stringResource(R.string.sera_vh_playlist_name))},singleLine=true,modifier=Modifier.fillMaxWidth())
  Button(enabled=!busy&&name.isNotBlank(),onClick={update("sera_video_playlist_create",JSONObject().put("p_name",name.trim()))}){Text(stringResource(R.string.sera_vh_playlist_create))}
  if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
  if(error){Text(stringResource(R.string.sera_vh_error));TextButton(onClick={update()}){Text(stringResource(R.string.retry))}}
  rows.forEach{list->
   Row{
    FilterChip(selected=selected==list.id,onClick={onChoose(list.id)},label={Text(list.name+" · "+list.count)})
    TextButton(enabled=!busy,onClick={if(selected==list.id)onChoose(null);update("sera_video_playlist_delete",JSONObject().put("p_playlist",list.id))}){Text(stringResource(R.string.sera_vh_remove))}
   }
  }
 }
}
@Composable internal fun SeraPlaylistAddButton(token:String,video:String,onChanged:()->Unit){
 var open by remember{mutableStateOf(false)}
 var rows by remember{mutableStateOf<List<VideoPlaylist>>(emptyList())}
 var busy by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 TextButton(onClick={open=true;busy=true;error=false;scope.launch{
  val result=withContext(Dispatchers.IO){runCatching{playlists(token)}}
  result.onSuccess{rows=it}.onFailure{error=true};busy=false
 }}){Text(stringResource(R.string.sera_vh_playlist_add))}
 if(open)AlertDialog(onDismissRequest={open=false},title={Text(stringResource(R.string.sera_vh_playlists))},text={
  Column{
   if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
   if(error)Text(stringResource(R.string.sera_vh_error))
   if(rows.isEmpty()&&!busy&&!error)Text(stringResource(R.string.sera_vh_playlist_empty))
   LazyColumn(Modifier.heightIn(max=240.dp)){
    items(rows,key={it.id}){list->TextButton(enabled=!busy,onClick={busy=true;scope.launch{
     val ok=withContext(Dispatchers.IO){runCatching{playlistSet(token,list.id,video,true)}.isSuccess}
     busy=false;if(ok){open=false;onChanged()}else error=true
    }}){Text(list.name)}}
   }
  }
 },confirmButton={TextButton(onClick={open=false}){Text(stringResource(R.string.close))}})
}
