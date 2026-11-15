package et.sera.nativeapp

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class TextSendStage { Saving, Ready, Failed, StorageFailed }
internal data class NativeQueuedText(val id:String,val body:String,val replyId:String?,val createdAt:String,val stage:TextSendStage,val retryAttempt:Int=0,val retryable:Boolean=true){
    fun acknowledged(serverId:String,userId:String)=NativeMessage(serverId,userId,body,"",createdAt,"",emptyList(),replyId.orEmpty(),clientId=id)
}
/** Retry only ambiguous transport failures and explicitly temporary HTTP statuses.
 * The server deduplicates retries by conversation, sender and original client UUID.
 */
internal fun seraTextRetryable(status:Int)=status==0||status==408||status==429||status in 500..599
internal fun seraTextRetryDelay(status:Int,attempt:Int):Long=
    (if(status==429)8000L else 1500L)*(1L shl attempt.coerceIn(0,3))
internal data class SeraTextSendResult(val id:String?,val status:Int)
internal fun sendSeraQueuedText(token:String,conversation:String,p:NativeQueuedText):SeraTextSendResult{
    val payload=org.json.JSONObject().put("p_conversation",conversation).put("p_client_id",p.id)
        .put("p_body",p.body).put("p_reply_to",p.replyId?:org.json.JSONObject.NULL)
    val response=SeraHttp.rest(token,"rpc/sera_send_message_v2","POST",payload)
    val id=response.body?.trim()?.trim('"')?.takeIf{SeraMessageAlerts.validId(it)}
    return SeraTextSendResult(id,if(id==null&&response.status in 200..299)0 else response.status)
}
internal fun messageTimelineKey(m:NativeMessage):String = if(m.clientId.isNotBlank()&&m.clientId!="null") "client-"+m.senderId+"-"+m.clientId else m.id
internal fun mergeAcknowledgedText(server:List<NativeMessage>,acknowledged:List<NativeMessage>):List<NativeMessage>{
    val ids=server.map{it.id}.toSet()
    val clients=server.map{it.senderId to it.clientId}.toSet()
    return server+acknowledged.filter{it.id !in ids&&(it.senderId to it.clientId) !in clients}
}

@Composable
internal fun SeraPendingTextBubble(p:NativeQueuedText,online:Boolean,outgoing:Color,maxWidth:Dp,onRetry:()->Unit){
    val failed=p.stage==TextSendStage.Failed||p.stage==TextSendStage.StorageFailed
    val status=when{failed->"Not sent";!online->"Waiting for connection";p.retryAttempt>0->"Retrying";else->"Sending"}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
        SeraCompactMessageBubble(true,outgoing,Modifier.widthIn(max=maxWidth)){
            SeraRichMessageText(p.body,color=seraChatColors().onOutgoing,linkColor=seraChatColors().outgoingLink,interactive=false)
            Row(Modifier.align(Alignment.End),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                val time=runCatching{java.time.Instant.parse(p.createdAt).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))}.getOrDefault("")
                Text(time,color=seraChatColors().outgoingMeta,style=seraChatMeta(MaterialTheme.typography.labelSmall))
                if(failed){
                    Icon(Icons.Outlined.ErrorOutline,status,tint=MaterialTheme.colorScheme.error,modifier=Modifier.size(15.dp))
                    TextButton(onClick=onRetry,contentPadding=PaddingValues(horizontal=4.dp,vertical=0.dp)){Text("Retry",color=seraChatColors().outgoingLink,fontSize=12.sp)}
                }else Icon(Icons.Outlined.AccessTime,status,tint=seraChatColors().outgoingMeta,modifier=Modifier.size(15.dp))
            }
        }
    }
}
