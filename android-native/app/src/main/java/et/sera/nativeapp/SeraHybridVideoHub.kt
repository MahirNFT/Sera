package et.sera.nativeapp

import android.content.Context
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import okhttp3.Request
import org.json.JSONArray

internal data class SeraHubVideo(val id:String,val path:String,val caption:String,val duration:Int,val status:String)
internal fun seraHubVideoFilter(own:Boolean,userId:String):String {
    if(own)require(Regex("^[0-9a-fA-F-]{36}$").matches(userId))
    return if(own)"author_id=eq.$userId&order=created_at.desc,id.desc" else "status=eq.published&order=published_at.desc,id.desc"
}
internal fun seraVideoIdBatch(ids:Set<String>,page:Int):List<String> =
    ids.filter{Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$").matches(it)}
        .sorted().drop(page.coerceAtLeast(0)*20).take(20)
private fun hubRows(token:String,userId:String,own:Boolean,page:Int,ids:List<String>?=null):List<SeraHubVideo>{
    if(ids!=null&&ids.isEmpty())return emptyList()
    val idFilter=ids?.let{"&id=in.("+it.joinToString(",")+")"}.orEmpty()
    val offset=if(ids==null)page*20 else 0
    val url=BuildConfig.SUPABASE_URL.trimEnd('/')+"/rest/v1/sera_videos?select=id,processed_storage_path,caption,duration_seconds,status&"+seraHubVideoFilter(own,userId)+idFilter+"&limit=20&offset="+offset
    val request=Request.Builder().url(url).header("apikey",BuildConfig.SUPABASE_ANON_KEY).header("Authorization","Bearer $token").build()
    return SeraHttp.client.newCall(request).execute().use{response->
        check(response.isSuccessful)
        val rows=JSONArray(response.body?.string()?:error("Empty response"))
        (0 until rows.length()).map{index->rows.getJSONObject(index).let{SeraHubVideo(it.getString("id"),it.optString("processed_storage_path").takeUnless{value->value=="null"}.orEmpty(),it.optString("caption"),it.optInt("duration_seconds"),it.getString("status"))}}
    }
}
private class VideoLocal(context:Context,userId:String){
    private val prefs=context.getSharedPreferences("sera_video_local_v1_"+userId,Context.MODE_PRIVATE)
    fun saved()=prefs.getStringSet("saved",emptySet()).orEmpty().toSet()
    fun save(ids:Set<String>){prefs.edit().putStringSet("saved",ids).apply()}
    fun position(id:String)=prefs.getLong("pos_"+id,0L)
    fun unfinished()=prefs.all.filter{(key,value)->key.startsWith("pos_")&&(value as? Long ?: 0L)>0L}.keys.map{it.removePrefix("pos_")}.toSet()
    fun record(id:String,position:Long,duration:Long){if(position>0) prefs.edit().putLong("pos_"+id,if(duration>0&&position>=duration-1000)0 else position).apply()}
    fun saver()=prefs.getBoolean("data_saver",true)
    fun saver(value:Boolean){prefs.edit().putBoolean("data_saver",value).apply()}
}
@Composable internal fun SeraHybridVideoHub(token:String,userId:String,modifier:Modifier=Modifier){
    val context=LocalContext.current
    val local=remember(userId){VideoLocal(context.applicationContext,userId)}
    var tab by remember(userId){mutableIntStateOf(0)}
    var saved by remember(userId){mutableStateOf(local.saved())}
    var saver by remember(userId){mutableStateOf(local.saver())}
    var rows by remember(token,userId,tab){mutableStateOf<List<SeraHubVideo>>(emptyList())}
    var loading by remember(token,userId,tab){mutableStateOf(true)}
    var error by remember(token,userId,tab){mutableStateOf(false)}
    var page by remember(token,userId,tab){mutableIntStateOf(0)}
    var more by remember(token,userId,tab){mutableStateOf(false)}
    var revision by remember(token,userId,tab){mutableIntStateOf(0)}
    var selected by remember(token,userId){mutableStateOf<Pair<SeraHubVideo,String>?>(null)}
    var opening by remember(token,userId){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val listState=rememberLazyListState()
    val libraryIds=remember(userId,tab){when(tab){1->local.saved();2->local.unfinished();else->null}}
    LaunchedEffect(token,userId,tab,page,revision){
        loading=true;error=false
        val batch=libraryIds?.let{seraVideoIdBatch(it,page)}
        val result=withContext(Dispatchers.IO){runCatching{hubRows(token,userId,tab==3,page,batch)}}
        result.onSuccess{rows=if(page==0)it else (rows+it).distinctBy{v->v.id};more=if(libraryIds==null)it.size==20 else seraVideoIdBatch(libraryIds,page+1).isNotEmpty()}
            .onFailure{error=true}
        loading=false
    }
    LaunchedEffect(tab){listState.scrollToItem(0)}
    Column(modifier.fillMaxSize().padding(horizontal=14.dp)){
        SeraFluidPageHeading(stringResource(R.string.sera_nav_videos))
        ScrollableTabRow(selectedTabIndex=tab,edgePadding=0.dp){
            listOf(R.string.sera_vh_discover,R.string.sera_vh_saved,R.string.sera_vh_continue,R.string.sera_vh_creator).forEachIndexed{i,label->Tab(selected=tab==i,onClick={tab=i},text={Text(stringResource(label))})}
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text(stringResource(R.string.sera_vh_saver),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
            Switch(saver,{saver=it;local.saver(it)})
        }
        if(loading||opening)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error){Text(stringResource(R.string.sera_vh_error),color=MaterialTheme.colorScheme.error);TextButton(onClick={revision++}){Text(stringResource(R.string.retry))}}
        val visible=when(tab){1->rows.filter{it.id in saved};2->rows.filter{local.position(it.id)>0};else->rows}
        LazyColumn(state=listState,modifier=Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=10.dp)){
            if(tab==3)item{SeraCreatorPreparation()}
            if(!loading&&!error&&visible.isEmpty())item{Text(stringResource(if(tab==0)R.string.sera_nav_no_videos else R.string.sera_vh_empty),color=MaterialTheme.colorScheme.onSurfaceVariant)}
            items(visible,key={it.id}){video->
                Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceVariant,modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(video.caption.ifBlank{stringResource(R.string.sera_nav_videos)},style=MaterialTheme.typography.titleMedium)
                        Text("${video.duration} s",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        if(tab==3)Text(video.status.replace('_',' '),style=MaterialTheme.typography.labelMedium)
                        if(video.status=="published"&&video.path.isNotBlank()){
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                Button(onClick={opening=true;error=false;scope.launch{
                                    val url=withContext(Dispatchers.IO){runCatching{signedPostImage(token,video.path,"sera-video-processed")}.getOrNull()}
                                    opening=false;if(url.isNullOrBlank())error=true else selected=video to url
                                }},enabled=!opening){Text(stringResource(R.string.sera_vh_play))}
                                TextButton(onClick={saved=if(video.id in saved)saved-video.id else saved+video.id;local.save(saved)}){Text(stringResource(if(video.id in saved)R.string.sera_vh_remove else R.string.sera_vh_save))}
                            }
                            if(local.position(video.id)>0)Text(stringResource(R.string.sera_vh_continue),style=MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            if(more&&!loading&&!error)item{TextButton(onClick={page++}){Text(stringResource(R.string.sera_vh_more))}}
        }
    }
    selected?.let{(video,url)->
        androidx.compose.ui.window.Dialog(onDismissRequest={selected=null},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
            Surface(Modifier.fillMaxWidth().padding(12.dp),shape=RoundedCornerShape(20.dp)){
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    TextButton(onClick={selected=null}){Text(stringResource(R.string.close))}
                    Text(video.caption,style=MaterialTheme.typography.titleMedium,maxLines=3)
                    SeraVideoPlayer(url,Modifier.fillMaxWidth(),initialPosition=local.position(video.id),onPosition={p,d->local.record(video.id,p,d)},dataSaver=saver)
                }
            }
        }
    }
}
internal fun seraCreatorVideoValid(mime:String,bytes:Long,durationMs:Long)=mime=="video/mp4"&&bytes in 1..40_000_000L&&durationMs in 1..120_000L
@Composable private fun SeraCreatorPreparation(){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var uri by remember{mutableStateOf<Uri?>(null)}
    var valid by remember{mutableStateOf(false)}
    var checking by remember{mutableStateOf(false)}
    var caption by remember{mutableStateOf("")}
    var details by remember{mutableStateOf("")}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){picked->
        if(picked!=null){uri=picked;valid=false;checking=true;details=""
            scope.launch{
                val result=withContext(Dispatchers.IO){runCatching{
                    val bytes=context.contentResolver.query(picked,arrayOf(OpenableColumns.SIZE),null,null,null)?.use{c->if(c.moveToFirst())c.getLong(0) else -1L}?:-1L
                    val retriever=MediaMetadataRetriever()
                    val duration=try{retriever.setDataSource(context,picked);retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L}finally{retriever.release()}
                    val mime=context.contentResolver.getType(picked).orEmpty()
                    Triple(seraCreatorVideoValid(mime,bytes,duration),bytes,duration)
                }}
                result.onSuccess{valid=it.first;details="${it.second/1000000.0} MB · ${it.third/1000} s"}
                checking=false
            }
        }
    }
    Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.sera_vh_creator),style=MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.sera_vh_gate),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick={picker.launch(arrayOf("video/mp4"))},enabled=!checking){Text(stringResource(R.string.sera_vh_choose))}
            if(checking)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(details.isNotBlank())Text(details,style=MaterialTheme.typography.bodySmall)
            if(uri!=null&&!checking&&!valid)Text(stringResource(R.string.sera_vh_invalid),color=MaterialTheme.colorScheme.error)
            if(valid){
                OutlinedTextField(caption,{caption=it.take(2200)},label={Text(stringResource(R.string.sera_vh_caption))},modifier=Modifier.fillMaxWidth(),maxLines=3)
                SeraVideoPlayer(uri.toString(),Modifier.fillMaxWidth(),localPreview=true)
            }
        }
    }
}
