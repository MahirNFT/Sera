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
import org.json.JSONArray
import org.json.JSONObject

data class SeraVideoChapter(val start:Int,val title:String)
internal fun formatSeraChapterTime(seconds:Int):String=(seconds/60).toString()+":"+(seconds%60).toString().padStart(2,'0')
internal fun validSeraChapters(chapters:List<SeraVideoChapter>,duration:Int):Boolean=
 chapters.size<=12&&(chapters.isEmpty()||chapters.first().start==0)&&chapters.all{it.start in 0 until duration&&it.title.trim().length in 1..80}&&
 chapters.zipWithNext().all{(a,b)->a.start<b.start}
internal fun readSeraChapters(json:JSONArray?):List<SeraVideoChapter> =
 if(json==null)emptyList() else (0 until json.length()).mapNotNull{i->json.optJSONObject(i)?.let{SeraVideoChapter(it.optInt("start",-1),it.optString("title"))}}
internal fun learningRows(token:String,page:Int):List<SeraHubVideo>{
 val array=JSONArray(videoRpc(token,"sera_learning_feed",JSONObject().put("p_offset",page*20)))
 return (0 until array.length()).map{array.getJSONObject(it).let{j->
 SeraHubVideo(j.getString("id"),j.getString("processed_storage_path"),j.optString("caption"),j.optInt("duration_seconds"),j.getString("status"),
 j.optString("economy_storage_path").takeUnless{it=="null"}.orEmpty(),j.optString("learning_topic").takeUnless{it=="null"}.orEmpty(),
 j.optString("learning_level").takeUnless{it=="null"}.orEmpty(),j.optInt("reported_progress"),readSeraChapters(j.optJSONArray("chapters")))
 }}
}
@Composable internal fun SeraLessonEditor(token:String,video:SeraHubVideo,onSaved:()->Unit){
 var open by remember(video.id){mutableStateOf(false)}
 var topic by remember(video.id){mutableStateOf(video.topic)}
 var level by remember(video.id){mutableStateOf(video.level.ifBlank{"beginner"})}
 var chapters by remember(video.id){mutableStateOf(video.chapters.joinToString("\n"){it.start.toString()+" | "+it.title})}
 var busy by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 TextButton(onClick={open=true}){Text(stringResource(R.string.sera_vh_edit_lesson))}
 if(open)AlertDialog(onDismissRequest={if(!busy)open=false},title={Text(stringResource(R.string.sera_vh_edit_lesson))},text={
 Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  OutlinedTextField(topic,{topic=it.take(80)},label={Text(stringResource(R.string.sera_vh_topic))},singleLine=true)
  Row(horizontalArrangement=Arrangement.spacedBy(3.dp)){
   listOf("beginner","intermediate","advanced").forEachIndexed{i,key->
    FilterChip(selected=level==key,onClick={level=key},label={Text(stringResource(listOf(R.string.sera_vh_beginner,R.string.sera_vh_intermediate,R.string.sera_vh_advanced)[i]),maxLines=1)})
   }
  }
  OutlinedTextField(chapters,{chapters=it.take(1200)},label={Text(stringResource(R.string.sera_vh_chapters))},placeholder={Text("0 | Introduction\n20 | Main idea")},maxLines=5)
  Text(stringResource(R.string.sera_vh_chapter_help),style=MaterialTheme.typography.bodySmall)
  if(error)Text(stringResource(R.string.sera_vh_error),color=MaterialTheme.colorScheme.error)
 }
 },confirmButton={TextButton(enabled=!busy,onClick={
  val lines=chapters.lineSequence().filter{it.isNotBlank()}.toList()
  val parsed=lines.mapNotNull{line->val parts=line.split("|",limit=2);if(parts.size!=2)null else parts[0].trim().toIntOrNull()?.let{SeraVideoChapter(it,parts[1].trim())}}
  if(parsed.size!=lines.size||!validSeraChapters(parsed,video.duration)){error=true;return@TextButton}
  busy=true;error=false
  val array=JSONArray();parsed.forEach{array.put(JSONObject().put("start",it.start).put("title",it.title))}
  val body=JSONObject().put("p_video",video.id).put("p_chapters",array).put("p_topic",topic.trim().takeIf{it.isNotBlank()}?:JSONObject.NULL)
   .put("p_level",if(topic.isBlank())JSONObject.NULL else level)
  scope.launch{val ok=withContext(Dispatchers.IO){runCatching{videoRpc(token,"sera_video_metadata_set",body)}.isSuccess};busy=false;if(ok){open=false;onSaved()}else error=true}
 }){Text(stringResource(R.string.sera_vh_save))}},dismissButton={TextButton(enabled=!busy,onClick={open=false}){Text(stringResource(R.string.close))}})
}
