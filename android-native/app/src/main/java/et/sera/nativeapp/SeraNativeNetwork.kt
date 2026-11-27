package et.sera.nativeapp

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

internal data class SeraProfessional(
    val id: String, val name: String, val headline: String, val location: String, val avatarPath:String?=null,val matchedSkills:String="",val identityVerified:Boolean=false
)

/** Session-only list cache. Directory permissions are rechecked by the next load. */
internal object SeraNetworkMemory {
    private data class Entry(val owner:String,val token:String,val discover:Boolean,val people:List<SeraProfessional>,val relations:SeraNetworkRelations,val at:Long)
    private var entry:Entry?=null
    @Synchronized internal fun read(owner:String,token:String,discover:Boolean):Pair<List<SeraProfessional>,SeraNetworkRelations>? =
        entry?.takeIf{it.owner==owner&&it.token==token&&it.discover==discover&&android.os.SystemClock.elapsedRealtime()-it.at in 0L..60000L}?.let{it.people to it.relations}
    @Synchronized internal fun write(owner:String,token:String,discover:Boolean,people:List<SeraProfessional>,relations:SeraNetworkRelations){if(owner.isNotBlank())entry=Entry(owner,token,discover,people,relations,android.os.SystemClock.elapsedRealtime())}
    @Synchronized fun clear(){entry=null}
}

private suspend fun loadProfessionals(token:String,relatedIds:List<String> = emptyList(),discover:Boolean=true):Pair<List<SeraProfessional>?,String>{
 if(BuildConfig.SUPABASE_URL.isBlank()||BuildConfig.SUPABASE_ANON_KEY.isBlank())return null to "Professional directory is not configured."
 return try{
  val (recs,authors)=if(discover) coroutineScope {
   val recommendations=async(Dispatchers.IO){spaceRows(spaceCall(token,"sera_recommend_talent").first).associateBy{it.optString("member_id")}}
   val recentAuthors=async(Dispatchers.IO){runCatching{val a=searchRows(token,"posts",mapOf("select" to "author_id","status" to "eq.published","audience" to "eq.public","deleted_at" to "is.null","order" to "created_at.desc","limit" to "150"));(0 until a.length()).map{a.getJSONObject(it).optString("author_id")}}.getOrDefault(emptyList())}
   recommendations.await() to recentAuthors.await()
  } else emptyMap<String,org.json.JSONObject>() to emptyList<String>()
  val ids=(relatedIds.distinct().take(500)+recs.keys+authors).filter{it.isNotBlank()}.distinct()
  val people=mutableListOf<SeraProfessional>()
  for(chunk in ids.chunked(100)){
   // Only one batch of three independent, read-only requests runs at a time.
   val (badges,cardResult,headlines)=seraParallelReads(
    {identityBadges(token,chunk)},
    {spaceCall(token,"member_cards",org.json.JSONObject().put("ids",JSONArray(chunk)))},
    {spaceRows(spaceCall(token,"sera_feed_headlines",org.json.JSONObject().put("p_ids",JSONArray(chunk))).first).associate{it.optString("id") to it.optString("headline").takeUnless{v->v=="null"}.orEmpty()}}
   )
   if(cardResult.first==null)return null to cardResult.second
   spaceRows(cardResult.first).forEach{p->
    val id=p.optString("id");val name=p.optString("full_name").takeUnless{it=="null"}.orEmpty();val rec=recs[id]
    if(id.isNotBlank()&&name.isNotBlank())people.add(SeraProfessional(id,name,rec?.optString("headline")?.takeUnless{it.isBlank()||it=="null"}?:headlines[id].orEmpty(),"",p.optString("avatar_path").takeUnless{it.isBlank()||it=="null"},rec?.optString("matched_skills")?.takeUnless{it=="null"}.orEmpty(),id in badges))
   }
  }
  people to ""
 }catch(cancelled:CancellationException){throw cancelled}
 catch(_:Exception){null to "Unable to load your professional network. Please retry."}
}

