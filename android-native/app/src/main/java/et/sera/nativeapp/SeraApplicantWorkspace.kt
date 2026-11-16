package et.sera.nativeapp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

internal val recruitmentStages = listOf("applied","screened","interview","offer","rejected","withdrawn")
@Composable internal fun recruitmentStageLabel(stage:String):String=when(stage){
    "applied"->opText("Submitted","ገብቷል","Ergame")
    "screened"->opText("In review","በግምገማ ላይ","Qorannoo irra")
    "interview"->opText("Interview","ቃለ መጠይቅ","Af-gaaffii")
    "offer"->opText("Offer","የሥራ ቅናሽ","Dhiyeessa hojii")
    "rejected"->opText("Not selected","አልተመረጠም","Hin filatamne")
    "withdrawn"->opText("Withdrawn","ተመልሷል","Deebi'ame")
    else->opText("Status unavailable","ሁኔታው አይገኝም","Haalli hin jiru")
}
@Composable private fun interviewStatusLabel(status:String):String=when(status){
    "pending"->opText("Awaiting response","ምላሽ በመጠበቅ ላይ","Deebii eeggata")
    "accepted"->opText("Accepted","ተቀባይነት አግኝቷል","Fudhatame")
    "declined"->opText("Declined","ውድቅ ተደርጓል","Didame")
    "cancelled"->opText("Cancelled","ተሰርዟል","Haqame")
    "completed"->opText("Completed","ተጠናቋል","Xumurame")
    else->opText("Status unavailable","ሁኔታው አይገኝም","Haalli hin jiru")
}

internal fun recruitmentCanWithdraw(stage:String):Boolean=stage in listOf("applied","screened","interview","offer")
internal fun recruitmentCanRespond(stage:String,status:String,startsAt:String,now:Instant=Instant.now()):Boolean =
    recruitmentCanWithdraw(stage)&&status=="pending"&&runCatching{OffsetDateTime.parse(startsAt).toInstant().isAfter(now)}.getOrDefault(false)

private data class ApplicantRecord(val id:String,val jobId:String,val title:String,val company:String,val location:String,val stage:String,val submittedAt:String,val jobStatus:String)
private data class ApplicantInterview(val id:String,val starts:String,val minutes:Int,val location:String,val status:String)
private const val applicationFields="id,job_id,stage,created_at,jobs(title,company,location,status)"
private const val applicationPageSize=30
private fun applicationRow(o:JSONObject):ApplicantRecord{
    val job=o.optJSONObject("jobs")
    return ApplicantRecord(o.getString("id"),o.getString("job_id"),job?.optString("title").orEmpty(),job?.optString("company").orEmpty(),job?.optString("location").orEmpty(),o.getString("stage"),o.optString("created_at"),job?.optString("status").orEmpty())
}
private fun readApplications(token:String,userId:String,offset:Int,stage:String):List<ApplicantRecord>{
    require(stage=="all"||stage in recruitmentStages)
    val stageFilter=if(stage=="all")"" else "&stage=eq."+stage
    val rows=marketRequest(token,"applications?select="+applicationFields+"&candidate_id=eq."+UUID.fromString(userId)+stageFilter+"&order=created_at.desc,id.desc&limit="+applicationPageSize+"&offset="+offset)
    return (0 until rows.length()).map{applicationRow(rows.getJSONObject(it))}
}
private fun readApplication(token:String,userId:String,id:String):ApplicantRecord?=
    marketRequest(token,"applications?select="+applicationFields+"&candidate_id=eq."+UUID.fromString(userId)+"&id=eq."+UUID.fromString(id)+"&limit=1").optJSONObject(0)?.let(::applicationRow)
private fun readApplicantInterviews(token:String,id:String):List<ApplicantInterview>{
    val rows=marketRequest(token,"rpc/sera_interviews_list","POST",JSONObject().put("p_application",UUID.fromString(id).toString()))
    return (0 until rows.length()).map{rows.getJSONObject(it).let{r->ApplicantInterview(r.getString("id"),r.getString("starts_at"),r.getInt("duration_minutes"),r.getString("location"),r.getString("status"))}}
}
/** Candidate-only expected-stage update, then verify the actual server state. */
private fun withdrawApplication(token:String,userId:String,id:String,stage:String):Boolean=runCatching{
    require(recruitmentCanWithdraw(stage))
    val member=UUID.fromString(userId);val application=UUID.fromString(id)
    runCatching{marketRequest(token,"applications?select=id,stage&id=eq."+application+"&candidate_id=eq."+member+"&stage=eq."+stage,"PATCH",JSONObject().put("stage","withdrawn"))}
    readApplication(token,userId,id)?.stage=="withdrawn"
}.getOrDefault(false)
private fun respondToInterview(token:String,applicationId:String,interviewId:String,status:String):Boolean=runCatching{
    require(status=="accepted"||status=="declined")
    val id=UUID.fromString(interviewId).toString()
    // The existing RPC checks candidate ownership and the pending/future transition.
    // Void RPCs may return an empty or null body; verify the interview rather than assuming success.
    runCatching{marketRequest(token,"rpc/sera_interview_status","POST",JSONObject().put("p_interview",id).put("p_status",status))}
    readApplicantInterviews(token,applicationId).any{it.id==id&&it.status==status}
}.getOrDefault(false)
private fun recruitmentTime(value:String):String=runCatching{
    OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.of("Africa/Addis_Ababa")).format(DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm"))
}.getOrDefault(value)

