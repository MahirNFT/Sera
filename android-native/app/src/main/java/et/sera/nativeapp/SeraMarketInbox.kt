package et.sera.nativeapp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

private data class MarketThread(val id:String,val title:String,val buyer:String,val seller:String)
private data class MarketMessage(val id:String,val sender:String,val body:String)
private const val threadFields="id,listing_title,buyer_id,seller_id"
private fun threadRow(row:JSONObject)=MarketThread(row.getString("id"),row.getString("listing_title"),row.getString("buyer_id"),row.getString("seller_id"))

/** A unique listing/buyer pair makes opening a conversation safe to retry. */
internal fun openMarketThread(token:String,userId:String,item:SeraMarketItem):String?=runCatching{
    val listing=UUID.fromString(item.id)
    val buyer=UUID.fromString(userId)
    val seller=UUID.fromString(item.ownerId)
    require(buyer!=seller&&item.status=="active")
    fun existing():String?=marketRequest(token,"sera_market_threads?select=id&listing_id=eq."+listing+"&buyer_id=eq."+buyer+"&limit=1").optJSONObject(0)?.optString("id")?.takeIf{it.isNotBlank()}
    existing()?:run {
        runCatching{marketRequest(token,"sera_market_threads?select=id","POST",JSONObject().put("listing_id",listing.toString()).put("seller_id",seller.toString()).put("listing_title",item.title))}
        existing()
    }
}.getOrNull()

private fun readThreads(token:String):List<MarketThread>{
    val rows=marketRequest(token,"sera_market_threads?select="+threadFields+"&order=created_at.desc&limit=60")
    return (0 until rows.length()).map{threadRow(rows.getJSONObject(it))}
}
private fun readThread(token:String,id:String):MarketThread?=
    marketRequest(token,"sera_market_threads?select="+threadFields+"&id=eq."+UUID.fromString(id)+"&limit=1").optJSONObject(0)?.let(::threadRow)
private fun readMessages(token:String,id:String):List<MarketMessage>{
    val rows=marketRequest(token,"sera_market_messages?select=id,sender_id,body&thread_id=eq."+UUID.fromString(id)+"&order=created_at.desc,id.desc&limit=60")
    return (0 until rows.length()).map{rows.getJSONObject(it).let{r->MarketMessage(r.getString("id"),r.getString("sender_id"),r.getString("body"))}}
}
private fun sendMarketMessage(token:String,userId:String,threadId:String,messageId:String,body:String):Boolean=runCatching{
    val id=UUID.fromString(messageId)
    val thread=UUID.fromString(threadId)
    val clean=body.trim()
    require(clean.length in 1..4000)
    runCatching{marketRequest(token,"sera_market_messages?select=id","POST",JSONObject().put("id",id.toString()).put("thread_id",thread.toString()).put("body",clean))}
    val row=marketRequest(token,"sera_market_messages?select=id,sender_id,body&thread_id=eq."+thread+"&id=eq."+id+"&limit=1").optJSONObject(0)
    row!=null&&row.optString("sender_id")==userId&&row.optString("body")==clean
}.getOrDefault(false)

