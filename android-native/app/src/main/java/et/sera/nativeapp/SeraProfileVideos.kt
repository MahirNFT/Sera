package et.sera.nativeapp

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray

private data class ProfileVideo(val id:String,val path:String,val caption:String,val duration:Int,val cvTitle:String="")
private fun loadProfileVideos(token:String,userId:String?,page:Int):List<ProfileVideo>{
    require(userId==null || Regex("^[0-9a-fA-F-]{36}$").matches(userId))
    val authorFilter=userId?.let{"&author_id=eq.$it"}.orEmpty()
    val url=BuildConfig.SUPABASE_URL.trimEnd('/')+"/rest/v1/sera_videos?select=id,processed_storage_path,caption,duration_seconds,video_cv_title${authorFilter}&status=eq.published&processed_storage_path=not.is.null&order=published_at.desc,id.desc&limit=20&offset=${page*20}"
    val request=Request.Builder().url(url).header("apikey",BuildConfig.SUPABASE_ANON_KEY).header("Authorization","Bearer $token").build()
    return SeraHttp.client.newCall(request).execute().use{response->
        check(response.isSuccessful)
        val rows=JSONArray(response.body?.string()?:error("Empty video response"))
        (0 until rows.length()).map{index->rows.getJSONObject(index).let{ProfileVideo(it.getString("id"),it.getString("processed_storage_path"),it.optString("caption"),it.optInt("duration_seconds"),it.optString("video_cv_title").takeUnless{v->v=="null"}.orEmpty())}}
    }
}

@Composable internal fun SeraProfileVideos(token:String,userId:String?){
    var items by remember(token,userId){mutableStateOf<List<ProfileVideo>>(emptyList())}
    var page by remember(token,userId){mutableIntStateOf(0)}
    var revision by remember(token,userId){mutableIntStateOf(0)}
    var loading by remember(token,userId){mutableStateOf(true)}
    var more by remember(token,userId){mutableStateOf(false)}
    var error by remember(token,userId){mutableStateOf("")}
    var playing by remember(token,userId){mutableStateOf<String?>(null)}
    var opening by remember(token,userId){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(token,userId,page,revision){
        loading=true;error=""
        val result=withContext(Dispatchers.IO){runCatching{loadProfileVideos(token,userId,page)}}
        result.onSuccess{rows->items=if(page==0)rows else (items+rows).distinctBy{it.id};more=rows.size==20}
            .onFailure{error="Could not load videos. Please retry."}
        loading=false
    }
    if(loading||opening)LinearProgressIndicator(Modifier.fillMaxWidth())
    if(error.isNotBlank()){Text(error,color=MaterialTheme.colorScheme.error);TextButton(onClick={revision++},enabled=!loading){Text("Retry")}}
    if(!loading&&error.isBlank()&&items.isEmpty())Text(if(userId==null)stringResource(R.string.sera_nav_no_videos) else "Your published videos will appear here.",color=MaterialTheme.colorScheme.onSurfaceVariant)
    items.forEach{video->
        Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceVariant,modifier=Modifier.fillMaxWidth()){
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(video.cvTitle.isNotBlank())Text(stringResource(R.string.sera_vh_video_cv)+" · "+video.cvTitle,style=MaterialTheme.typography.labelLarge)
                Text(video.caption.ifBlank{"Video"},style=MaterialTheme.typography.titleSmall)
                Text("${video.duration.coerceAtLeast(0)} seconds",style=MaterialTheme.typography.labelSmall)
                TextButton(enabled=!opening,onClick={
                    opening=true;error=""
                    scope.launch{
                        val url=withContext(Dispatchers.IO){signedPostImage(token,video.path,"sera-video-processed")}
                        opening=false
                        if(url==null)error="Unable to open video. Please retry." else playing=url
                    }
                }){Text("Open video")}
            }
        }
    }
    if(more&&!loading&&error.isBlank())TextButton(onClick={page++}){Text("Load more")}
    playing?.let{url->
        androidx.compose.ui.window.Dialog(onDismissRequest={playing=null},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
            Surface(Modifier.fillMaxWidth().padding(12.dp),shape=RoundedCornerShape(20.dp)){
                Column(Modifier.padding(12.dp)){
                    TextButton(onClick={playing=null}){Text("Close")}
                    SeraVideoPlayer(url,Modifier.fillMaxWidth())
                }
            }
        }
    }
}
