package et.sera.nativeapp

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

internal data class SearchHit(val id:String,val kind:String,val title:String,val subtitle:String,val body:String="")
private val searchTabs=listOf("All","People","Jobs","Posts","Projects","Companies","Topics")
@Composable private fun searchLabel(key:String):String=stringResource(when(key){
    "All"->R.string.language_all
    "People"->R.string.search_people
    "Jobs"->R.string.jobs
    "Posts"->R.string.search_posts
    "Projects"->R.string.search_projects
    "Companies"->R.string.search_companies
    "Topics"->R.string.search_topics
    "Full-time"->R.string.search_full_time
    "Part-time"->R.string.search_part_time
    "Contract"->R.string.search_contract
    "Internship"->R.string.search_internship
    else->R.string.search_any_work
})
private fun cleanSearch(s:String)=s.take(80).replace(Regex("[^\\p{L}\\p{N}\\s-]")," ").replace(Regex("\\s+")," ").trim()
internal fun searchRows(token:String,table:String,params:Map<String,String>):JSONArray {
    val query=params.entries.joinToString("&"){Uri.encode(it.key)+"="+Uri.encode(it.value)}
    val response=SeraHttp.rest(token,table+"?"+query)
    val body=response.body?:throw IllegalStateException(response.error)
    return JSONArray(body)
}
private fun readSearch(token:String,query:String,tab:String,location:String,work:String,skill:String,days:String):Pair<List<SearchHit>,Boolean>{
    val q=cleanSearch(query);val loc=cleanSearch(location);val tag=cleanSearch(skill)
    val hits=mutableListOf<SearchHit>();var failed=false
    val since=days.toLongOrNull()?.takeIf{it in listOf(7L,30L,90L)}?.let{java.time.Instant.now().minusSeconds(it*86400).toString()}
    fun include(kind:String)=tab=="All"||tab==kind
    fun section(block:()->Unit){try{block()}catch(_:Exception){failed=true}}
    fun params(select:String,order:String)=mutableMapOf("select" to select,"order" to order,"limit" to if(tab=="All")"12" else "40")
    fun value(row:org.json.JSONObject,key:String)=row.optString(key).takeUnless{it=="null"}.orEmpty()
    fun rows(data:JSONArray,block:(org.json.JSONObject)->Unit){for(i in 0 until data.length())block(data.getJSONObject(i))}
    if(include("People")) section{
        val p=params("id,full_name,headline,location","full_name.asc,id.asc")
        if(q.isNotEmpty())p["or"]="(full_name.ilike.%$q%,headline.ilike.%$q%,location.ilike.%$q%)"
        if(loc.isNotEmpty())p["location"]="ilike.%$loc%"
        rows(searchRows(token,"post_authors",p)){r->hits.add(SearchHit(value(r,"id"),"People",value(r,"full_name"),listOf(value(r,"headline"),value(r,"location")).filter{it.isNotBlank()}.joinToString(" · ")))}
    }
    if(include("Jobs")||include("Companies")) section{
        val p=params("id,title,company,location,work_type,description,requirements","created_at.desc,id.desc")
        p["status"]="eq.open"
        if(q.isNotEmpty())p["or"]="(title.ilike.%$q%,company.ilike.%$q%,location.ilike.%$q%)"
        if(loc.isNotEmpty())p["location"]="ilike.%$loc%"
        if(work in listOf("Full-time","Part-time","Contract","Internship"))p["work_type"]="eq.$work"
        since?.let{p["created_at"]="gte.$it"}
        rows(searchRows(token,"jobs",p)){r->
            val id=value(r,"id");val company=value(r,"company");val subtitle=listOf(company,value(r,"location"),value(r,"work_type")).filter{it.isNotBlank()}.joinToString(" · ")
            if(include("Jobs"))hits.add(SearchHit(id,"Jobs",value(r,"title"),subtitle,value(r,"description")+"\n\n"+value(r,"requirements")))
            if(include("Companies")&&hits.none{it.kind=="Companies"&&it.title.equals(company,true)})hits.add(SearchHit(id,"Companies",company,value(r,"location"),value(r,"description")))
        }
    }
    if(include("Posts")||include("Projects")||include("Topics"))section{
        val p=params("id,title,body,kind,category,skills,location","published_at.desc,id.desc")
        p["status"]="eq.published";p["deleted_at"]="is.null"
        if(tab=="Projects")p["kind"]="eq.project"
        if(tab=="Posts")p["kind"]="neq.project"
        if(q.isNotEmpty()&&tab!="Topics")p["or"]="(title.ilike.%$q%,body.ilike.%$q%,category.ilike.%$q%,skills.cs.{$q})"
        if(loc.isNotEmpty()&&tab!="Topics")p["location"]="ilike.%$loc%"
        if(tag.isNotEmpty())p["skills"]="cs.{$tag}"
        since?.let{p["published_at"]="gte.$it"}
        if(tab=="Topics")p["limit"]="100"
        rows(searchRows(token,"posts",p)){r->
            val kind=if(value(r,"kind")=="project")"Projects" else "Posts"
            val title=value(r,"title").ifBlank{value(r,"body").take(90)}.ifBlank{"Post"}
            if(include(kind))hits.add(SearchHit(value(r,"id"),kind,title,value(r,"category"),value(r,"body")))
            if(include("Topics")){
                val tags=mutableListOf(value(r,"category"));val arr=r.optJSONArray("skills")
                if(arr!=null)for(i in 0 until arr.length())tags.add(arr.optString(i))
                tags.filter{it.isNotBlank()&&(q.isBlank()||it.contains(q,true))}.forEach{t->if(hits.none{it.kind=="Topics"&&it.title.equals(t,true)})hits.add(SearchHit(t,"Topics",t,"Professional topic"))}
            }
        }
    }
    val ranked=hits.filter{it.title.isNotBlank()}.sortedBy{when{it.title.equals(q,true)->0;it.title.startsWith(q,true)->1;it.title.contains(q,true)->2;else->3}}
    return (if(tab=="All")searchTabs.drop(1).flatMap{k->ranked.filter{it.kind==k}.take(3)}else ranked) to failed
}


