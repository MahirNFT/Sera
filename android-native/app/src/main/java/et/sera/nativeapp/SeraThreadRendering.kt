package et.sera.nativeapp

import androidx.compose.ui.res.stringResource

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Send
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlin.math.roundToInt
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.ui.text.style.TextOverflow
import java.util.UUID
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL


/** One quiet, theme-aware separator between chat identity and quick actions. */
@Composable internal fun SeraThreadHeaderDivider(){
    Box(Modifier.fillMaxWidth().padding(horizontal=20.dp).height(1.dp)
        .clip(CircleShape).background(seraChatColors().border.copy(alpha=.8f))
        .testTag("sera_thread_header_divider"))
}

/** The identity owns flexible space; text wraps rather than cutting off the name. */
@Composable internal fun SeraThreadIdentity(name:String,activity:String,online:Boolean,ink:Color,muted:Color,accent:Color,modifier:Modifier=Modifier,onDetails:()->Unit={}){
    Column(modifier.clickable(onClick=onDetails).padding(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
        Text(name,style=MaterialTheme.typography.titleMedium.copy(fontSize=16.sp,lineHeight=20.sp),fontWeight=FontWeight.SemiBold,color=ink,softWrap=true,modifier=Modifier.testTag("sera_thread_contact_name"))
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            if(online)SeraOnlineDot()
            Text(activity,style=MaterialTheme.typography.bodySmall,color=if(online)accent else muted,softWrap=true,modifier=Modifier.testTag("sera_thread_presence"))
        }
    }
}

