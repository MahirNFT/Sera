package et.sera.nativeapp
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
@Composable internal fun SeraEmployerDashboard(token:String,userId:String,modifier:Modifier=Modifier,onBack:()->Unit){
 var data by remember(token,userId){mutableStateOf<JSONObject?>(null)};var loading by remember{mutableStateOf(true)};var error by remember{mutableStateOf("")};var refresh by remember{mutableIntStateOf(0)};var stage by rememberSaveable(userId){mutableStateOf("all")};var analytics by remember{mutableStateOf(false)};var teams by remember{mutableStateOf(false)};var inbox by remember{mutableStateOf(false)};var candidate by remember(token,userId){mutableStateOf<String?>(null)};var closeJob by remember(token,userId){mutableStateOf<JSONObject?>(null)};var closing by remember(token,userId){mutableStateOf(false)};var closeError by remember(token,userId){mutableStateOf(false)};val scope=rememberCoroutineScope()
 candidate?.let{id->SeraCandidateReview(token,id,modifier){candidate=null;refresh++};return}
 if(analytics){SeraRecruitmentAnalytics(token,modifier){analytics=false};return}
 if(teams){SeraHiringTeams(token,userId,modifier){teams=false};return}
 if(inbox){SeraCompanyInbox(token,userId,onBack={inbox=false});return}
 androidx.activity.compose.BackHandler { if(!closing)onBack() }
 LaunchedEffect(token,userId,refresh){loading=true;val r=withContext(Dispatchers.IO){spaceCall(token,"sera_employer_dashboard")};data=runCatching{JSONObject(r.first?:"null")}.getOrNull();error=if(data==null)r.second.ifBlank{"Unable to load hiring activity."}else "";loading=false}
 val d=data;val stages=d?.optJSONObject("stages")?:JSONObject();val keys=recruitmentStages
 Column(modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 TextButton(onClick=onBack,enabled=!closing){Text(opText("Back to Jobs","ወደ ሥራዎች ተመለስ","Gara hojiiwwanii deebi\u0027i"))}
 Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text(opText("Hiring workspace","የቅጥር መስሪያ","Bakka qacarrii"),color=MaterialTheme.colorScheme.onSurface,style=MaterialTheme.typography.headlineSmall);Text(opText("Build your next great team.","ቡድንዎን ይገንቡ።","Garee kee ijaari."),color=MaterialTheme.colorScheme.onSurfaceVariant);if(d!=null)Text("${d.optInt("open_jobs")} "+opText("open roles","ክፍት ሥራዎች","Hojiiwwan banaa")+" · ${keys.sumOf{stages.optInt(it)}} "+opText("applications","ማመልከቻዎች","Iyyannoowwan"),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleMedium)}
 if(loading)LinearProgressIndicator(Modifier.fillMaxWidth());if(error.isNotBlank()){Text(error,color=MaterialTheme.colorScheme.error);TextButton(onClick={refresh++}){Text("Retry")}}
 if(closeError)Text(opText("Could not confirm closure. Refresh and try again.","መዘጋቱ አልተረጋገጠም። አድሰው ይሞክሩ።","Cufamuun hin mirkanoofne. Haaromsiitii yaali."),color=MaterialTheme.colorScheme.error)
 Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){FilledTonalButton(onClick={analytics=true}){Text(opText("Analytics","ትንታኔ","Xiinxala"))};FilledTonalButton(onClick={teams=true}){Text(opText("Hiring teams","የቅጥር ቡድኖች","Garee qacarrii"))};FilledTonalButton(onClick={inbox=true}){Text(opText("Company inbox","የድርጅት መልእክቶች","Ergaawwan dhaabbataa"))}}
 if(d!=null){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){TextButton(onClick={refresh++},enabled=!closing){Text(opText("Refresh","አድስ","Haaromsi"))}}
 LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)){
 item{Text(opText("Hiring pipeline","የቅጥር ደረጃዎች","Sadarkaalee qacarrii"),style=MaterialTheme.typography.titleLarge)}
 item{Column(verticalArrangement=Arrangement.spacedBy(6.dp)){for(i in keys.indices step 2){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){for(j in i..minOf(i+1,keys.lastIndex)){ElevatedCard(onClick={stage=keys[j]},modifier=Modifier.weight(1f),shape=RoundedCornerShape(18.dp)){Column(Modifier.padding(14.dp)){Text(stages.optInt(keys[j]).toString(),style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary);Text(recruitmentStageLabel(keys[j]),style=MaterialTheme.typography.bodySmall)}}}}}}}
 item{Row{Text(opText("Recent applicants","የቅርብ አመልካቾች","Iyyattoota dhihoo"),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));TextButton(onClick={stage="all"}){Text("All")}}}
 val apps=d.optJSONArray("applications");val rows=(0 until (apps?.length()?:0)).mapNotNull{apps?.optJSONObject(it)}.filter{stage=="all"||it.optString("stage")==stage}
 items(rows,key={it.getString("id")}){p->ElevatedCard(onClick={candidate=p.getString("id")},shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){Text(p.optString("candidate_name"),style=MaterialTheme.typography.titleMedium);Text(p.optString("job_title"));Text(recruitmentStageLabel(p.optString("stage")),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelMedium)}}}
 if(rows.isEmpty())item{Text(opText("No recent applicants in this stage.","በዚህ ደረጃ አመልካች የለም።","Sadarkaa kana irratti iyyataan hin jiru."))}
 item{Text(opText("Your postings","ማስታወቂያዎችዎ","Beeksisawwan kee"),style=MaterialTheme.typography.titleLarge)}
 val jobs=d.optJSONArray("jobs");items((0 until (jobs?.length()?:0)).mapNotNull{jobs?.optJSONObject(it)},key={it.getString("id")}){j->ElevatedCard(shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(j.optString("title"),style=MaterialTheme.typography.titleMedium);Text(j.optString("company"));Text(j.optString("status")+" · "+j.optInt("applicants")+" "+opText("applicants","አመልካቾች","Iyyattoota"),style=MaterialTheme.typography.bodySmall);if(j.optString("status")=="open")TextButton(onClick={closeError=false;closeJob=j},enabled=!closing){Text(opText("Close posting","የሥራ ማስታወቂያውን ዝጋ","Beeksisa hojii cufi"),color=MaterialTheme.colorScheme.error)}}}}
 }}}
 closeJob?.let{job->AlertDialog(onDismissRequest={if(!closing)closeJob=null},
 title={Text(opText("Close this posting?","ማስታወቂያውን ይዝጉ?","Beeksisa kana cuftaa?"))},
 text={Text(opText("New applications will stop. Existing applications remain available for review.","አዳዲስ ማመልከቻዎች ይቆማሉ። ነባር ማመልከቻዎች ለግምገማ ይቆያሉ።","Iyyannoowwan haaraan ni dhaabbatu. Kan duraan jiran qorannoof ni hafu."))},
 confirmButton={TextButton(onClick={closing=true;closeError=false;scope.launch{
     val ok=withContext(Dispatchers.IO){runCatching{
         val id=java.util.UUID.fromString(job.getString("id"))
         val member=java.util.UUID.fromString(userId)
         runCatching{marketRequest(token,"jobs?select=id,status&id=eq."+id+"&employer_id=eq."+member+"&status=eq.open","PATCH",JSONObject().put("status","closed"))}
         marketRequest(token,"jobs?select=id,status&id=eq."+id+"&employer_id=eq."+member+"&limit=1").optJSONObject(0)?.optString("status")=="closed"
     }.getOrDefault(false)}
     closing=false;closeJob=null;closeError=!ok;refresh++
 }},enabled=!closing){Text(opText("Close posting","ዝጋ","Cufi"),color=MaterialTheme.colorScheme.error)}},
 dismissButton={TextButton(onClick={closeJob=null},enabled=!closing){Text(opText("Keep open","ክፍት ይሁን","Banaa haa turu"))}})}
}