@Composable internal fun SeraMarketInbox(token:String,userId:String,threadId:String?,onThread:(String?)->Unit,onClose:()->Unit,modifier:Modifier=Modifier){
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var threads by remember(token,userId){mutableStateOf<List<MarketThread>>(emptyList())}
    var loading by remember(token,userId){mutableStateOf(true)}
    var failed by remember(token,userId){mutableStateOf(false)}
    var reload by remember(token,userId){mutableIntStateOf(0)}
    BackHandler{if(threadId!=null)onThread(null)else onClose()}
    if(threadId!=null){
        SeraMarketThreadScreen(token,userId,threadId,onBack={onThread(null)},modifier=modifier)
        return
    }
    LaunchedEffect(token,userId,reload){
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            while(true){
                val result=withContext(Dispatchers.IO){runCatching{readThreads(token)}}
                threads=result.getOrDefault(emptyList());failed=result.isFailure;loading=false
                delay(10000)
            }
        }
    }
    Column(modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        TextButton(onClick=onClose){Text(opText("Back to Marketplace","ወደ ገበያ ተመለስ","Gara Gabaa deebi'i"))}
        Text(opText("Marketplace chats","የገበያ ውይይቶች","Haasawa gabaa"),style=MaterialTheme.typography.headlineSmall)
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(failed){
            Text(opText("Could not load conversations.","ውይይቶችን መጫን አልተቻለም።","Haasawa fe'uun hin danda'amne."),color=MaterialTheme.colorScheme.error)
            TextButton(onClick={reload++}){Text(opText("Retry","እንደገና ሞክር","Irra deebi'i"))}
        }else if(!loading&&threads.isEmpty())Text(opText("No Marketplace conversations yet.","የገበያ ውይይቶች ገና የሉም።","Haasawni gabaa hin jiru."))
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
            items(threads,key={it.id}){thread->
                ElevatedCard(onClick={onThread(thread.id)},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp)){
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(thread.title,style=MaterialTheme.typography.titleMedium)
                        Text(if(thread.buyer==userId)opText("Seller conversation","ከሻጩ ጋር","Haasawa gurguraa")else opText("Buyer conversation","ከገዢው ጋር","Haasawa bitataa"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable private fun SeraMarketThreadScreen(token:String,userId:String,id:String,onBack:()->Unit,modifier:Modifier){
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var thread by remember(token,userId,id){mutableStateOf<MarketThread?>(null)}
    var messages by remember(token,userId,id){mutableStateOf<List<MarketMessage>>(emptyList())}
    var loading by remember(token,userId,id){mutableStateOf(true)}
    var failed by remember(token,userId,id){mutableStateOf(false)}
    var reload by remember(token,userId,id){mutableIntStateOf(0)}
    var draft by rememberSaveable(userId,id){mutableStateOf("")}
    var messageId by rememberSaveable(userId,id){mutableStateOf(UUID.randomUUID().toString())}
    var sending by remember(token,userId,id){mutableStateOf(false)}
    var sendError by remember(token,userId,id){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val listState=rememberLazyListState()
    LaunchedEffect(token,userId,id,reload){
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            while(true){
                val result=withContext(Dispatchers.IO){runCatching{
                    val t=readThread(token,id)
                    if(t==null) null else t to readMessages(token,id)
                }}
                val data=result.getOrNull()
                thread=data?.first;messages=data?.second.orEmpty()
                failed=data==null;loading=false
                delay(6000)
            }
        }
    }
    Column(modifier.fillMaxSize().imePadding().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        TextButton(onClick=onBack,enabled=!sending){Text(opText("Back","ተመለስ","Deebi'i"))}
        Text(thread?.title?:opText("Conversation","ውይይት","Haasawa"),style=MaterialTheme.typography.headlineSmall)
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(failed){
            Text(opText("Conversation unavailable or access has changed.","ውይይቱ አይገኝም ወይም ፈቃድ ተቀይሯል።","Haasawni hin jiru ykn hayyamni jijjiirame."),color=MaterialTheme.colorScheme.error)
            TextButton(onClick={reload++}){Text(opText("Retry","እንደገና ሞክር","Irra deebi'i"))}
        }
        LazyColumn(state=listState,modifier=Modifier.weight(1f).fillMaxWidth(),reverseLayout=true,verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(vertical=8.dp)){
            items(messages,key={it.id}){message->
                val own=message.sender==userId
                Row(Modifier.fillMaxWidth(),horizontalArrangement=if(own)Arrangement.End else Arrangement.Start){
                    Text(message.body,modifier=Modifier.widthIn(max=300.dp).background(if(own)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(18.dp)).padding(horizontal=14.dp,vertical=10.dp),
                        color=if(own)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if(thread!=null){
            if(sendError)Text(opText("Message not confirmed. Retry to send the same message.","መልእክቱ አልተረጋገጠም። እንደገና ይሞክሩ።","Ergaan hin mirkanoofne. Irra deebi'i."),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(draft,{if(it!=draft){draft=it.take(4000);messageId=UUID.randomUUID().toString();sendError=false}},modifier=Modifier.weight(1f),enabled=!sending&&!sendError,shape=SeraInputShape,textStyle=seraInputTextStyle(),maxLines=4,label={Text(opText("Message","መልእክት","Ergaa"))})
                Button(onClick={sending=true;sendError=false;scope.launch{
                    val ok=withContext(Dispatchers.IO){sendMarketMessage(token,userId,id,messageId,draft)}
                    sending=false
                    if(ok){draft="";messageId=UUID.randomUUID().toString();reload++;listState.scrollToItem(0)}else sendError=true
                }},enabled=!sending&&!failed&&draft.trim().isNotBlank()){
                    Text(if(sending)opText("Sending…","በመላክ ላይ…","Ergaa…")else if(sendError)opText("Retry","ይሞክሩ","Yaali")else opText("Send","ላክ","Ergi"))
                }
            }
            if(sendError)TextButton(onClick={draft="";messageId=UUID.randomUUID().toString();sendError=false}){Text(opText("Discard unconfirmed draft","ያልተረጋገጠ ረቂቅ አስወግድ","Wixinee hin mirkanoofne haqi"))}
            Spacer(Modifier.height(6.dp))
        }
    }
}
