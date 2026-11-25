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

private data class VideoComment(val id:String,val body:String,val parent:String?,val mine:Boolean,val kind:String="text",val createdAt:String="")
private fun readComments(token:String,video:String,offset:Int,unified:Boolean):List<VideoComment>{
    if(unified){
        fun parse(a:JSONArray)=(0 until a.length()).map{a.getJSONObject(it).let{j->VideoComment(j.getString("id"),j.getString("body"),j.optString("parent_id").takeIf{p->p.isNotBlank()&&p!="null"},j.optBoolean("mine"),j.optString("kind","text"),j.optString("created_at"))}}
        val roots=parse(unifiedCommentRows(token,null,video,null,offset,20))
        return roots.flatMap{root->listOf(root)+if(root.kind=="text")parse(unifiedCommentRows(token,null,video,root.id,0,50)).reversed() else emptyList()}
    }
    val array=JSONArray(videoRpc(token,"sera_video_comments",JSONObject().put("p_video",video).put("p_offset",offset)))
    return (0 until array.length()).map{array.getJSONObject(it).let{j->VideoComment(j.getString("id"),j.getString("body"),j.optString("parent_id").takeIf{p->p.isNotBlank()&&p!="null"},j.optBoolean("mine"))}}
}
@Composable internal fun SeraVideoCommentsButton(token:String,video:String){
    var open by remember(token,video){mutableStateOf(false)}
    TextButton(onClick={open=true}){Text(stringResource(R.string.sera_vh_comments))}
    if(open)SeraVideoCommentsDialog(token,video){open=false}
}
@Composable private fun SeraVideoCommentsDialog(token:String,video:String,onClose:()->Unit){
    val scope=rememberCoroutineScope()
    var rows by remember{mutableStateOf<List<VideoComment>>(emptyList())}
    var unified by remember(token,video){mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    var reported by remember{mutableStateOf(false)}
    var more by remember{mutableStateOf(false)}
    var offset by remember{mutableIntStateOf(0)}
    var body by remember{mutableStateOf("")}
    var parent by remember{mutableStateOf<VideoComment?>(null)}
    fun runAction(action:String?=null,args:JSONObject=JSONObject(),next:Int=0){
        if(busy)return
        busy=true;error=false;reported=false
        scope.launch{
            val result=withContext(Dispatchers.IO){runCatching{
                if(action!=null)videoRpc(token,action,args)
                readComments(token,video,next,unified)
            }}
            result.onSuccess{
                rows=if(next==0)it else (rows+it).distinctBy{c->c.id}
                offset=next;more=(if(unified)it.count{c->c.parent==null} else it.size)==20&&next<1000
                if(action=="sera_video_comment_add"){body="";parent=null}
                if(action=="sera_video_comment_report")reported=true
            }.onFailure{error=true}
            busy=false
        }
    }
    LaunchedEffect(token,video){unified=withContext(Dispatchers.IO){unifiedCommentMediaAvailable()};runAction()}
    AlertDialog(onDismissRequest=onClose,title={Text(stringResource(R.string.sera_vh_comments))},
      text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error){Text(stringResource(R.string.sera_vh_error),color=MaterialTheme.colorScheme.error);TextButton(onClick={runAction()}){Text(stringResource(R.string.retry))}}
        if(reported)Text(stringResource(R.string.sera_vh_reported))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max=260.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            
            items(rows,key={it.id}){comment->
                Column(Modifier.padding(start=if(comment.parent==null)0.dp else 16.dp)){
                    Text(stringResource(if(comment.mine)R.string.sera_vh_you else R.string.sera_vh_member),style=MaterialTheme.typography.labelMedium)
                    if(comment.parent!=null)Text(stringResource(R.string.sera_vh_reply),style=MaterialTheme.typography.labelSmall)
                    Text(comment.body,style=MaterialTheme.typography.bodyMedium)
                    if(comment.kind!="text")ApprovedImage(token,ApprovedMedia(comment.id,comment.body,comment.kind,comment.mine,comment.parent!=null))
                    if(unified&&comment.parent==null&&comment.kind!="text")SeraMoreCommentReplies(token,videoId=video,parentId=comment.id,initialOffset=0,mediaRoot=true)
                    if(unified&&comment.parent==null&&comment.kind=="text"&&rows.count{it.parent==comment.id}>=50)SeraMoreCommentReplies(token,videoId=video,parentId=comment.id)
                    Row{
                        if(comment.parent==null&&comment.kind=="text")TextButton(enabled=!busy,onClick={parent=comment}){Text(stringResource(R.string.sera_vh_reply))}
                        if(comment.kind!="text")TextButton(enabled=!busy,onClick={busy=true;scope.launch{val ok=withContext(Dispatchers.IO){runCatching{approvedAction(token,comment.id,comment.mine)}.getOrDefault(false)};busy=false;if(ok){if(comment.mine)rows=rows.filter{it.id!=comment.id}else reported=true}else error=true}}){Text(stringResource(if(comment.mine)R.string.sera_vh_remove else R.string.sera_vh_report))}
                        else if(comment.mine)TextButton(enabled=!busy,onClick={runAction("sera_video_comment_remove",JSONObject().put("p_comment",comment.id))}){Text(stringResource(R.string.sera_vh_remove))}
                        else TextButton(enabled=!busy,onClick={runAction("sera_video_comment_report",JSONObject().put("p_comment",comment.id))}){Text(stringResource(R.string.sera_vh_report))}
                    }
                }
            }
            if(more)item{TextButton(enabled=!busy,onClick={runAction(next=offset+20)}){Text(stringResource(R.string.sera_vh_more))}}
        }
        parent?.let{TextButton(onClick={parent=null}){Text(stringResource(R.string.sera_vh_cancel_reply))}}
        OutlinedTextField(body,{body=it.take(1000)},label={Text(stringResource(if(parent==null)R.string.sera_vh_comment_write else R.string.sera_vh_reply))},maxLines=3,modifier=Modifier.fillMaxWidth())
        SeraCommentMediaComposer(token,videoId=video,parentId=parent?.id,body=body,enabled=!busy,onSubmitted={body="";parent=null})
      }},
      confirmButton={TextButton(enabled=!busy&&body.isNotBlank(),onClick={
          runAction("sera_video_comment_add",JSONObject().put("p_video",video).put("p_body",body.trim()).put("p_parent",parent?.id?:JSONObject.NULL))
      }){Text(stringResource(R.string.sera_vh_comment_send))}},
      dismissButton={TextButton(onClick=onClose){Text(stringResource(R.string.close))}})
}
