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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray

internal data class SeraHubVideo(val id:String,val path:String,val caption:String,val duration:Int,val status:String,val economyPath:String="",val topic:String="",val level:String="",val reportedProgress:Int=0,val chapters:List<SeraVideoChapter> = emptyList(),val cvTitle:String="")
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
    val url=BuildConfig.SUPABASE_URL.trimEnd('/')+"/rest/v1/sera_videos?select=id,processed_storage_path,economy_storage_path,caption,duration_seconds,status,chapters,learning_topic,learning_level,video_cv_title&"+seraHubVideoFilter(own,userId)+idFilter+"&limit=20&offset="+offset
    val request=Request.Builder().url(url).header("apikey",BuildConfig.SUPABASE_ANON_KEY).header("Authorization","Bearer $token").build()
    return SeraHttp.client.newCall(request).execute().use{response->
        check(response.isSuccessful)
        val rows=JSONArray(response.body?.string()?:error("Empty response"))
        (0 until rows.length()).map{index->rows.getJSONObject(index).let{SeraHubVideo(it.getString("id"),it.optString("processed_storage_path").takeUnless{value->value=="null"}.orEmpty(),it.optString("caption"),it.optInt("duration_seconds"),it.getString("status"),it.optString("economy_storage_path").takeUnless{value->value=="null"}.orEmpty(),it.optString("learning_topic").takeUnless{value->value=="null"}.orEmpty(),it.optString("learning_level").takeUnless{value->value=="null"}.orEmpty(),0,readSeraChapters(it.optJSONArray("chapters")),it.optString("video_cv_title").takeUnless{value->value=="null"}.orEmpty())}}
    }
}
private class VideoLocal(context:Context,userId:String){
    private val prefs=context.getSharedPreferences("sera_video_local_v1_"+userId,Context.MODE_PRIVATE)
    fun saved()=prefs.getStringSet("saved",emptySet()).orEmpty().toSet()
    fun save(ids:Set<String>){prefs.edit().putStringSet("saved",ids).apply()}
    fun position(id:String)=prefs.getLong("pos_"+id,0L)
    fun unfinished()=prefs.all.filter{(key,value)->key.startsWith("pos_")&&(value as? Long ?: 0L)>0L}.keys.map{it.removePrefix("pos_")}.toSet()
    fun record(id:String,position:Long,duration:Long){if(position>0) prefs.edit().putLong("pos_"+id,if(duration>0&&position>=duration-1000)0 else position).apply()}
    fun draftCaption()=prefs.getString("draft_caption","").orEmpty()
    fun draftCaption(value:String){prefs.edit().putString("draft_caption",value).apply()}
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
    var playlist by remember(token,userId){mutableStateOf<String?>(null)}
    var opening by remember(token,userId){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val listState=rememberLazyListState()
    val libraryIds=remember(userId,tab){when(tab){1->local.saved();2->local.unfinished();else->null}}
    LaunchedEffect(token,userId,tab,page,revision,playlist){
        loading=true;error=false
        val batch=libraryIds?.let{seraVideoIdBatch(it,page)}
        val result=withContext(Dispatchers.IO){runCatching{if(tab==6)learningRows(token,page) else if(tab==5)playlist?.let{playlistVideoRows(token,it)}.orEmpty() else if(tab==4)recommendedVideoRows(token) else hubRows(token,userId,tab==3,page,batch)}}
        result.onSuccess{rows=if(page==0)it else (rows+it).distinctBy{v->v.id};more=if(tab==6)it.size==20&&page<50 else if(tab>=4)false else if(libraryIds==null)it.size==20 else seraVideoIdBatch(libraryIds,page+1).isNotEmpty()}
            .onFailure{error=true}
        loading=false
    }
    LaunchedEffect(tab){listState.scrollToItem(0)}
    Column(modifier.fillMaxSize().padding(horizontal=14.dp)){
        SeraFluidPageHeading(stringResource(R.string.sera_nav_videos))
        ScrollableTabRow(selectedTabIndex=tab,edgePadding=0.dp){
            listOf(R.string.sera_vh_discover,R.string.sera_vh_saved,R.string.sera_vh_continue,R.string.sera_vh_creator,R.string.sera_vh_for_you,R.string.sera_vh_playlists,R.string.sera_vh_learning).forEachIndexed{i,label->Tab(selected=tab==i,onClick={tab=i},text={Text(stringResource(label))})}
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text(stringResource(R.string.sera_vh_saver),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
            Switch(saver,{saver=it;local.saver(it)})
        }
        if(loading||opening)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error){Text(stringResource(R.string.sera_vh_error),color=MaterialTheme.colorScheme.error);TextButton(onClick={revision++}){Text(stringResource(R.string.retry))}}
        val visible=when(tab){1->rows.filter{it.id in saved};2->rows.filter{local.position(it.id)>0};else->rows}
        LazyColumn(state=listState,modifier=Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=10.dp)){
            if(tab==3&&userId.isNotBlank())item{SeraCreatorPreparation(local,userId)}
            if(tab==5)item{SeraPlaylistPanel(token,playlist,onChoose={playlist=it},onChanged={revision++})}
            if(!loading&&!error&&visible.isEmpty())item{Text(stringResource(if(tab==0)R.string.sera_nav_no_videos else R.string.sera_vh_empty),color=MaterialTheme.colorScheme.onSurfaceVariant)}
            items(visible,key={it.id}){video->
                Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceVariant,modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(video.caption.ifBlank{stringResource(R.string.sera_nav_videos)},style=MaterialTheme.typography.titleMedium)
                        Text("${video.duration} s",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        if(tab==3)Text(video.status.replace('_',' '),style=MaterialTheme.typography.labelMedium)
                        if(tab==3&&video.status=="pending_review")SeraLessonEditor(token,video){revision++}
                        if(tab==3&&(video.status=="pending_review"||video.status=="published"&&video.cvTitle.isNotBlank()))SeraVideoCvEditor(token,video){revision++}
                        if(video.cvTitle.isNotBlank())Text(stringResource(R.string.sera_vh_video_cv)+" · "+video.cvTitle,style=MaterialTheme.typography.labelLarge)
                        if(tab==6&&video.topic.isNotBlank()){
                            Text(video.topic,style=MaterialTheme.typography.labelLarge)
                            val levelLabel=when(video.level){"advanced"->R.string.sera_vh_advanced;"intermediate"->R.string.sera_vh_intermediate;else->R.string.sera_vh_beginner}
                            Text(stringResource(levelLabel),style=MaterialTheme.typography.labelMedium)
                            val percent=if(video.duration>0)(video.reportedProgress*100/video.duration).coerceIn(0,100)else 0
                            LinearProgressIndicator(progress={percent/100f},modifier=Modifier.fillMaxWidth())
                            Text(stringResource(R.string.sera_vh_learning_progress,percent),style=MaterialTheme.typography.labelSmall)
                        }
                        if(video.status=="published"&&video.path.isNotBlank()){
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                Button(onClick={opening=true;error=false;scope.launch{
                                    val result=withContext(Dispatchers.IO){runCatching{
                                        val fresh=hubRows(token,userId,false,0,listOf(video.id)).firstOrNull()?:throw IllegalStateException("Unavailable video")
                                        val path=if(saver&&fresh.economyPath.isNotBlank())fresh.economyPath else fresh.path
                                        fresh to (signedPostImage(token,path,"sera-video-processed")?:throw IllegalStateException("Unavailable media"))
                                    }.getOrNull()}
                                    opening=false;if(result==null)error=true else selected=result
                                }},enabled=!opening){Text(stringResource(R.string.sera_vh_play))}
                                TextButton(onClick={saved=if(video.id in saved)saved-video.id else saved+video.id;local.save(saved)}){Text(stringResource(if(video.id in saved)R.string.sera_vh_remove else R.string.sera_vh_save))}
                            }
                            if(local.position(video.id)>0)Text(stringResource(R.string.sera_vh_continue),style=MaterialTheme.typography.labelSmall)
                            SeraVideoCommunity(token,video.id,tab==3)
                            SeraVideoCommentsButton(token,video.id)
                            SeraPlaylistAddButton(token,video.id,onChanged={revision++})
                            if(tab==5&&playlist!=null)TextButton(onClick={val current=playlist?:return@TextButton;scope.launch{val ok=withContext(Dispatchers.IO){runCatching{playlistSet(token,current,video.id,false)}.isSuccess};if(ok)revision++ else error=true}}){Text(stringResource(R.string.sera_vh_playlist_remove))}
                        }
                    }
                }
            }
            if(more&&!loading&&!error)item{TextButton(onClick={page++}){Text(stringResource(R.string.sera_vh_more))}}
        }
    }
    selected?.let{(video,url)->
        var reportedMilestone by remember(video.id){mutableIntStateOf(0)}
        androidx.compose.ui.window.Dialog(onDismissRequest={selected=null},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
            Surface(Modifier.fillMaxWidth().padding(12.dp),shape=RoundedCornerShape(20.dp)){
                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    TextButton(onClick={selected=null}){Text(stringResource(R.string.close))}
                    Text(video.caption,style=MaterialTheme.typography.titleMedium,maxLines=3)
                    Text(stringResource(if(saver&&video.economyPath.isNotBlank())R.string.sera_vh_quality_economy else R.string.sera_vh_quality_standard),style=MaterialTheme.typography.labelMedium)
                    SeraVideoPlayer(url,Modifier.fillMaxWidth(),initialPosition=local.position(video.id),onPosition={p,d->local.record(video.id,p,d);if(video.duration>=3&&p>=3000){val seconds=(p/1000).toInt().coerceAtMost(video.duration);if(seconds>=3&&reportedVideoMilestone(seconds,video.duration)>reportedMilestone){reportedMilestone=reportedVideoMilestone(seconds,video.duration);scope.launch{withContext(Dispatchers.IO){runCatching{videoSignal(token,video.id,null,seconds)}}}}}},dataSaver=saver,chapters=video.chapters)
                }
            }
        }
    }
}
internal fun seraCreatorVideoValid(mime:String,bytes:Long,durationMs:Long)=mime=="video/mp4"&&bytes in 1..40_000_000L&&durationMs in 1..120_000L
@Composable private fun SeraCreatorPreparation(local:VideoLocal,userId:String){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val store=remember(userId){SeraVideoDraftStore(context.applicationContext,userId)}
    var draft by remember(store){mutableStateOf<SeraVideoDraft?>(null)}
    var checking by remember(store){mutableStateOf(true)}
    var invalid by remember(store){mutableStateOf(false)}
    var caption by remember(local){mutableStateOf(local.draftCaption())}
    LaunchedEffect(store){draft=withContext(Dispatchers.IO){store.load()};checking=false}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){picked->
        if(picked!=null&&!checking){
            checking=true;invalid=false
            scope.launch{
                try{draft=withContext(Dispatchers.IO){store.import(picked)}}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(_:Exception){invalid=true}
                finally{checking=false}
            }
        }
    }
    Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(stringResource(R.string.sera_vh_creator),style=MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.sera_vh_gate),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick={picker.launch(arrayOf("video/mp4"))},enabled=!checking){Text(stringResource(R.string.sera_vh_choose))}
            if(checking)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(invalid)Text(stringResource(R.string.sera_vh_invalid),color=MaterialTheme.colorScheme.error)
            draft?.let{item->
                Text(stringResource(R.string.sera_vh_draft_saved),style=MaterialTheme.typography.labelMedium)
                Text("${item.file.length()/1000000.0} MB · ${item.durationMs/1000} s",style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(caption,{caption=it.take(2200);local.draftCaption(caption)},label={Text(stringResource(R.string.sera_vh_caption))},modifier=Modifier.fillMaxWidth(),maxLines=3)
                SeraVideoPlayer(item.preview(context).toString(),Modifier.fillMaxWidth(),localPreview=true)
                TextButton(enabled=!checking,onClick={checking=true;scope.launch{
                    withContext(Dispatchers.IO){store.clear()}
                    draft=null;caption="";local.draftCaption("");checking=false
                }}){Text(stringResource(R.string.sera_vh_draft_delete))}
            }
        }
    }
}

