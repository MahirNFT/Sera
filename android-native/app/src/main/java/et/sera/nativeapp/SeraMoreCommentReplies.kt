package et.sera.nativeapp
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class PagedReply(val media:ApprovedMedia,val kind:String)
@Composable internal fun SeraMoreCommentReplies(token:String,postId:String?=null,videoId:String?=null,parentId:String,initialOffset:Int=50,mediaRoot:Boolean=false){
 val scope=rememberCoroutineScope()
 var rows by remember(token,postId,videoId,parentId){mutableStateOf<List<PagedReply>>(emptyList())}
 var offset by remember(token,postId,videoId,parentId){mutableIntStateOf(initialOffset)}
 var more by remember(token,postId,videoId,parentId){mutableStateOf(true)}
 var busy by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf(false)}
 var confirm by remember{mutableStateOf<ApprovedMedia?>(null)}
 var text by remember(token,parentId){mutableStateOf("")}
 fun load(reset:Boolean=false){
  if(busy)return;busy=true;error=false
  scope.launch{
   val result=withContext(Dispatchers.IO){runCatching{
    val a=unifiedCommentRows(token,postId,videoId,parentId,if(reset)0 else offset,21)
    (0 until a.length()).map{i->a.getJSONObject(i).let{j->val k=j.getString("kind");PagedReply(ApprovedMedia(j.getString("id"),j.getString("body"),k,j.optBoolean("mine"),true),k)}}
   }}
   result.onSuccess{val page=it.take(20);rows=((if(reset)emptyList() else rows)+page).distinctBy{v->v.media.id};offset=(if(reset)0 else offset)+page.size;more=it.size>20&&offset<=1000}.onFailure{error=true}
   busy=false
  }
 }
 fun act(item:ApprovedMedia){if(busy)return;busy=true;scope.launch{val ok=withContext(Dispatchers.IO){runCatching{approvedAction(token,item.id,item.mine)}.getOrDefault(false)};busy=false;error=!ok;if(ok&&item.mine)rows=rows.filter{it.media.id!=item.id}}}
 Column(Modifier.padding(start=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
  rows.asReversed().forEach{row->key(row.media.id){
   Text(stringResource(if(row.media.mine)R.string.sera_vh_you else R.string.sera_vh_member),style=MaterialTheme.typography.labelMedium)
   if(row.media.body.isNotBlank())Text(row.media.body)
   if(mediaRoot&&row.kind=="text")TextButton(enabled=!busy,onClick={if(row.media.mine)confirm=row.media else{busy=true;scope.launch{val ok=withContext(Dispatchers.IO){runCatching{videoRpc(token,"sera_media_text_reply_report",JSONObject().put("p_reply",row.media.id))}.isSuccess};busy=false;error=!ok}}}){Text(stringResource(if(row.media.mine)R.string.sera_vh_remove else R.string.sera_vh_report))}
   if(row.kind!="text"){
    ApprovedImage(token,row.media)
    TextButton(enabled=!busy,onClick={if(row.media.mine)confirm=row.media else act(row.media)}){Text(stringResource(if(row.media.mine)R.string.sera_vh_remove else R.string.sera_vh_report))}
   }
  }}
  if(more)TextButton(enabled=!busy,onClick={load()}){Text(stringResource(R.string.sera_cm_older_replies))}
  if(error)Text(stringResource(R.string.sera_vh_error))
  if(mediaRoot){
   OutlinedTextField(text,{text=it.take(1000)},label={Text(stringResource(R.string.sera_vh_reply))},maxLines=3,modifier=Modifier.fillMaxWidth())
   TextButton(enabled=!busy&&text.isNotBlank(),onClick={
    busy=true;error=false;val body=text.trim()
    scope.launch{val ok=withContext(Dispatchers.IO){runCatching{videoRpc(token,"sera_media_text_reply_add",JSONObject().put("p_post",postId?:JSONObject.NULL).put("p_video",videoId?:JSONObject.NULL).put("p_parent",parentId).put("p_body",body))}.isSuccess};busy=false;if(ok){text="";load(true)}else error=true}
   }){Text(stringResource(R.string.sera_vh_comment_send))}
   SeraCommentMediaComposer(token,postId=postId,videoId=videoId,parentId=parentId)
  }
 }
 confirm?.let{item->AlertDialog(onDismissRequest={confirm=null},title={Text(stringResource(R.string.sera_cm_confirm_remove))},confirmButton={TextButton(onClick={confirm=null;if(item.kind=="text"){busy=true;scope.launch{val ok=withContext(Dispatchers.IO){runCatching{videoRpc(token,"sera_media_text_reply_remove",JSONObject().put("p_reply",item.id))}.isSuccess};busy=false;error=!ok;if(ok)rows=rows.filter{it.media.id!=item.id}}}else act(item)}){Text(stringResource(R.string.sera_vh_remove))}},dismissButton={TextButton(onClick={confirm=null}){Text(stringResource(R.string.close))}})}
}