@Composable internal fun SeraApplicantWorkspace(token:String,userId:String,modifier:Modifier=Modifier,onBack:()->Unit){
    var selected by rememberSaveable(userId){mutableStateOf<String?>(null)}
    var jobDetail by rememberSaveable(userId){mutableStateOf<String?>(null)}
    var stage by rememberSaveable(userId){mutableStateOf("all")}
    var rows by remember(token,userId){mutableStateOf<List<ApplicantRecord>>(emptyList())}
    var loading by remember(token,userId){mutableStateOf(true)}
    var failed by remember(token,userId){mutableStateOf(false)}
    var more by remember(token,userId){mutableStateOf(false)}
    var refresh by remember(token,userId){mutableIntStateOf(0)}
    var offset by remember(token,userId){mutableIntStateOf(0)}
    BackHandler{if(jobDetail!=null)jobDetail=null else if(selected!=null)selected=null else onBack()}
    jobDetail?.let{id->
        Box(modifier.fillMaxSize()){SeraLinkedJobDetail(token,userId,id,onClose={jobDetail=null})}
        return
    }
    selected?.let{id->
        SeraApplicantDetail(token,userId,id,modifier,onBack={selected=null;offset=0;refresh++},onJob={jobDetail=it})
        return
    }
    LaunchedEffect(token,userId,refresh,offset,stage){
        loading=true;failed=false
        val result=withContext(Dispatchers.IO){runCatching{readApplications(token,userId,offset,stage)}}
        if(result.isSuccess){
            val page=result.getOrThrow()
            rows=if(offset==0)page else (rows+page).distinctBy{it.id}
            more=page.size==applicationPageSize
        }else{rows=emptyList();more=false;failed=true}
        loading=false
    }
    val visible=rows
    Column(modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        TextButton(onClick=onBack){Text(opText("Back to Jobs","ወደ ሥራዎች ተመለስ","Gara hojiiwwanii deebi'i"))}
        Text(opText("My applications","የእኔ ማመልከቻዎች","Iyyannoowwan koo"),style=MaterialTheme.typography.headlineSmall)
        Text(opText("Track your next opportunity.","የሥራ ማመልከቻዎችዎን ይከታተሉ።","Carraa hojii kee hordofi."),color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            (listOf("all")+recruitmentStages).forEach{key->FilterChip(selected=stage==key,onClick={if(stage!=key){rows=emptyList();more=false;offset=0;stage=key;refresh++}},label={Text(if(key=="all")opText("All","ሁሉም","Hunda")else recruitmentStageLabel(key))})}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Text(opText("Application history","የማመልከቻ ታሪክ","Seenaa iyyannoo"),style=MaterialTheme.typography.titleMedium)
            TextButton(onClick={offset=0;refresh++},enabled=!loading){Text(opText("Refresh","አድስ","Haaromsi"))}
        }
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(failed){
            Text(opText("Could not load applications.","ማመልከቻዎችን መጫን አልተቻለም።","Iyyannoowwan fe'uun hin danda'amne."),color=MaterialTheme.colorScheme.error)
            TextButton(onClick={offset=0;refresh++}){Text(opText("Retry","እንደገና ሞክር","Irra deebi'i"))}
        }else if(!loading&&visible.isEmpty())Text(opText("No applications in this stage.","በዚህ ደረጃ ማመልከቻ የለም።","Sadarkaa kana irratti iyyannoon hin jiru."))
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=16.dp)){
            items(visible,key={it.id}){app->
                ElevatedCard(onClick={selected=app.id},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp)){
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(app.title.ifBlank{opText("Job application","የሥራ ማመልከቻ","Iyyannoo hojii")},style=MaterialTheme.typography.titleMedium)
                        Text(app.company,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(color=MaterialTheme.colorScheme.primaryContainer,shape=RoundedCornerShape(10.dp)){Text(recruitmentStageLabel(app.stage),Modifier.padding(horizontal=10.dp,vertical=5.dp),color=MaterialTheme.colorScheme.onPrimaryContainer,style=MaterialTheme.typography.labelMedium)}
                        Text(recruitmentTime(app.submittedAt),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if(more&&!failed)item{OutlinedButton(onClick={offset+=applicationPageSize},enabled=!loading,modifier=Modifier.fillMaxWidth()){Text(opText("Load more","ተጨማሪ አሳይ","Dabalata fe'i"))}}
        }
    }
}

@Composable private fun SeraApplicantDetail(token:String,userId:String,id:String,modifier:Modifier,onBack:()->Unit,onJob:(String)->Unit){
    var record by remember(token,userId,id){mutableStateOf<ApplicantRecord?>(null)}
    var interviews by remember(token,userId,id){mutableStateOf<List<ApplicantInterview>>(emptyList())}
    var loading by remember(token,userId,id){mutableStateOf(true)}
    var failed by remember(token,userId,id){mutableStateOf(false)}
    var interviewFailed by remember(token,userId,id){mutableStateOf(false)}
    var busy by remember(token,userId,id){mutableStateOf(false)}
    var actionError by remember(token,userId,id){mutableStateOf(false)}
    var reload by remember(token,userId,id){mutableIntStateOf(0)}
    var confirmWithdraw by remember(token,userId,id){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    BackHandler{if(!busy)onBack()}
    LaunchedEffect(token,userId,id,reload){
        loading=true;failed=false;interviewFailed=false
        val result=withContext(Dispatchers.IO){runCatching{readApplication(token,userId,id)}}
        record=result.getOrNull();failed=record==null
        if(record!=null){
            val list=withContext(Dispatchers.IO){runCatching{readApplicantInterviews(token,id)}}
            interviews=list.getOrDefault(emptyList());interviewFailed=list.isFailure
        }else interviews=emptyList()
        loading=false
    }
    Column(modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        TextButton(onClick=onBack,enabled=!busy){Text(opText("Back to applications","ወደ ማመልከቻዎች ተመለስ","Gara iyyannoowwanii deebi'i"))}
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(failed||interviewFailed||actionError){
            Text(opText("Could not confirm the latest information. Refresh and try again.","የቅርብ መረጃ አልተረጋገጠም። አድሰው ይሞክሩ።","Odeeffannoon haaraan hin mirkanoofne. Haaromsiitii yaali."),color=MaterialTheme.colorScheme.error)
            TextButton(onClick={actionError=false;reload++},enabled=!busy){Text(opText("Refresh","አድስ","Haaromsi"))}
        }
        val app=record
        if(app!=null)LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=20.dp)){
            item{
                Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh){
                    Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(app.title,style=MaterialTheme.typography.headlineSmall)
                        Text(app.company,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(recruitmentStageLabel(app.stage),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleMedium)
                        Text(recruitmentTime(app.submittedAt),style=MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick={onJob(app.jobId)},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(opText("View job details","የሥራ ዝርዝር ይመልከቱ","Bal'ina hojii ilaali"))}
                    }
                }
            }
            item{
                Text(opText("Interviews","ቃለ መጠይቆች","Af-gaaffiiwwan"),style=MaterialTheme.typography.titleLarge)
                if(!loading&&!interviewFailed&&interviews.isEmpty())Text(opText("No interview invitations yet.","የቃለ መጠይቅ ጥሪ ገና የለም።","Waamichi af-gaaffii hin jiru."),style=MaterialTheme.typography.bodyMedium)
            }
            items(interviews,key={it.id}){i->
                ElevatedCard(shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(recruitmentTime(i.starts)+" (EAT)",style=MaterialTheme.typography.titleMedium)
                        Text(i.location)
                        Text(i.minutes.toString()+" min · "+interviewStatusLabel(i.status),color=MaterialTheme.colorScheme.primary)
                        if(recruitmentCanRespond(app.stage,i.status,i.starts)){
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                listOf("accepted","declined").forEach{status->
                                    val label=if(status=="accepted")opText("Accept","ተቀበል","Fudhadhu")else opText("Decline","አትቀበል","Didi")
                                    OutlinedButton(onClick={busy=true;actionError=false;scope.launch{
                                        val ok=withContext(Dispatchers.IO){respondToInterview(token,id,i.id,status)}
                                        busy=false;actionError=!ok;reload++
                                    }},enabled=!busy&&!loading&&!interviewFailed,modifier=Modifier.weight(1f)){Text(label)}
                                }
                            }
                        }
                    }
                }
            }
            if(recruitmentCanWithdraw(app.stage))item{
                OutlinedButton(onClick={confirmWithdraw=true},enabled=!busy&&!loading,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){
                    Text(opText("Withdraw application","ማመልከቻውን መልስ","Iyyannoo deebisi"))
                }
            }
        }
        if(confirmWithdraw&&app!=null)AlertDialog(onDismissRequest={if(!busy)confirmWithdraw=false},
            title={Text(opText("Withdraw this application?","ማመልከቻውን ይመልሱ?","Iyyannoo kana deebistaa?"))},
            text={Text(opText("This ends your application. You cannot restore it from the app.","ይህ ማመልከቻዎን ያቋርጣል። መመለስ አይቻልም።","Kun iyyannoo kee xumura. Deebisanii banuun hin danda'amu."))},
            confirmButton={TextButton(onClick={confirmWithdraw=false;busy=true;actionError=false;scope.launch{
                val ok=withContext(Dispatchers.IO){withdrawApplication(token,userId,id,app.stage)}
                busy=false;actionError=!ok;reload++
            }},enabled=!busy){Text(opText("Withdraw","መልስ","Deebisi"),color=MaterialTheme.colorScheme.error)}},
            dismissButton={TextButton(onClick={confirmWithdraw=false},enabled=!busy){Text(opText("Keep application","ማመልከቻውን አስቀምጥ","Iyyannoo eegi"))}})
    }
}
