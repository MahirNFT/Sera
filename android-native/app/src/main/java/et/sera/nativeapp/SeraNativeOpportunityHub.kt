package et.sera.nativeapp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
    BackHandler(enabled=marketplace){marketplace=false}
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=!marketplace,onClick={marketplace=false},label={Text(opText("Jobs","ሥራዎች","Hojiiwwan"))},modifier=Modifier.weight(1f))
            FilterChip(selected=marketplace,onClick={marketplace=true},label={Text(opText("Marketplace","ገበያ","Gabaa"))},modifier=Modifier.weight(1f))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if(marketplace) SeraMarketCatalog(token,userId,Modifier.fillMaxSize())
            else SeraNativeJobs(token,userId,Modifier.fillMaxSize())
        }
    }
}

@Composable private fun opText(en:String,am:String,om:String):String =
    when(LocalConfiguration.current.locales[0].language){"am"->am;"om"->om;else->en}

internal data class SeraMarketItem(val id:String,val title:String,val description:String,val category:String,val location:String,val priceEtb:Long)
internal fun marketMatches(item:SeraMarketItem,query:String,category:String):Boolean =
    (category=="all"||item.category==category) &&
    (query.isBlank()||listOf(item.title,item.description,item.location).any{it.contains(query.trim(),ignoreCase=true)})

// Authenticated read only; never substitutes fabricated listings for an unavailable service.
private fun marketRows(token:String):Result<List<SeraMarketItem>> = runCatching {
    require(token.isNotBlank()&&BuildConfig.SUPABASE_URL.isNotBlank()&&BuildConfig.SUPABASE_ANON_KEY.isNotBlank())
    val connection=URL(BuildConfig.SUPABASE_URL.trimEnd('/')+"/rest/v1/sera_market_listings?select=id,title,description,category,location,price_etb&status=eq.active&order=created_at.desc&limit=60").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout=12000;connection.readTimeout=15000
        connection.setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY)
        connection.setRequestProperty("Authorization","Bearer "+token)
        check(connection.responseCode in 200..299)
        val array=JSONArray(connection.inputStream.bufferedReader().use{it.readText()})
        (0 until array.length()).map { i -> array.getJSONObject(i).let { o ->
            SeraMarketItem(o.getString("id"),o.getString("title"),o.optString("description"),o.getString("category"),o.optString("location"),o.getLong("price_etb"))
        }}
    } finally {connection.disconnect()}
}
@Composable private fun SeraMarketCatalog(token:String,userId:String,modifier:Modifier=Modifier) {
    var query by rememberSaveable(userId){mutableStateOf("")}
    var category by rememberSaveable(userId){mutableStateOf("all")}
    var rows by remember(userId,token){mutableStateOf<List<SeraMarketItem>>(emptyList())}
    var loading by remember(userId,token){mutableStateOf(true)}
    var failed by remember(userId,token){mutableStateOf(false)}
    var reload by remember(userId,token){mutableIntStateOf(0)}
    var selected by remember(userId,token){mutableStateOf<SeraMarketItem?>(null)}
    LaunchedEffect(userId,token,reload){
        loading=true;failed=false
        val result=withContext(Dispatchers.IO){marketRows(token)}
        rows=result.getOrDefault(emptyList());failed=result.isFailure;loading=false
    }
    val labels=listOf("all" to opText("All","ሁሉም","Hunda"),"product" to opText("Products","ምርቶች","Oomishaalee"),"service" to opText("Services","አገልግሎቶች","Tajaajiloota"),"digital" to opText("Digital","ዲጂታል","Dijitaalaa"))
    val visible=remember(rows,query,category){rows.filter{marketMatches(it,query,category)}}
    Column(modifier.padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text(opText("Marketplace","ገበያ","Gabaa"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
        OutlinedTextField(query,{query=it.take(100)},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(16.dp),label={Text(opText("Search listings","ማስታወቂያዎችን ፈልግ","Tarree barbaadi"))})
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            labels.forEach{(id,label)->FilterChip(selected=category==id,onClick={category=id},label={Text(label)},modifier=Modifier.weight(1f))}
        }
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(failed){
            Text(opText("Marketplace is not available yet. Try again later.","ገበያው ገና አልተዘጋጀም። ቆይተው ይሞክሩ።","Gabaan amma hin banamne. Booda yaali."),color=MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick={reload++}){Text(opText("Retry","እንደገና ሞክር","Irra deebi'i"))}
        }else if(!loading&&visible.isEmpty()){
            Text(opText("No matching listings yet.","የሚዛመድ ማስታወቂያ ገና የለም።","Tarreen walsimu hin jiru."))
        }
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=16.dp)){
            items(visible,key={it.id}){item->
                ElevatedCard(onClick={selected=item},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp)){
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(item.title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                        Text(item.location,style=MaterialTheme.typography.bodySmall)
                        Text(item.priceEtb.toString()+" ETB",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                    }
                }
            }
        }
    }
    selected?.let{item->
        SeraSignatureSheet(onDismissRequest={selected=null}){
            Column(Modifier.fillMaxWidth().padding(22.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(item.title,style=MaterialTheme.typography.headlineSmall)
                Text(item.priceEtb.toString()+" ETB",color=MaterialTheme.colorScheme.primary)
                Text(item.location);Text(item.description)
                OutlinedButton(onClick={selected=null},modifier=Modifier.fillMaxWidth()){Text(opText("Close","ዝጋ","Cufi"))}
            }
        }
    }
}
