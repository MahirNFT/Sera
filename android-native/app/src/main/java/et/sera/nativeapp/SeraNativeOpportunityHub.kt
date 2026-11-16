package et.sera.nativeapp

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import java.util.UUID
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// New destination content only. The existing dock, header and Jobs route stay unchanged.
@Composable internal fun SeraNativeOpportunityHub(token:String,userId:String,modifier:Modifier=Modifier) {
    var marketplace by rememberSaveable(userId) { mutableStateOf(false) }
    key(userId) {
    val holder=rememberSaveableStateHolder()
    BackHandler(enabled=marketplace){marketplace=false}
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=!marketplace,onClick={marketplace=false},label={Text(opText("Jobs","ሥራዎች","Hojiiwwan"))},modifier=Modifier.weight(1f))
            FilterChip(selected=marketplace,onClick={marketplace=true},label={Text(opText("Marketplace","ገበያ","Gabaa"))},modifier=Modifier.weight(1f))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            holder.SaveableStateProvider(userId+if(marketplace) ":market" else ":jobs") {
                if(marketplace) SeraMarketCatalog(token,userId,Modifier.fillMaxSize())
                else SeraNativeJobs(token,userId,Modifier.fillMaxSize())
            }
        }
    }
    }
}

@Composable internal fun opText(en:String,am:String,om:String):String =
    when(LocalConfiguration.current.locales[0].language){"am"->am;"om"->om;else->en}

internal data class SeraMarketItem(val id:String,val title:String,val description:String,val category:String,val location:String,val priceEtb:Long,val status:String="active",val ownerId:String="",val photoExpected:Boolean=false)
internal fun marketMatches(item:SeraMarketItem,query:String,category:String):Boolean =
    (category=="all"||item.category==category) &&
    (query.isBlank()||listOf(item.title,item.description,item.location).any{it.contains(query.trim(),ignoreCase=true)})

// Authenticated PostgREST access. No service key, no fabricated listings.
internal fun marketRequest(token:String,path:String,method:String="GET",body:JSONObject?=null):JSONArray {
    require(token.isNotBlank()&&BuildConfig.SUPABASE_URL.isNotBlank()&&BuildConfig.SUPABASE_ANON_KEY.isNotBlank())
    val connection=URL(BuildConfig.SUPABASE_URL.trimEnd('/')+"/rest/v1/"+path).openConnection() as HttpURLConnection
    try {
        connection.requestMethod=method
        connection.instanceFollowRedirects=false
        connection.connectTimeout=12000;connection.readTimeout=15000
        connection.setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY)
        connection.setRequestProperty("Authorization","Bearer "+token)
        connection.setRequestProperty("Accept","application/json")
        if(body!=null){
            connection.setRequestProperty("Content-Type","application/json")
            connection.setRequestProperty("Prefer","return=representation")
            connection.doOutput=true
            connection.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
        }
        check(connection.responseCode in 200..299)
        val response=connection.inputStream.bufferedReader().use{it.readText()}
        return if(response.isBlank())JSONArray() else JSONArray(response)
    } finally {connection.disconnect()}
}
private val marketFields="id,title,description,category,location,price_etb,status,owner_id,photo_expected"
private fun marketRows(token:String,userId:String,mine:Boolean,savedOnly:Boolean=false):Result<List<SeraMarketItem>> = runCatching {
    val savedIds=if(savedOnly)marketSavedIds(token,userId) else emptyList()
    if(savedOnly&&savedIds.isEmpty())return@runCatching emptyList()
    val filter=if(mine)"owner_id=eq."+UUID.fromString(userId) else "status=eq.active"+(if(savedOnly)"&id=in.("+savedIds.joinToString(",")+")" else "")
    val array=marketRequest(token,"sera_market_listings?select="+marketFields+"&"+filter+"&order=created_at.desc&limit=60")
    (0 until array.length()).map { i -> array.getJSONObject(i).let { o ->
        SeraMarketItem(o.getString("id"),o.getString("title"),o.optString("description"),o.getString("category"),o.optString("location"),o.getLong("price_etb"),o.getString("status"),o.optString("owner_id"),o.optBoolean("photo_expected"))
    }}
}
private fun marketSavedIds(token:String,userId:String):List<String>{
    val rows=marketRequest(token,"sera_market_saved?select=listing_id&member_id=eq."+UUID.fromString(userId)+"&order=created_at.desc&limit=60")
    return (0 until rows.length()).map{UUID.fromString(rows.getJSONObject(it).getString("listing_id")).toString()}
}
private fun marketIsSaved(token:String,userId:String,id:String):Boolean =
    marketRequest(token,"sera_market_saved?select=listing_id&member_id=eq."+UUID.fromString(userId)+"&listing_id=eq."+UUID.fromString(id)+"&limit=1").length()>0