@Composable internal fun SeraThreadHeader(conversation:NativeConversation,fallbackPhoto:String?,token:String,userId:String,peerTyping:Boolean,peerActivity:String?,sound:Boolean,inboxInk:Color,inboxSoft:Color,muted:Color,accent:Color,inboxTeal:Color,onBack:()->Unit,onSearch:()->Unit,onSound:()->Unit,onAudioStart:()->Unit,onHistory:(List<SeraCallEvent>)->Unit,onDetails:()->Unit={},onSafety:()->Unit={},onStarred:()->Unit={},onScheduled:()->Unit={},onPinned:()->Unit={}){
    val context=LocalContext.current
    val host=LocalSeraGlobalCall.current
    var mutedUntil by remember(userId,conversation.id){mutableLongStateOf(SeraMessageAlerts.mutedUntil(context,userId,conversation.id))}
    var muteDialog by remember(conversation.id){mutableStateOf(false)}
    var threadMenu by remember(conversation.id){mutableStateOf(false)}
    val colors=seraChatColors()
    Surface(color=Color(0xFF075D62),shape=RoundedCornerShape(bottomStart=18.dp,bottomEnd=18.dp),tonalElevation=0.dp,modifier=Modifier.fillMaxWidth().testTag("sera_thread_header")){
        BoxWithConstraints(Modifier.fillMaxWidth()){
            val compact=maxWidth<360.dp
            Row(
                modifier=Modifier.fillMaxWidth().heightIn(min=64.dp).padding(horizontal=4.dp,vertical=6.dp),
                verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(3.dp)
            ){
                IconButton(onClick=onBack,modifier=Modifier.size(44.dp)){Icon(Icons.Outlined.ArrowBack,"Back to conversations",tint=Color.White)}
                Box(Modifier.size(42.dp).clip(CircleShape).background(inboxSoft).clickable(onClick=onDetails).semantics{contentDescription="Open conversation details"},contentAlignment=Alignment.Center){
                    Text(conversation.peerName.take(1).uppercase(),color=inboxTeal,fontWeight=FontWeight.Bold,fontSize=17.sp)
                    (conversation.photo?:fallbackPhoto)?.let{SeraMediaImage(it,"Profile photo",112,112,Modifier.fillMaxSize(),accessToken=token)}
                }
                val online=peerActivity=="Active now"
                SeraThreadIdentity(conversation.peerName,if(peerTyping)"Typing…" else peerActivity?:"Private conversation",peerTyping||online,Color.White,Color(0xFFD4EDEB),Color(0xFFB6F7E4),Modifier.weight(1f).padding(start=4.dp),onDetails)
                SeraConversationCallEntry(token,userId,conversation.id,conversation.peerName,conversation.photo?:fallbackPhoto,ink=Color.White,accent=Color.White,onAudioStart=onAudioStart,onHistory=onHistory,showHistoryIcon=false)
                if(!compact)IconButton(onClick=onSearch,modifier=Modifier.size(44.dp)){Icon(Icons.Outlined.Search,"Search messages",tint=inboxInk)}
                Box{
                    IconButton(onClick={threadMenu=true},modifier=Modifier.size(44.dp)){Icon(Icons.Outlined.MoreVert,"Conversation settings",tint=inboxInk)}
                    DropdownMenu(expanded=threadMenu,onDismissRequest={threadMenu=false}){
                        DropdownMenuItem(text={Text("Starred messages")},leadingIcon={Icon(Icons.Outlined.StarBorder,null)},onClick={threadMenu=false;onStarred()})
                        DropdownMenuItem(text={Text("Scheduled messages")},leadingIcon={Icon(Icons.Outlined.Schedule,null)},onClick={threadMenu=false;onScheduled()})
                        DropdownMenuItem(text={Text("Pinned messages")},onClick={threadMenu=false;onPinned()})
                        if(compact)DropdownMenuItem(text={Text("Search messages")},leadingIcon={Icon(Icons.Outlined.Search,null)},onClick={threadMenu=false;onSearch()})
                        if(host!=null&&host.target?.conversation==conversation.id&&host.eligible&&!host.pinned)
                            DropdownMenuItem(text={Text("Call history")},leadingIcon={Icon(Icons.Outlined.History,null)},onClick={threadMenu=false;host.history(conversation.id)})
                        DropdownMenuItem(text={Text("Safety and privacy")},onClick={threadMenu=false;onSafety()})
                        DropdownMenuItem(text={Text(if(sound)"Mute message sounds" else "Enable message sounds")},onClick={onSound();threadMenu=false})
                        DropdownMenuItem(text={Text(if(mutedUntil>System.currentTimeMillis())"Unmute notifications" else "Mute notifications")},onClick={threadMenu=false;if(mutedUntil>System.currentTimeMillis()){mutedUntil=0;SeraMessageAlerts.mute(context,userId,conversation.id,0)}else muteDialog=true})
                    }
                }
            }
        }
    }
    if(muteDialog)AlertDialog(onDismissRequest={muteDialog=false},title={Text("Mute this conversation")},text={Column{listOf("1 hour" to 3600000L,"8 hours" to 28800000L,"24 hours" to 86400000L,"Until I unmute" to Long.MAX_VALUE).forEach{(label,duration)->TextButton(onClick={mutedUntil=if(duration==Long.MAX_VALUE)duration else System.currentTimeMillis()+duration;SeraMessageAlerts.mute(context,userId,conversation.id,mutedUntil);muteDialog=false}){Text(label)}};Text("On this device. Messages still arrive in your inbox.",fontSize=12.sp)}},confirmButton={TextButton(onClick={muteDialog=false}){Text(stringResource(R.string.cancel))}})
}
@Composable internal fun SeraThreadTimeline(modifier:Modifier,messageListState:androidx.compose.foundation.lazy.LazyListState,messages:List<NativeMessage>,callEvents:List<SeraCallEvent>,messageSearch:String,historyLimit:Int,menu:String?,peerName:String,token:String,userId:String,playback:SeraChatPlayback,inboxInk:Color,inboxSoft:Color,chatSurface:Color,muted:Color,accent:Color,outgoing:Color,incoming:Color,onLoadEarlier:()->Unit,onMenu:(String?)->Unit,onReply:(NativeMessage)->Unit,onReact:(NativeMessage)->Unit,onForward:(NativeMessage)->Unit,onCopy:(NativeMessage)->Unit,onUnsend:(NativeMessage)->Unit,onReaction:(NativeMessage,String)->Unit,onImage:(NativeChatFile)->Unit,onError:(String)->Unit,pendingTexts:List<NativeQueuedText> = emptyList(),connectionAvailable:Boolean=true,onRetryText:(String)->Unit={},unreadBoundary:String?=null,conversationId:String="",onLibraryChanged:()->Unit={},onQuote:(String)->Unit={},highlightedId:String?=null,selectedIds:Set<String> = emptySet(),onSelectMessage:(String)->Unit={},peerPhoto:String?=null,onMeetingResponse:((NativeMessage,String)->Unit)?=null){
            val maxBubbleWidth=(LocalConfiguration.current.screenWidthDp.dp*.76f).coerceIn(120.dp,340.dp)
            val scrollScope=rememberCoroutineScope()
            val showNew by remember(messageListState){derivedStateOf{val layout=messageListState.layoutInfo;layout.totalItemsCount>0&&layout.visibleItemsInfo.lastOrNull()?.index?.let{it<layout.totalItemsCount-2}==true}}
            val latestSeenId=remember(messages,userId){seraLatestSeenMessageId(messages,userId)}
            Box(modifier){
            LazyColumn(Modifier.fillMaxSize(), state = messageListState, verticalArrangement = Arrangement.spacedBy(7.dp,Alignment.Bottom),
                contentPadding = PaddingValues(vertical = 12.dp)) {
                if(messages.size>=historyLimit && historyLimit<1000)item(key="sera_load_earlier"){TextButton(onClick=onLoadEarlier){Text(stringResource(R.string.load_earlier))}}
                val filteredMessages=messages.filter{messageSearch.isBlank()||it.body.contains(messageSearch,ignoreCase=true)}
                val timeline=(filteredMessages.map{SeraTimelineItem(it.createdAt,it,null)}+callEvents.filter{messageSearch.isBlank()||"voice call".contains(messageSearch,true)}.map{SeraTimelineItem(it.createdAt,null,it)}).sortedBy{runCatching{java.time.Instant.parse(it.at).toEpochMilli()}.getOrDefault(0)}
                itemsIndexed(timeline,key={_,item->item.message?.let(::messageTimelineKey)?:"call-"+item.event?.id}) { index,item ->
                    Column(Modifier.animateItem(fadeInSpec=tween(220),placementSpec=null,fadeOutSpec=tween(120))){
                    val date=runCatching{java.time.Instant.parse(item.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()}.getOrNull()
                    val previousDate=timeline.getOrNull(index-1)?.let{runCatching{java.time.Instant.parse(it.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()}.getOrNull()}
                    if(date!=null&&date!=previousDate)Box(Modifier.fillMaxWidth().padding(vertical=8.dp),contentAlignment=Alignment.Center){Surface(color=inboxSoft,shape=CircleShape){Text(date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")),fontSize=11.sp,color=muted,modifier=Modifier.padding(horizontal=12.dp,vertical=5.dp))}}
                    if(item.message?.id==unreadBoundary&&messageSearch.isBlank())Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){HorizontalDivider(Modifier.weight(1f),color=accent.copy(alpha=.35f));Text(stringResource(R.string.new_messages),fontSize=11.sp,color=accent,fontWeight=FontWeight.SemiBold);HorizontalDivider(Modifier.weight(1f),color=accent.copy(alpha=.35f))}
                    val message=item.message
                    val next=timeline.getOrNull(index+1)
                    val nextMessage=next?.message
                    val showPeerAvatar=message!=null&&message.senderId!=userId&&!message.unsent&&(nextMessage==null||nextMessage.senderId!=message.senderId||nextMessage.unsent||date!=runCatching{java.time.Instant.parse(nextMessage.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()}.getOrNull())
                    if(message==null){item.event?.let{SeraCallTimelineRow(it,userId,inboxSoft,inboxInk,muted,accent)}}else SeraNativeMessageRow(message=message,originalMessage=messages.firstOrNull{it.id==message.replyId},userId=userId,peerName=peerName,token=token,playback=playback,maxBubbleWidth=maxBubbleWidth,inboxInk=inboxInk,inboxSoft=inboxSoft,chatSurface=chatSurface,muted=muted,accent=accent,outgoing=outgoing,incoming=incoming,menuOpen=menu==message.id,onMenu={onMenu(if(it)message.id else null)},onReply={onReply(message)},onReact={onReact(message)},onForward={onForward(message)},onCopy={onCopy(message)},onUnsend={onUnsend(message)},onReaction={onReaction(message,it)},onImage=onImage,onError=onError,conversationId=conversationId,onLibraryChanged=onLibraryChanged,onQuote=onQuote,highlighted=message.id==highlightedId,selectionMode=selectedIds.isNotEmpty(),selected=message.id in selectedIds,onSelect={onSelectMessage(message.id)},peerPhoto=peerPhoto,showPeerAvatar=showPeerAvatar,reservePeerAvatar=true,onMeetingResponse=onMeetingResponse)
                    if(message!=null&&message.id==latestSeenId&&messageSearch.isBlank()&&selectedIds.isEmpty()){
                        Text(stringResource(R.string.seen),modifier=Modifier.align(Alignment.End).padding(end=8.dp,top=3.dp).testTag("sera_seen_"+message.id),style=MaterialTheme.typography.labelSmall,color=seraChatColors().read,fontWeight=FontWeight.Medium)
                    }
                    }
                }
                items(pendingTexts.filter{messageSearch.isBlank()||it.body.contains(messageSearch,true)},key={"client-"+userId+"-"+it.id}){p->
                    Box(Modifier.animateItem(fadeInSpec=tween(180),placementSpec=null,fadeOutSpec=null)) { SeraPendingTextBubble(p,connectionAvailable,outgoing,maxBubbleWidth,onRetry={onRetryText(p.id)}) }
                }
            }

            if(showNew&&messageSearch.isBlank())FilledTonalButton(onClick={scrollScope.launch{val n=messageListState.layoutInfo.totalItemsCount;if(n>0)messageListState.animateScrollToItem(n-1)}},modifier=Modifier.align(Alignment.BottomCenter).padding(bottom=8.dp)){Text(if(messages.any{isUnreadIncoming(it,userId)})"New messages ↓" else "Latest messages ↓")}
            }
}

/** Latest actual outgoing read receipt; private recipient-only receipts are never surfaced. */
internal fun seraLatestSeenMessageId(messages:List<NativeMessage>,userId:String):String? = messages.asSequence().filter{it.senderId==userId&&!it.unsent&&it.readAt.isNotBlank()&&it.readAt!="null"}.maxByOrNull{runCatching{java.time.Instant.parse(it.createdAt).toEpochMilli()}.getOrDefault(0L)}?.id