internal fun reportedVideoMilestone(seconds:Int,duration:Int):Int=when{
    seconds<3||duration<3->0
    seconds*10>=duration*9->3
    seconds*2>=duration->2
    else->1
}
internal fun videoRpc(token:String,method:String,body:JSONObject):String{
    val request=Request.Builder().url(BuildConfig.SUPABASE_URL.trimEnd('/')+"/rest/v1/rpc/"+method)
        .header("apikey",BuildConfig.SUPABASE_ANON_KEY).header("Authorization","Bearer $token")
        .post(body.toString().toRequestBody("application/json".toMediaType())).build()
    return SeraHttp.client.newCall(request).execute().use{response->
        check(response.isSuccessful)
        response.body?.string().orEmpty()
    }
}
private fun videoSignal(token:String,id:String,like:Boolean?,position:Int?){
    val body=JSONObject().put("p_video",id)
    if(like!=null)body.put("p_like",like)
    if(position!=null)body.put("p_position",position)
    videoRpc(token,"sera_video_signal",body)
}
@Composable private fun SeraVideoCommunity(token:String,id:String,creator:Boolean){
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    var data by remember(token,id){mutableStateOf<JSONObject?>(null)}
    var busy by remember(token,id){mutableStateOf(false)}
    var failed by remember(token,id){mutableStateOf(false)}
    fun refresh(change:Boolean=false,reaction:String?=null){
        if(busy)return
        busy=true;failed=false
        scope.launch{
            val result=withContext(Dispatchers.IO){runCatching{
                val body=JSONObject().put("p_video",id)
                if(change)JSONObject(videoRpc(token,"sera_video_react",body.put("p_reaction",reaction?:JSONObject.NULL)))
                else JSONObject(videoRpc(token,"sera_video_metrics",body))
            }}
            result.onSuccess{data=it}.onFailure{failed=true}
            busy=false
        }
    }
    LaunchedEffect(token,id){refresh()}
    val current=data
    val selectedReaction=current?.optString("my_reaction")?.takeIf{it in seraVideoReactionKeys}
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        SeraVideoReactionButton(selectedReaction,current?.optLong("likes")?:0L,enabled=!busy&&current!=null,
            onReaction={refresh(true,it)})
        TextButton(onClick={
            val intent=android.content.Intent(android.content.Intent.ACTION_SEND).apply{
                type="text/plain";putExtra(android.content.Intent.EXTRA_TEXT,"https://sera.hisabtech.com/videos?clip="+Uri.encode(id))
            }
            runCatching{context.startActivity(android.content.Intent.createChooser(intent,null))}
        }){Text(stringResource(R.string.share))}
    }
    if(failed){Text(stringResource(R.string.sera_vh_error),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.labelSmall);TextButton(onClick={refresh()},enabled=!busy){Text(stringResource(R.string.retry))}}
    if(creator&&data?.has("reported_viewers")==true){
        Text(stringResource(R.string.sera_vh_reported_viewers,data?.optLong("reported_viewers")?:0L),style=MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.sera_vh_reported_completion,data?.optLong("reached_90_percent")?:0L),style=MaterialTheme.typography.bodySmall)
    }
}

private fun recommendedVideoRows(token:String):List<SeraHubVideo>{
    val rows=JSONArray(videoRpc(token,"sera_video_recommendations",JSONObject()))
    return (0 until rows.length()).map{index->rows.getJSONObject(index).let{
        SeraHubVideo(it.getString("id"),it.getString("processed_storage_path"),it.optString("caption"),it.optInt("duration_seconds"),it.getString("status"))
    }}
}

private fun playlistVideoRows(token:String,id:String):List<SeraHubVideo>{
    val rows=JSONArray(videoRpc(token,"sera_video_playlist_items",JSONObject().put("p_playlist",id)))
    return (0 until rows.length()).map{rows.getJSONObject(it).let{j->
        SeraHubVideo(j.getString("id"),j.getString("processed_storage_path"),j.optString("caption"),j.optInt("duration_seconds"),j.getString("status"),j.optString("economy_storage_path").takeUnless{it=="null"}.orEmpty())
    }}
}