private fun setMarketSaved(token:String,userId:String,id:String,save:Boolean):Boolean=runCatching{
    val member=UUID.fromString(userId);val listing=UUID.fromString(id)
    if(save){
        runCatching{marketRequest(token,"sera_market_saved?select=listing_id","POST",JSONObject().put("listing_id",listing.toString()))}
    }else{
        runCatching{marketRequest(token,"sera_market_saved?member_id=eq."+member+"&listing_id=eq."+listing,"DELETE")}
    }
    // Verify authoritative state, including lost response and duplicate retry.
    marketIsSaved(token,userId,id)==save
}.getOrDefault(false)

internal fun validMarketDraft(title:String,description:String,category:String,location:String,price:Long?):Boolean =
    title.trim().length in 3..160 && description.trim().length in 3..4000 &&
    category in listOf("product","service","digital") && location.trim().length in 2..160 &&
    price!=null && price in 0L..1000000000L

private fun submitMarket(token:String,id:String,title:String,description:String,category:String,location:String,price:Long,photoExpected:Boolean=false):Boolean {
    val body=JSONObject().put("id",id).put("title",title.trim()).put("description",description.trim()).put("category",category).put("location",location.trim()).put("price_etb",price).put("photo_expected",photoExpected)
    return try {
        marketRequest(token,"sera_market_listings?select="+marketFields,"POST",body).optJSONObject(0)?.optString("id")==id
    } catch (_:Exception) {
        // A timeout may follow a committed insert. Confirm the same id; never create a second listing.
        runCatching {
            val row=marketRequest(token,"sera_market_listings?select="+marketFields+"&id=eq."+UUID.fromString(id)).optJSONObject(0)
            row!=null&&row.optString("title")==title.trim()&&row.optString("description")==description.trim()&&row.optString("category")==category&&row.optString("location")==location.trim()&&row.optLong("price_etb")==price&&row.optBoolean("photo_expected")==photoExpected
        }.getOrDefault(false)
    }
}

internal val marketReportReasons=listOf("fraud","prohibited","misleading","abuse","other")
internal fun validMarketReport(reason:String,details:String):Boolean =
    reason in marketReportReasons && details.length<=1000

// Reports are write-only for members. Request minimal return, not representation.
private fun reportMarket(token:String,id:String,reason:String,details:String):Int {
    if(token.isBlank()||!validMarketReport(reason,details))return 0
    var connection:HttpURLConnection?=null
    return try{
        val listing=UUID.fromString(id).toString()
        connection=(URL(BuildConfig.SUPABASE_URL.trimEnd('/')+"/rest/v1/sera_market_reports").openConnection() as HttpURLConnection).apply{
            requestMethod="POST";connectTimeout=12000;readTimeout=15000;doOutput=true
            setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Authorization","Bearer "+token)
            setRequestProperty("Content-Type","application/json")
            setRequestProperty("Prefer","return=minimal")
        }
        val body=JSONObject().put("listing_id",listing).put("reason",reason).put("details",details.trim())
        connection.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
        connection.responseCode
    }catch(_:Exception){0}finally{connection?.disconnect()}
}

@Composable private fun marketReportLabel(reason:String):String=when(reason){
    "fraud"->opText("Suspected scam","የማጭበርበር ጥርጣሬ","Shakkii gowwoomsaa")
    "prohibited"->opText("Prohibited item","የተከለከለ እቃ","Meeshaa dhorkame")
    "misleading"->opText("Misleading information","አሳሳች መረጃ","Odeeffannoo dogoggorsaa")
    "abuse"->opText("Abuse or harassment","ጥቃት ወይም ትንኮሳ","Miidhaa ykn doorsisa")
    else->opText("Other","ሌላ","Kan biraa")
}