// Revalidate access at selection time; search previews are not authorization.
internal data class SeraMemberDetailResult(val member:SearchHit?,val error:String="")
internal fun loadSeraMemberDetail(token:String,id:String,lookup:(String,org.json.JSONObject)->Pair<String?,String> = {rpc,body->spaceCall(token,rpc,body)}):SeraMemberDetailResult {
    if(!id.matches(Regex("^[0-9a-fA-F-]{36}$")))return SeraMemberDetailResult(null)
    val result=lookup("member_cards",org.json.JSONObject().put("ids",JSONArray(listOf(id))))
    val raw=result.first?:return SeraMemberDetailResult(null,result.second.ifBlank{"Could not connect to Sera."})
    return try{
        val rows=JSONArray(raw)
        val row=(0 until rows.length()).map{rows.getJSONObject(it)}.firstOrNull{it.optString("id")==id}
        if(row==null)SeraMemberDetailResult(null) else {
            val name=row.optString("full_name").takeUnless{it=="null"}.orEmpty()
            SeraMemberDetailResult(SearchHit(id,"People",name.ifBlank{"Sera member"},""))
        }
    }catch(_:Exception){SeraMemberDetailResult(null,"Could not read the member profile. Please retry.")}
}

private fun loadSearchDetail(token:String,hit:SearchHit):SearchHit? = try {
    val people=hit.kind=="People"
    val p=mutableMapOf("id" to "eq."+hit.id,"limit" to "1",
        "select" to if(people)"id,full_name,headline,location" else "id,title,company,location,work_type,description,requirements")
    if(!people)p["status"]="eq.open"
    val row=searchRows(token,if(people)"post_authors" else "jobs",p).optJSONObject(0)
    fun value(key:String)=row?.optString(key)?.takeUnless{it=="null"}.orEmpty()
    if(row==null)null else if(people)SearchHit(hit.id,"People",value("full_name"),
        listOf(value("headline"),value("location")).filter{it.isNotBlank()}.joinToString(" · "))
    else SearchHit(hit.id,"Jobs",value("title"),listOf(value("company"),value("location"),value("work_type")).filter{it.isNotBlank()}.joinToString(" · "),
        value("description")+"\n\n"+value("requirements"))
} catch(_:Exception){null}