@Composable
fun SeraNativeNetwork(token: String, userId: String, modifier: Modifier = Modifier, initialSearch: Boolean = false) {
    val context=androidx.compose.ui.platform.LocalContext.current
    var liveNetwork by remember(userId,token){mutableStateOf(false)}
    var savedNetwork by remember(userId,token){mutableStateOf(false)}
    var showTalent by remember { mutableStateOf(initialSearch) }
    if(showTalent){SeraTalent(token,userId,modifier,onBack={showTalent=false});return}
    var people by remember(userId) { mutableStateOf<List<SeraProfessional>>(emptyList()) }
    var query by rememberSaveable(userId) { mutableStateOf("") }
    var view by rememberSaveable(userId) { mutableStateOf("Discover") }
    val networkListState=rememberLazyListState()
    var selected by remember { mutableStateOf<SearchHit?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var relations by remember(userId) { mutableStateOf(SeraNetworkRelations(emptySet(), emptyList())) }
    var actionPeer by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun perform(peerId: String, operation: suspend () -> String) {
        if (actionPeer != null||!liveNetwork) return
        actionPeer = peerId
        actionError = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) { operation() }
            if (result.isNotBlank()) actionError = result else {SeraNetworkMemory.clear();withContext(Dispatchers.IO){SeraDirectoryCache(context,userId).clear("network")};reload++}
            actionPeer = null
        }
    }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(token,userId,reload,view=="Discover") {
        loading=true;liveNetwork=false;savedNetwork=false;actionError="";error=""
        if(userId.isBlank()||token.isBlank()){people=emptyList();relations=SeraNetworkRelations(emptySet(),emptyList());loading=false;return@LaunchedEffect}
        val discover=view=="Discover"
        val cache=SeraDirectoryCache(context,userId)
        val cacheStarted=android.os.SystemClock.elapsedRealtime()
        val generation=withContext(Dispatchers.IO){cache.generation()}
        val cached=SeraNetworkMemory.read(userId,token,discover)?:withContext(Dispatchers.IO){cache.readNetwork(discover)}
        people=cached?.first.orEmpty();relations=cached?.second?:SeraNetworkRelations(emptySet(),emptyList());savedNetwork=cached!=null
        SeraPerformance.record("directory_cache",cacheStarted)
        val freshStarted=android.os.SystemClock.elapsedRealtime()
        val relationships=loadSeraRelationsParallel(token,userId)
        if(relationships.first!=null){
            val fresh=relationships.first!!
            val related=fresh.follows.toList()+fresh.followers.toList()+fresh.requests.map{if(it.requester==userId)it.recipient else it.requester}
            val result=withContext(Dispatchers.IO){loadProfessionals(token,related,discover)}
            if(result.first!=null){
                people=result.first!!;relations=fresh;liveNetwork=true;savedNetwork=false
                SeraNetworkMemory.write(userId,token,discover,people,relations)
                withContext(Dispatchers.IO){cache.writeNetwork(discover,result.first!!,fresh,generation)}
            }else error=result.second
        }else error=relationships.second
        if(seraCacheDenied(error)){
            people=emptyList();relations=SeraNetworkRelations(emptySet(),emptyList());selected=null;savedNetwork=false
            SeraNetworkMemory.clear();withContext(Dispatchers.IO){cache.clear("network")}
        }
        SeraPerformance.record("directory_refresh",freshStarted,if(liveNetwork)200 else 0)
        loading=false
    }
    val connected=remember(relations,userId){relations.requests.filter{it.status=="accepted"}.map{if(it.requester==userId)it.recipient else it.requester}.toSet()}
    val invitations=remember(relations){relations.requests.filter{it.status=="pending"}}
    val incoming=remember(invitations,userId){invitations.filter{it.recipient==userId}}
    val outgoing=remember(invitations,userId){invitations.filter{it.requester==userId}}
    val invitationByPeer=remember(invitations){seraFirstByKeys(invitations){listOf(it.requester,it.recipient)}}
    selected?.let{hit->SearchResultDetail(token,userId,hit,modifier){selected=null;reload++};return}
    val matches=remember(people,userId,query,view,connected,relations,invitationByPeer){
        val term=query.trim()
        people.filter{it.id!=userId&&(term.isBlank()||listOf(it.name,it.headline,it.location,it.matchedSkills).any{v->v.contains(term,ignoreCase=true)})}
            .filter{when(view){"Connections"->it.id in connected;"Invitations"->it.id in invitationByPeer;"Following"->it.id in relations.follows;"Followers"->it.id in relations.followers;else->it.id !in connected&&it.id !in relations.follows&&it.id !in invitationByPeer}}
            .let{if(view=="Discover")it.sortedByDescending{p->p.matchedSkills.isNotBlank()} else it}
    }
    val teal=MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Column(Modifier.fillMaxWidth().padding(top=8.dp)){Text("Network",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold);Text("Your professional circle.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){listOf("Connections" to connected.size,"Following" to relations.follows.size,"Followers" to relations.followers.size).forEach{(label,count)->Column(Modifier.weight(1f).clickable{view=label;query=""}.padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally){Text(count.toString(),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("Discover","Connections","Invitations","Following","Followers").forEach{v->FilterChip(selected=view==v,onClick={view=v;query=""},label={Text(if(v=="Invitations"&&incoming.isNotEmpty())"$v · ${incoming.size}" else v)})}}
        OutlinedTextField(value=query,onValueChange={query=it.take(100)},label={Text("Search "+view.lowercase())},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(view,style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f));TextButton(onClick={reload++},enabled=!loading){Text("Refresh")}}
        if(savedNetwork)Text("Saved network · checking for updates",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error.isNotBlank()||actionError.isNotBlank())Text(error.ifBlank{actionError},color=MaterialTheme.colorScheme.error)
        LazyColumn(Modifier.weight(1f),state=networkListState,contentPadding=PaddingValues(bottom=16.dp)){
            items(matches,key={it.id}){person->
                val followed=person.id in relations.follows
                val request=invitationByPeer[person.id]
                Column(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        val avatar by produceState<String?>(null,token,person.avatarPath,liveNetwork){value=person.avatarPath?.takeIf{liveNetwork}?.let{path->withContext(Dispatchers.IO){SeraAvatarMemory.get(token,path)?:signedPostImage(token,path,"sera-account-private")?.also{SeraAvatarMemory.put(token,path,it)}}}}
                        if(avatar!=null)SeraMediaImage(avatar!!,"Professional photo",128,128,Modifier.size(48.dp).clip(CircleShape),accessToken=token) else Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.secondaryContainer,CircleShape),contentAlignment=Alignment.Center){Text(person.name.take(1),color=teal,fontWeight=FontWeight.Bold)}
                        Column(Modifier.weight(1f).clickable{selected=SearchHit(person.id,"People",person.name,person.headline)},verticalArrangement=Arrangement.spacedBy(3.dp)){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){Text(person.name,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f,fill=false));if(person.identityVerified)SeraIdentityBadge()};if(person.headline.isNotBlank())Text(person.headline,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis);if(view=="Discover"&&person.matchedSkills.isNotBlank())Text("Shared skills: "+person.matchedSkills,style=MaterialTheme.typography.labelSmall,color=teal,maxLines=2,overflow=TextOverflow.Ellipsis)}
                        if(person.id in connected||followed||person.id in relations.followers)TextButton(onClick={selected=SearchHit(person.id,"People",person.name,person.headline)}){Text("View")}else if(request==null)OutlinedButton(onClick={perform(person.id){requestSeraConnection(token,userId,person.id)}},enabled=actionPeer==null&&liveNetwork){Text("Connect")}
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        if(request!=null&&request.recipient==userId){Button(onClick={perform(request.id){resolveSeraConnection(token,request,userId,"accepted")}},enabled=actionPeer==null&&liveNetwork){Text("Accept")};TextButton(onClick={perform(request.id){resolveSeraConnection(token,request,userId,"declined")}},enabled=actionPeer==null&&liveNetwork){Text("Decline")}}
                        else if(request!=null&&request.requester==userId)TextButton(onClick={perform(request.id){resolveSeraConnection(token,request,userId,"withdrawn")}},enabled=actionPeer==null&&liveNetwork){Text("Withdraw invitation")}
                        else TextButton(onClick={perform(person.id){changeSeraFollow(token,userId,person.id,!followed)}},enabled=actionPeer==null&&liveNetwork){Text(if(followed)"Unfollow" else "Follow")}
                    }
                }
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant,thickness=.7.dp)
            }
            if(matches.isEmpty()&&!loading&&error.isBlank())item{Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally){Text(if(view=="Invitations")"You're all caught up" else "No professionals here yet",style=MaterialTheme.typography.titleMedium);TextButton(onClick={view="Discover";query=""}){Text("Discover people")}}}
        }
    }
}
