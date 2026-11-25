package et.sera.nativeapp
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer

private const val MEDIA_ROOT="https://sera.hisabtech.com/api/comments/media"
private val mediaClient by lazy{SeraHttp.client.newBuilder().followRedirects(false).followSslRedirects(false).build()}
internal data class ApprovedMedia(val id:String,val body:String,val kind:String,val mine:Boolean,val reply:Boolean)
private fun fetchApproved(token:String,postId:String?,videoId:String?,parentId:String?,offset:Int):List<ApprovedMedia>{
 require((postId==null)!=(videoId==null))
 val url=MEDIA_ROOT+"/approved?"+(if(postId!=null)"post_id="+android.net.Uri.encode(postId) else "video_id="+android.net.Uri.encode(videoId))+"&offset="+offset+(parentId?.let{"&parent_id="+android.net.Uri.encode(it)}?:"")
 val request=Request.Builder().url(url).header("Authorization","Bearer "+token).build()
 return mediaClient.newCall(request).execute().use{r->check(r.isSuccessful);val a=JSONArray(r.body?.string().orEmpty())
  (0 until a.length()).map{a.getJSONObject(it).let{j->ApprovedMedia(j.getString("id"),j.optString("body"),j.getString("kind"),j.optBoolean("mine"),!j.isNull("parent_id"))}}
 }
}
internal fun approvedAction(token:String,id:String,remove:Boolean):Boolean{
 val json=JSONObject().put("id",id).put("action",if(remove)"remove" else "report")
 return mediaClient.newCall(Request.Builder().url(MEDIA_ROOT+"/approved").header("Authorization","Bearer "+token).post(json.toString().toRequestBody("application/json".toMediaType())).build()).execute().use{it.isSuccessful}
}
@Composable internal fun ApprovedImage(token:String,item:ApprovedMedia){
 val context=LocalContext.current
 var drawable by remember(token,item.id){mutableStateOf<Drawable?>(null)}
 var failed by remember(token,item.id){mutableStateOf(false)}
 LaunchedEffect(token,item.id){
  drawable=withContext(Dispatchers.IO){runCatching{
   require(Regex("^[a-fA-F0-9-]{36}$").matches(item.id))
   mediaClient.newCall(Request.Builder().url(MEDIA_ROOT+"/approved/"+item.id).header("Authorization","Bearer "+token).build()).execute().use{response->
    check(response.isSuccessful);val b=response.body?:error("Missing media")
    val expected=if(item.kind=="gif")"image/gif" else "image/webp"
    check(b.contentType()?.toString()==expected&&b.contentLength() in 1L..2_000_000L)
    val bytes=b.bytes();check(bytes.size<=2_000_000)
    if(Build.VERSION.SDK_INT>=28)ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes))){decoder,info,_->val size=info.size;check(size.width in 1..1024&&size.height in 1..1024)}
    else {val bmp=BitmapFactory.decodeByteArray(bytes,0,bytes.size)?:error("Decode failed");BitmapDrawable(context.resources,bmp)}
   }
  }.getOrNull()}
  failed=drawable==null
 }
 val image=drawable
 if(image!=null){
  val description=stringResource(when(item.kind){"gif"->R.string.sera_cm_gif;"sticker"->R.string.sera_cm_sticker;else->R.string.sera_cm_image})
  AndroidView(factory={ctx->ImageView(ctx).apply{scaleType=ImageView.ScaleType.FIT_CENTER}},
    update={view->view.contentDescription=description;if(view.drawable!==image){(view.drawable as? Animatable)?.stop();view.setImageDrawable(image);(image as? Animatable)?.start()}},
    onReset=null,onRelease={view->(view.drawable as? Animatable)?.stop();view.setImageDrawable(null)},
    modifier=Modifier.fillMaxWidth().height(if(item.kind=="sticker")100.dp else 170.dp))
 }else if(failed)Text(stringResource(R.string.sera_vh_error))
 else LinearProgressIndicator(Modifier.fillMaxWidth())
 DisposableEffect(image){onDispose{(image as? Animatable)?.stop()}}
}
@Composable internal fun SeraApprovedCommentMedia(token:String,postId:String?=null,videoId:String?=null,parentId:String?=null){
 val scope=rememberCoroutineScope()
 var ready by remember(token){mutableStateOf(false)}
 var open by remember(token,postId,videoId,parentId){mutableStateOf(false)}
 var rows by remember(token,postId,videoId,parentId){mutableStateOf<List<ApprovedMedia>>(emptyList())}
 var busy by remember{mutableStateOf(false)}
 var message by remember{mutableIntStateOf(0)}
 var offset by remember{mutableIntStateOf(0)}
 var more by remember{mutableStateOf(false)}
 var removing by remember{mutableStateOf<ApprovedMedia?>(null)}
 fun load(next:Int){
  if(busy)return;busy=true;message=0
  scope.launch{val result=withContext(Dispatchers.IO){runCatching{fetchApproved(token,postId,videoId,parentId,next)}}
   result.onSuccess{rows=if(next==0)it else (rows+it).distinctBy{v->v.id};offset=next;more=it.size==10&&next<1000}.onFailure{message=1};busy=false}
 }
 fun act(item:ApprovedMedia){
  if(busy)return;busy=true
  scope.launch{val ok=withContext(Dispatchers.IO){runCatching{approvedAction(token,item.id,item.mine)}.getOrDefault(false)}
   if(ok&&item.mine)rows=rows.filter{it.id!=item.id}
   message=if(ok)2 else 1;busy=false}
 }
 LaunchedEffect(token){ready=withContext(Dispatchers.IO){runCatching{mediaClient.newCall(Request.Builder().url(MEDIA_ROOT).build()).execute().use{it.isSuccessful&&JSONObject(it.body?.string().orEmpty()).optBoolean("available")}}.getOrDefault(false)}}
 if(!ready)return
 TextButton(onClick={open=true;load(0)},enabled=!busy){Text(stringResource(R.string.sera_cm_view))}
 if(open)Column(Modifier.fillMaxWidth().padding(start=if(parentId==null)0.dp else 12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
   if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
   if(message!=0)Text(stringResource(if(message==1)R.string.sera_vh_error else R.string.sera_cm_action_done))
   rows.forEach{row->key(row.id){
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
     Text(stringResource(if(row.mine)R.string.sera_vh_you else R.string.sera_vh_member),style=MaterialTheme.typography.labelMedium)
     if(row.reply)Text(stringResource(R.string.sera_vh_reply),style=MaterialTheme.typography.labelSmall)
     if(row.body.isNotBlank())Text(row.body)
     ApprovedImage(token,row)
     TextButton(enabled=!busy,onClick={if(row.mine)removing=row else act(row)}){Text(stringResource(if(row.mine)R.string.sera_vh_remove else R.string.sera_vh_report))}
    }
   }}
   if(more)TextButton(enabled=!busy,onClick={load(offset+10)}){Text(stringResource(R.string.sera_vh_more))}
  TextButton(onClick={open=false;rows=emptyList()}){Text(stringResource(R.string.close))}
 }
 removing?.let{row->AlertDialog(onDismissRequest={removing=null},title={Text(stringResource(R.string.sera_cm_confirm_remove))},confirmButton={TextButton(onClick={removing=null;act(row)}){Text(stringResource(R.string.sera_vh_remove))}},dismissButton={TextButton(onClick={removing=null}){Text(stringResource(R.string.close))}})}
}

internal fun unifiedCommentMediaAvailable():Boolean=runCatching{
 mediaClient.newCall(Request.Builder().url(MEDIA_ROOT).build()).execute().use{it.isSuccessful&&JSONObject(it.body?.string().orEmpty()).optBoolean("available")}
}.getOrDefault(false)
internal fun unifiedCommentRows(token:String,postId:String?,videoId:String?,parentId:String?,offset:Int,limit:Int):JSONArray{
 return JSONArray(videoRpc(token,"sera_comment_thread_page",JSONObject().put("p_post",postId?:JSONObject.NULL).put("p_video",videoId?:JSONObject.NULL).put("p_parent",parentId?:JSONObject.NULL).put("p_offset",offset).put("p_limit",limit)))
}