@Composable private fun SeraMarketCatalog(token:String,userId:String,modifier:Modifier=Modifier) {
    var query by rememberSaveable(userId){mutableStateOf("")}
    var category by rememberSaveable(userId){mutableStateOf("all")}
    var mine by rememberSaveable(userId){mutableStateOf(false)}
    var savedOnly by rememberSaveable(userId){mutableStateOf(false)}
    var chatOpen by rememberSaveable(userId){mutableStateOf(false)}
    var threadId by rememberSaveable(userId){mutableStateOf<String?>(null)}
    var openingChat by remember(userId,token){mutableStateOf(false)}
    var chatError by remember(userId,token){mutableStateOf(false)}
    var rows by remember(userId,token,mine,savedOnly){mutableStateOf<List<SeraMarketItem>>(emptyList())}
    var loading by remember(userId,token,mine,savedOnly){mutableStateOf(true)}
    var failed by remember(userId,token,mine,savedOnly){mutableStateOf(false)}
    var reload by remember(userId,token){mutableIntStateOf(0)}
    var selected by remember(userId,token,mine,savedOnly){mutableStateOf<SeraMarketItem?>(null)}
    var creating by rememberSaveable(userId){mutableStateOf(false)}
    var notice by remember(userId,token){mutableStateOf(false)}
    var closing by remember(userId,token){mutableStateOf(false)}
    var actionError by remember(userId,token){mutableStateOf(false)}
    var reporting by remember(userId,token){mutableStateOf(false)}
    var reportReason by remember(userId,token){mutableStateOf("")}
    var reportDetails by remember(userId,token){mutableStateOf("")}
    var reportBusy by remember(userId,token){mutableStateOf(false)}
    var reportResult by remember(userId,token){mutableIntStateOf(0)}
    var saved by remember(userId,token){mutableStateOf<Boolean?>(null)}
    var saving by remember(userId,token){mutableStateOf(false)}
    var saveError by remember(userId,token){mutableStateOf(false)}
    var saveReload by remember(userId,token){mutableIntStateOf(0)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(userId,token,selected?.id,saveReload){
        saved=null;saveError=false
        val item=selected
        if(item!=null&&item.status=="active"&&item.ownerId!=userId){
            val state=withContext(Dispatchers.IO){runCatching{marketIsSaved(token,userId,item.id)}}
            saved=state.getOrNull();saveError=state.isFailure
        }
    }
    LaunchedEffect(userId,token,mine,savedOnly,reload){
        loading=true;failed=false
        val result=withContext(Dispatchers.IO){marketRows(token,userId,mine,savedOnly)}
        rows=result.getOrDefault(emptyList());failed=result.isFailure;loading=false
    }
    if(chatOpen){
        SeraMarketInbox(token,userId,threadId,onThread={threadId=it},onClose={chatOpen=false;threadId=null},modifier=modifier)
        return
    }
    val labels=listOf("all" to opText("All","ሁሉም","Hunda"),"product" to opText("Products","ምርቶች","Oomishaalee"),"service" to opText("Services","አገልግሎቶች","Tajaajiloota"),"digital" to opText("Digital","ዲጂታል","Dijitaalaa"))
    val visible=remember(rows,query,category){rows.filter{marketMatches(it,query,category)}}
    Column(modifier.padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            Text(opText("Marketplace","ገበያ","Gabaa"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Button(onClick={creating=true},enabled=token.isNotBlank()&&!failed&&!loading,colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.primary),shape=RoundedCornerShape(18.dp)){
                Text(opText("+ Sell","+ ሽያጭ","+ Gurguri"))
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(selected=!mine&&!savedOnly,onClick={mine=false;savedOnly=false;notice=false},label={Text(opText("Discover","አስስ","Sakatta'i"))})
            FilterChip(selected=mine,onClick={mine=true;savedOnly=false},label={Text(opText("My listings","የእኔ ማስታወቂያዎች","Tarree koo"))})
            FilterChip(selected=savedOnly,onClick={mine=false;savedOnly=true;notice=false},label={Text(opText("Saved","የተቀመጡ","Olkaa\u0027aman"))})
            FilterChip(selected=false,onClick={chatOpen=true;threadId=null},label={Text(opText("Chats","ውይይቶች","Haasawa"))})
        }
        if(notice)Text(opText("Submitted for review. Your listing is not public yet.","ለግምገማ ቀርቧል። ገና ለሕዝብ አልታተመም።","Mirkaneessaaf ergame. Ammatti ummataaf hin mul'atu."),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(query,{query=it.take(100)},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=SeraInputShape,textStyle=seraInputTextStyle(),label={Text(opText("Search listings","ማስታወቂያዎችን ፈልግ","Tarree barbaadi"))})
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            labels.forEach{(id,label)->FilterChip(selected=category==id,onClick={category=id},label={Text(label)})}
        }
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(failed){
            Text(opText("Marketplace is not available yet. Try again later.","ገበያው ገና አልተዘጋጀም። ቆይተው ይሞክሩ።","Gabaan amma hin banamne. Booda yaali."),color=MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick={reload++}){Text(opText("Retry","እንደገና ሞክር","Irra deebi'i"))}
        }else if(!loading&&visible.isEmpty()){
            Text(if(savedOnly)opText("No available saved listings yet.","የተቀመጡ ማስታወቂያዎች ገና የሉም።","Tarreewwan olkaa\u0027aman hin jiran.")else opText("No matching listings yet.","የሚዛመድ ማስታወቂያ ገና የለም።","Tarreen walsimu hin jiru."))
        }
        LazyVerticalGrid(GridCells.Fixed(2),Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=16.dp)){
            items(visible,key={it.id}){item->
                ElevatedCard(onClick={selected=item;actionError=false;chatError=false;reporting=false;reportReason="";reportDetails="";reportResult=0},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp)){
                    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Box(Modifier.fillMaxWidth().height(104.dp).background(MaterialTheme.colorScheme.secondaryContainer),contentAlignment=Alignment.Center){
                            Icon(when(item.category){"service"->Icons.Outlined.Build;"digital"->Icons.Outlined.Devices;else->Icons.Outlined.ShoppingBag},contentDescription=null,tint=MaterialTheme.colorScheme.onSecondaryContainer,modifier=Modifier.size(36.dp))
                            SeraMarketCover(token,item,Modifier.fillMaxSize())
                        }
                        Column(Modifier.padding(start=12.dp,end=12.dp,bottom=12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                            Text(item.title,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                            Text(item.location,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(item.priceEtb.toString()+" ETB",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                            if(mine)Text(marketStatus(item.status),style=MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
    if(creating)MarketSellerSheet(token,userId,onClose={creating=false},onSubmitted={creating=false;mine=true;savedOnly=false;query="";category="all";notice=true;reload++})
    selected?.let{item->
        SeraSignatureSheet(onDismissRequest={if(!closing&&!reportBusy&&!saving&&!openingChat)selected=null},canDismiss=!closing&&!reportBusy&&!saving&&!openingChat){
            Column(Modifier.fillMaxWidth().heightIn(max=620.dp).verticalScroll(rememberScrollState()).padding(22.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(item.title,style=MaterialTheme.typography.headlineSmall)
                Text(item.priceEtb.toString()+" ETB",color=MaterialTheme.colorScheme.primary)
                Text(item.location);Text(item.description)
                if(item.photoExpected) Box(Modifier.fillMaxWidth().height(240.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(16.dp)),contentAlignment=Alignment.Center){SeraMarketCover(token,item,Modifier.fillMaxSize(),ContentScale.Fit)}
                if(mine&&item.status=="pending"&&item.photoExpected&&item.ownerId==userId) MarketPendingCoverUpload(token,userId,item.id,onUploaded={reload++})
                if(mine)Text(marketStatus(item.status))
                if(actionError)Text(opText("Unable to close listing. Retry.","መዝጋት አልተቻለም። ይሞክሩ።","Cufuun hin danda'amne. Irra deebi'i."),color=MaterialTheme.colorScheme.error)
                if(mine&&item.status in listOf("pending","active"))Button(onClick={closing=true;actionError=false;scope.launch{
                    val ok=withContext(Dispatchers.IO){runCatching{marketRequest(token,"sera_market_listings?id=eq."+UUID.fromString(item.id)+"&select=id,status","PATCH",JSONObject().put("status","closed")).optJSONObject(0)?.optString("status")=="closed"}.getOrDefault(false)}
                    closing=false;if(ok){selected=null;reload++}else actionError=true
                }},enabled=!closing,modifier=Modifier.fillMaxWidth()){Text(opText("Close listing","ማስታወቂያውን ዝጋ","Tarree cufi"))}
                if(!mine&&item.status=="active"&&item.ownerId.isNotBlank()&&item.ownerId!=userId){
                    Button(onClick={openingChat=true;chatError=false;scope.launch{
                        val opened=withContext(Dispatchers.IO){openMarketThread(token,userId,item)}
                        openingChat=false
                        if(opened!=null){selected=null;threadId=opened;chatOpen=true}else chatError=true
                    }},enabled=!openingChat&&!saving&&!reportBusy,modifier=Modifier.fillMaxWidth()){
                        Text(if(openingChat)opText("Opening…","በመክፈት ላይ…","Banaa jira…")else opText("Message seller","ለሻጩ መልእክት ላክ","Gurguraaf ergaa ergi"))
                    }
                    if(chatError)Text(opText("Conversation unavailable. Please retry.","ውይይት መክፈት አልተቻለም። ይሞክሩ።","Haasawni hin banamne. Irra deebi'i."),color=MaterialTheme.colorScheme.error)

                    val isSaved=saved
                    if(isSaved!=null)OutlinedButton(onClick={saving=true;saveError=false;scope.launch{
                        val ok=withContext(Dispatchers.IO){setMarketSaved(token,userId,item.id,!isSaved)}
                        saving=false
                        if(ok){saved=!isSaved;if(savedOnly&&isSaved){selected=null;reload++}}else saveError=true
                    }},enabled=!saving&&!reportBusy,modifier=Modifier.fillMaxWidth()){
                        Text(if(saving)opText("Saving…","በማስቀመጥ ላይ…","Olkaa\u0027amaa…")else if(isSaved)opText("Remove from saved","ከተቀመጡት አስወግድ","Olkaa\u0027ame keessaa haqi")else opText("Save listing","ማስታወቂያ አስቀምጥ","Tarree olkaa\u0027i"))
                    }
                    if(saveError){Text(opText("Could not update saved listing.","ማስታወቂያውን ማስቀመጥ አልተቻለም።","Tarree olkaa\u0027uun hin danda\u0027amne."),color=MaterialTheme.colorScheme.error)
                        TextButton(onClick={saveReload++},enabled=!saving){Text(opText("Retry","እንደገና ሞክር","Irra deebi\u0027i"))}
                    }

                    if(reportResult==1) Text(opText("Report received. Thank you.","ሪፖርትዎ ደርሷል። እናመሰግናለን።","Gabaasni kee gaheera. Galatoomi."),color=MaterialTheme.colorScheme.primary)
                    else if(!reporting) TextButton(onClick={reporting=true},modifier=Modifier.fillMaxWidth()){Text(opText("Report listing","ማስታወቂያውን ሪፖርት አድርግ","Tarree gabaasi"),color=MaterialTheme.colorScheme.error)}
                    else {
                        HorizontalDivider()
                        Text(opText("Why are you reporting this listing?","ለምን ይህን ማስታወቂያ ሪፖርት ያደርጋሉ?","Maaliif tarree kana gabaasta?"),style=MaterialTheme.typography.titleMedium)
                        marketReportReasons.forEach{reason->
                            Row(verticalAlignment=Alignment.CenterVertically){
                                RadioButton(selected=reportReason==reason,onClick={reportReason=reason},enabled=!reportBusy)
                                Text(marketReportLabel(reason))
                            }
                        }
                        OutlinedTextField(reportDetails,{reportDetails=it.take(1000)},enabled=!reportBusy,shape=SeraInputShape,textStyle=seraInputTextStyle(),label={Text(opText("Optional details","አማራጭ ዝርዝር","Ibsa dabalataa"))},modifier=Modifier.fillMaxWidth(),minLines=3)
                        Text(opText("Reports are private and reviewed by moderators.","ሪፖርቶች የግል ናቸው፤ በገምጋሚዎች ይታያሉ።","Gabaasni iccitii dha; ilaaltotaan ilaalama."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        if(reportResult==2)Text(opText("Could not submit your report. Try again.","ሪፖርትዎ አልተላከም። ይሞክሩ።","Gabaasni hin ergamne. Irra deebi'i."),color=MaterialTheme.colorScheme.error)
                        Button(onClick={reportBusy=true;reportResult=0;scope.launch{
                            val code=withContext(Dispatchers.IO){reportMarket(token,item.id,reportReason,reportDetails)}
                            reportBusy=false
                            if(code in 200..299||code==409){reportResult=1;reporting=false;reportDetails=""}else reportResult=2
                        }},enabled=!reportBusy&&validMarketReport(reportReason,reportDetails),modifier=Modifier.fillMaxWidth()){
                            Text(if(reportBusy)opText("Sending…","በመላክ ላይ…","Ergamaa jira…")else opText("Send report","ሪፖርት ላክ","Gabaasa ergi"))
                        }
                        TextButton(onClick={reporting=false;reportDetails="";reportReason="";reportResult=0},enabled=!reportBusy){Text(opText("Cancel","ሰርዝ","Haqi"))}
                    }
                }
                OutlinedButton(onClick={selected=null},enabled=!closing&&!reportBusy&&!saving&&!openingChat,modifier=Modifier.fillMaxWidth()){Text(opText("Back","ተመለስ","Deebi'i"))}
            }
        }
    }
}
@Composable private fun marketStatus(status:String)=when(status){
    "pending"->opText("Pending review","በግምገማ ላይ","Mirkaneessa eega")
    "active"->opText("Active","ንቁ","Hojii irra jira")
    "closed"->opText("Closed","ተዘግቷል","Cufame")
    else->opText("Rejected","ውድቅ ተደርጓል","Didame")
}
@Composable private fun MarketSellerSheet(token:String,userId:String,onClose:()->Unit,onSubmitted:()->Unit){
    var id by rememberSaveable(userId){mutableStateOf(UUID.randomUUID().toString())}
    var title by rememberSaveable(userId){mutableStateOf("")}
    var description by rememberSaveable(userId){mutableStateOf("")}
    var category by rememberSaveable(userId){mutableStateOf("product")}
    var location by rememberSaveable(userId){mutableStateOf("")}
    var price by rememberSaveable(userId){mutableStateOf("")}
    var consent by remember(userId){mutableStateOf(false)}
    var busy by remember(userId){mutableStateOf(false)}
    var error by remember(userId){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    var photo by remember(userId){mutableStateOf<ByteArray?>(null)}
    var photoBusy by remember(userId){mutableStateOf(false)}
    var photoError by remember(userId){mutableStateOf(false)}
    var listingSubmitted by rememberSaveable(userId){mutableStateOf(false)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null){photoBusy=true;photoError=false;scope.launch{
            val data=withContext(Dispatchers.IO){runCatching{prepareMarketCover(context,uri)}.getOrNull()}
            photoBusy=false;if(data!=null)photo=data else photoError=true
        }}
    }
    val amount=price.toLongOrNull()
    val valid=validMarketDraft(title,description,category,location,amount)
    SeraSignatureSheet(onDismissRequest={if(!busy)onClose()},canDismiss=!busy){
        Column(Modifier.fillMaxWidth().heightIn(max=720.dp).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(opText("Sell on Sera","በSera ይሽጡ","Sera irratti gurguri"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Text(opText("Listings are reviewed before publication.","ማስታወቂያዎች ከህትመት በፊት ይገመገማሉ።","Tarreewwan maxxanfamuu dura ni ilaalamu."),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(title,{title=it.take(160)},enabled=!busy,label={Text(opText("Listing title","የማስታወቂያ ርዕስ","Mata duree tarree"))},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=SeraInputShape,textStyle=seraInputTextStyle())
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("product" to opText("Product","ምርት","Oomisha"),"service" to opText("Service","አገልግሎት","Tajaajila"),"digital" to opText("Digital","ዲጂታል","Dijitaalaa")).forEach{(key,label)->FilterChip(selected=category==key,onClick={category=key},enabled=!busy,label={Text(label)})}
            }
            OutlinedTextField(location,{location=it.take(160)},enabled=!busy,label={Text(opText("City or location","ከተማ ወይም ቦታ","Magaalaa ykn bakka"))},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=SeraInputShape,textStyle=seraInputTextStyle())
            OutlinedTextField(price,{price=it.filter{c->c in '0'..'9'}.take(10)},enabled=!busy,label={Text(opText("Price (ETB)","ዋጋ (ብር)","Gatii (ETB)"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,modifier=Modifier.fillMaxWidth(),shape=SeraInputShape,textStyle=seraInputTextStyle())
            OutlinedTextField(description,{description=it.take(4000)},enabled=!busy,label={Text(opText("Description","መግለጫ","Ibsa"))},minLines=4,modifier=Modifier.fillMaxWidth(),shape=SeraInputShape,textStyle=seraInputTextStyle())
            if(photo!=null){
                val preview=remember(photo){photo?.let{BitmapFactory.decodeByteArray(it,0,it.size)}}
                preview?.let{Image(it.asImageBitmap(),opText("Cover photo","የሽፋን ፎቶ","Suuraa"),Modifier.fillMaxWidth().height(180.dp),contentScale=ContentScale.Fit)}
                TextButton(onClick={photo=null},enabled=!busy&&!listingSubmitted&&!photoBusy){Text(opText("Remove photo","ፎቶ አስወግድ","Suuraa haqi"))}
            }
            OutlinedButton(onClick={picker.launch("image/*")},enabled=!busy&&!photoBusy,modifier=Modifier.fillMaxWidth()){Text(if(photoBusy)opText("Preparing photo…","ፎቶ በመዘጋጀት ላይ…","Suuraa qopheessaa…")else opText("Choose cover photo","የሽፋን ፎቶ ይምረጡ","Suuraa filadhu"))}
            if(photoError)Text(opText("Could not prepare the photo. Choose another image.","ፎቶው አልተዘጋጀም። ሌላ ይምረጡ።","Suuraan hin qophoofne. Kan biraa filadhu."),color=MaterialTheme.colorScheme.error)
            if(listingSubmitted)Text(opText("Listing saved as pending. Finish uploading its cover here or from My listings.","ማስታወቂያው ተቀምጧል። ፎቶውን እዚህ ወይም በየእኔ ማስታወቂያዎች ይላኩ።","Tarreen eegumsa keessa jira. Suuraa asitti ykn Tarree koo keessaa ergi."),color=MaterialTheme.colorScheme.primary)
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked=consent,onCheckedChange={consent=it},enabled=!busy)
                Text(opText("I own or am authorized to offer this item. The details are accurate and legal.","ይህን ለመሸጥ መብት አለኝ። መረጃው ትክክለኛና ሕጋዊ ነው።","Kana dhiheessuuf mirga qaba. Odeeffannoon sirrii fi seera qabeessa dha."),style=MaterialTheme.typography.bodySmall)
            }
            if(error)Text(opText("Submission could not be confirmed. Retry with the same details.","መላኩ አልተረጋገጠም። በተመሳሳይ መረጃ ይሞክሩ።","Ergaan hin mirkanoofne. Odeeffannoo wal fakkaatuun irra deebi'i."),color=MaterialTheme.colorScheme.error)
            Button(onClick={val p=amount?:return@Button;busy=true;error=false;scope.launch{
                val image=photo
                val ok=listingSubmitted||withContext(Dispatchers.IO){submitMarket(token,id,title,description,category,location,p,image!=null)}
                if(ok)listingSubmitted=true
                val coverOk=ok&&(image==null||withContext(Dispatchers.IO){uploadMarketCover(token,userId,id,image)})
                busy=false;if(coverOk)onSubmitted()else error=true
            }},enabled=valid&&consent&&!busy&&!photoBusy&&(!listingSubmitted||photo!=null)&&token.isNotBlank(),modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.primary)){Text(if(busy)opText("Submitting…","በመላክ ላይ…","Ergamaa jira…")else opText("Submit for review","ለግምገማ ላክ","Mirkaneessaaf ergi"))}
            TextButton(onClick={if(listingSubmitted)onSubmitted()else onClose()},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(opText("Cancel","ሰርዝ","Haqi"))}
        }
    }
}

@Composable private fun MarketPendingCoverUpload(token:String,userId:String,listingId:String,onUploaded:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember(token,listingId){mutableStateOf(false)}
    var result by remember(token,listingId){mutableIntStateOf(0)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null){busy=true;result=0;scope.launch{
            val ok=withContext(Dispatchers.IO){runCatching{uploadMarketCover(token,userId,listingId,prepareMarketCover(context,uri))}.getOrDefault(false)}
            busy=false;result=if(ok)1 else 2;if(ok)onUploaded()
        }}
    }
    OutlinedButton(onClick={picker.launch("image/*")},enabled=!busy&&result!=1,modifier=Modifier.fillMaxWidth()){
        Text(if(busy)opText("Uploading…","በመላክ ላይ…","Ergamaa jira…")else opText("Upload pending cover","የሽፋን ፎቶ ላክ","Suuraa ergi"))
    }
    if(result==1)Text(opText("Cover uploaded.","ፎቶው ተልኳል።","Suuraan ergameera."),color=MaterialTheme.colorScheme.primary)
    if(result==2)Text(opText("Upload could not be confirmed. The cover may already exist; retry with the same photo.","መላኩ አልተረጋገጠም። በተመሳሳይ ፎቶ ይሞክሩ።","Ergaan hin mirkanoofne. Suuraa wal fakkaatuun yaali."),color=MaterialTheme.colorScheme.error)
}