@Composable
internal fun SearchResultDetail(token:String,userId:String,hit:SearchHit,modifier:Modifier,onBack:()->Unit){
    var detail by remember(token,hit.id){mutableStateOf<SearchHit?>(null)}
    var loading by remember(token,hit.id){mutableStateOf(true)}
    var error by remember(token,hit.id){mutableStateOf("")}
    var retry by remember(token,hit.id){mutableIntStateOf(0)}
    var loadError by remember(token,hit.id){mutableStateOf("")}
    var thread by remember(token,hit.id){mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    val linkHandler=androidx.compose.ui.platform.LocalUriHandler.current
    val person=hit.kind=="People"
    val verified by produceState(false,token,hit.id,person,detail?.id){value=person&&detail!=null&&withContext(Dispatchers.IO){hit.id in identityBadges(token,listOf(hit.id))}}
    androidx.activity.compose.BackHandler{if(thread!=null)thread=null else onBack()}
    LaunchedEffect(token,hit.id,retry){
        loading=true;loadError=""
        if(person){
            var result=withContext(Dispatchers.IO){loadSeraMemberDetail(token,hit.id)}
            if(result.error.isNotBlank()){delay(600);result=withContext(Dispatchers.IO){loadSeraMemberDetail(token,hit.id)}}
            detail=result.member;loadError=result.error;loading=false
            if(result.member!=null){
                val headline=withContext(Dispatchers.IO){
                    val response=spaceCall(token,"sera_feed_headlines",org.json.JSONObject().put("p_ids",JSONArray(listOf(hit.id))))
                    spaceRows(response.first).firstOrNull{it.optString("id")==hit.id}?.optString("headline")?.takeUnless{it=="null"}.orEmpty()
                }
                if(headline.isNotBlank())detail=detail?.copy(subtitle=headline)
            }
        }else{
            detail=withContext(Dispatchers.IO){loadSearchDetail(token,hit)};loading=false
        }
    }
    if(thread!=null){
        if(person)SeraNativeInbox(token,userId,modifier,initialThread=thread,initialPeer=hit.id,initialName=detail?.title.orEmpty(),onThreadExit={thread=null})
        else Box(modifier.fillMaxSize()){SeraCompanyInbox(token,userId,thread,onBack={thread=null})}
        return
    }
    Column(modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
        TextButton(onClick=onBack){Text(stringResource(R.string.auth_back))}
        if(loading){LinearProgressIndicator(Modifier.fillMaxWidth());Text(stringResource(if(person)R.string.search_loading_profile else R.string.search_loading_result))}
        else if(detail==null){Text(loadError.ifBlank{stringResource(if(person)R.string.search_profile_unavailable else R.string.search_result_unavailable)});TextButton(onClick={retry++}){Text(stringResource(R.string.retry))}}
        else detail?.let{item->
            ElevatedCard(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp)){
                Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(stringResource(if(person)R.string.auth_professional else R.string.search_opportunity),color=MaterialTheme.colorScheme.primary)
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){Text(item.title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f,fill=false));if(verified)SeraIdentityBadge()}
                    Text(item.subtitle,style=MaterialTheme.typography.bodyMedium)
                }
            }
            if(person){
                SeraTalentActions(token,userId,item.id,onMessage={thread=it})
                OutlinedButton(onClick={runCatching{linkHandler.openUri("https://sera.hisabtech.com/members/"+Uri.encode(item.id))}},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.search_view_profile))}
            }else{
                Text(stringResource(R.string.search_about_role),style=MaterialTheme.typography.titleMedium)
                Text(item.body)
                Button(onClick={busy=true;error="";scope.launch{val result=withContext(Dispatchers.IO){startCompanyJobChat(token,item.id)};busy=false;if(result.first!=null)thread=result.first else error=result.second}},enabled=!busy&&userId.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text(stringResource(if(busy)R.string.search_opening_chat else R.string.search_message_company))}
                OutlinedButton(onClick={runCatching{linkHandler.openUri("https://sera.hisabtech.com/jobs/"+Uri.encode(item.id))}},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.search_view_listing))}
            }
            if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
