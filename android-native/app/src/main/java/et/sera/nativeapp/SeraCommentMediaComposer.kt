package et.sera.nativeapp

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream

internal fun commentMediaTypes(kind:String):Array<String> = when(kind){
 "image"->arrayOf("image/jpeg","image/png","image/webp")
 "sticker"->arrayOf("image/png","image/webp")
 "gif"->arrayOf("image/gif")
 else->emptyArray()
}
private const val COMMENT_MEDIA_URL="https://sera.hisabtech.com/api/comments/media"
private data class CommentMediaSelection(val uri:Uri,val kind:String)
private fun commentMediaAvailable():Boolean = runCatching{
 SeraHttp.client.newCall(Request.Builder().url(COMMENT_MEDIA_URL).get().build()).execute().use{it.isSuccessful&&JSONObject(it.body?.string().orEmpty()).optBoolean("available")}
}.getOrDefault(false)
private fun submitMedia(context:Context,token:String,postId:String?,videoId:String?,parentId:String?,body:String,selection:CommentMediaSelection):Boolean{
 require((postId==null)!=(videoId==null))
 val mime=context.contentResolver.getType(selection.uri)?:error("No file type")
 require(mime in commentMediaTypes(selection.kind))
 val bytes=context.contentResolver.openInputStream(selection.uri)?.use{source->
  val out=ByteArrayOutputStream();val buffer=ByteArray(65536);var total=0
  while(true){val n=source.read(buffer);if(n<0)break;total+=n;require(total<=2_000_000);out.write(buffer,0,n)}
  out.toByteArray()
 }?:error("Attachment unavailable")
 require(bytes.isNotEmpty())
 val multipart=MultipartBody.Builder().setType(MultipartBody.FORM).apply{
  postId?.let{addFormDataPart("post_id",it)};videoId?.let{addFormDataPart("video_id",it)}
  parentId?.let{addFormDataPart("parent_id",it)}
  addFormDataPart("body",body.take(1000));addFormDataPart("kind",selection.kind)
  addFormDataPart("media","attachment",bytes.toRequestBody(mime.toMediaType()))
 }.build()
 val request=Request.Builder().url(COMMENT_MEDIA_URL).header("Authorization","Bearer "+token).post(multipart).build()
 return SeraHttp.client.newBuilder().followRedirects(false).followSslRedirects(false).build().newCall(request).execute().use{
  it.code==202&&JSONObject(it.body?.string().orEmpty()).optString("status")=="pending_review"
 }
}
@Composable internal fun SeraCommentMediaComposer(token:String,postId:String?=null,videoId:String?=null,parentId:String?=null,body:String="",enabled:Boolean=true,onSubmitted:()->Unit={}){
 val context=LocalContext.current
 val scope=rememberCoroutineScope()
 var available by remember(token){mutableStateOf(false)}
 var kind by remember(token,postId,videoId){mutableStateOf("image")}
 var selection by remember(token,postId,videoId,parentId){mutableStateOf<CommentMediaSelection?>(null)}
 var busy by remember{mutableStateOf(false)}
 var status by remember{mutableIntStateOf(0)}
 LaunchedEffect(token){available=withContext(Dispatchers.IO){commentMediaAvailable()}}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  if(uri!=null){selection=CommentMediaSelection(uri,kind);status=0}
 }
 if(!available)return
 Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
  Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
   listOf("image","sticker","gif").forEachIndexed{i,k->
    TextButton(enabled=enabled&&!busy,onClick={kind=k;selection=null;picker.launch(commentMediaTypes(k))}){
     Text(stringResource(listOf(R.string.sera_cm_image,R.string.sera_cm_sticker,R.string.sera_cm_gif)[i]))
    }
   }
  }
  selection?.let{item->
   Text(stringResource(R.string.sera_cm_selected),style=MaterialTheme.typography.labelSmall)
   Row{
    TextButton(enabled=enabled&&!busy,onClick={selection=null}){Text(stringResource(R.string.sera_vh_remove))}
    TextButton(enabled=enabled&&!busy&&body.length<=1000,onClick={
     busy=true;status=0
     scope.launch{val ok=withContext(Dispatchers.IO){runCatching{submitMedia(context,token,postId,videoId,parentId,body,item)}.getOrDefault(false)}
      busy=false;status=if(ok)1 else 2
      if(ok){selection=null;onSubmitted()}
     }
    }){Text(stringResource(R.string.sera_cm_submit))}
   }
  }
  if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
  if(status!=0)Text(stringResource(if(status==1)R.string.sera_cm_pending else R.string.sera_cm_failed),style=MaterialTheme.typography.bodySmall)
 }
}