internal fun SeraUniversalSearch(token:String,userId:String,modifier:Modifier=Modifier){
    var discovery by remember(userId){mutableStateOf(false)}
    if(discovery){SeraIntelligentDiscovery(token,userId,modifier){discovery=false};return}
    var query by rememberSaveable(userId){mutableStateOf("")}
    var tab by rememberSaveable(userId){mutableStateOf("All")}
    var location by rememberSaveable(userId){mutableStateOf("")}
    var work by rememberSaveable(userId){mutableStateOf("")}
    var skill by rememberSaveable(userId){mutableStateOf("")}
    var days by rememberSaveable(userId){mutableStateOf("")}
    var filters by rememberSaveable(userId){mutableStateOf(false)}
    val searchListState=rememberLazyListState()
    val context=LocalContext.current
    val preferences=remember(context){context.getSharedPreferences("sera_search_history",android.content.Context.MODE_PRIVATE)}
    val historyKey="recent_"+userId
    var history by remember(userId){mutableStateOf(runCatching{val a=JSONArray(preferences.getString(historyKey,"[]")?:"[]");(0 until a.length()).map{a.optString(it)}.filter{it.isNotBlank()}.take(8)}.getOrDefault(emptyList()))}
    fun saveHistory(next:List<String>){history=next;if(userId.isNotBlank())preferences.edit().putString(historyKey,JSONArray(next).toString()).apply()}
    var results by remember(userId){mutableStateOf<List<SearchHit>>(emptyList())}
    var loading by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    var selected by remember(userId){mutableStateOf<SearchHit?>(null)}
    var retry by remember{mutableIntStateOf(0)}
    var lastCriteria by remember{mutableStateOf<List<String>?>(null)}
    val focus=LocalFocusManager.current
    fun switchTab(next:String){tab=next;if(next=="Topics")location="";if(next !in listOf("All","Jobs","Companies"))work="";if(next !in listOf("All","Posts","Projects","Topics"))skill="";if(next=="People")days=""}
    fun submit(term:String){val q=cleanSearch(term);query=q;if(q.isNotBlank())saveHistory((listOf(q)+history.filterNot{it.equals(q,true)}).take(8));focus.clearFocus();retry++}
    LaunchedEffect(token,userId,query,tab,location,work,skill,days,retry){
        val criteria=listOf(userId,query,tab,location,work,skill,days)
        if(lastCriteria!=criteria){results=emptyList();lastCriteria=criteria}
        error=false
        if(cleanSearch(query).length<2&&listOf(location,work,skill,days).all{it.isBlank()}){results=emptyList();loading=false;return@LaunchedEffect}
        loading=true;delay(250)
        val response=withContext(Dispatchers.IO){readSearch(token,query,tab,location,work,skill,days)}
        if(!response.second||response.first.isNotEmpty())results=response.first
        error=response.second;loading=false
    }
    selected?.takeIf{it.kind!="Posts"&&it.kind!="Projects"}?.let{hit->SearchResultDetail(token,userId,hit,modifier){selected=null;retry++};return}
    Column(modifier.fillMaxSize().imePadding().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Text(stringResource(R.string.search_title),fontSize=25.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface);TextButton(onClick={focus.clearFocus();discovery=true}){Text(stringResource(R.string.search_for_you))}}
        OutlinedTextField(value=query,onValueChange={query=it.take(80)},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(18.dp),label={Text(stringResource(R.string.search_hint))},leadingIcon={Icon(Icons.Outlined.Search,null)},keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={submit(query)}),trailingIcon={TextButton(onClick={submit(query)}){Text(stringResource(R.string.search_go))}}, textStyle = seraInputTextStyle())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){searchTabs.forEach{k->FilterChip(selected=tab==k,onClick={switchTab(k)},label={Text(searchLabel(k))})}}
        TextButton(onClick={filters=!filters}){Text(stringResource(if(filters)R.string.search_hide_filters else R.string.search_filters))}
        if(filters)Column(Modifier.heightIn(max=260.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            if(tab!="Topics")OutlinedTextField(location,{location=it.take(80)},label={Text(stringResource(R.string.search_location))},singleLine=true,modifier=Modifier.fillMaxWidth(), textStyle = seraInputTextStyle(), shape = SeraInputShape)
            if(tab in listOf("All","Posts","Projects","Topics"))OutlinedTextField(skill,{skill=it.take(80)},label={Text(stringResource(R.string.search_skill))},singleLine=true,modifier=Modifier.fillMaxWidth(), textStyle = seraInputTextStyle(), shape = SeraInputShape)
            if(tab in listOf("All","Jobs","Companies"))Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("","Full-time","Part-time","Contract","Internship").forEach{v->FilterChip(selected=work==v,onClick={work=v},label={Text(searchLabel(v))})}}
            if(tab!="People")Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("","7","30","90").forEach{v->FilterChip(selected=days==v,onClick={days=v},label={Text(if(v.isBlank())stringResource(R.string.search_any_time) else stringResource(R.string.search_days,v))})}}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){TextButton(onClick={location="";skill="";work="";days=""}){Text(stringResource(R.string.search_clear_filters))};Button(onClick={filters=false;focus.clearFocus();retry++}){Text(stringResource(R.string.search_done))}}
        }
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error)Row{Text(stringResource(R.string.search_partial_error),Modifier.weight(1f));TextButton(onClick={retry++}){Text(stringResource(R.string.retry))}}
        LazyColumn(Modifier.weight(1f),state=searchListState,verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=16.dp)){
            if(query.isBlank()&&history.isNotEmpty()) {
                item{Row{Text(stringResource(R.string.search_recent),Modifier.weight(1f),fontWeight=FontWeight.Bold);TextButton(onClick={saveHistory(emptyList())}){Text(stringResource(R.string.search_clear_all))}}}
                items(history,key={"recent"+it}){term->Row{TextButton(onClick={submit(term)},modifier=Modifier.weight(1f)){Text(term)};TextButton(onClick={saveHistory(history.filterNot{it==term})}){Text(stringResource(R.string.search_remove))}}}
            }
            if(!loading&&results.isEmpty()&&(query.length>=2||listOf(location,work,skill,days).any{it.isNotBlank()}))item{Text(stringResource(if(error)R.string.search_try_again else R.string.search_empty),modifier=Modifier.padding(12.dp))}
            items(results,key={it.kind+it.id}){hit->
                ElevatedCard(onClick={if(hit.kind=="Topics"){submit(hit.title);switchTab("Posts")}else selected=hit},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp)){
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(searchLabel(hit.kind),color=MaterialTheme.colorScheme.primary,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
                        Text(hit.title,fontWeight=FontWeight.Bold,fontSize=17.sp)
                        if(hit.subtitle.isNotBlank())Text(hit.subtitle,fontSize=13.sp)
                        if(hit.body.isNotBlank())Text(hit.body.take(140),maxLines=2,fontSize=13.sp)
                    }
                }
            }
        }
    }
    selected?.let{hit->
        if(hit.kind=="Posts"||hit.kind=="Projects")SeraNativePostDetail(token,hit.id){selected=null}

    }
}
