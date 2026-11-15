package et.sera.nativeapp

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
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.outlined.Add
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Forward
import androidx.compose.material.icons.outlined.SentimentSatisfiedAlt
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SeraNativeMessageRow(message:NativeMessage,originalMessage:NativeMessage?,userId:String,peerName:String,token:String,playback:SeraChatPlayback,maxBubbleWidth:androidx.compose.ui.unit.Dp,inboxInk:Color,inboxSoft:Color,chatSurface:Color,muted:Color,accent:Color,outgoing:Color,incoming:Color,menuOpen:Boolean,onMenu:(Boolean)->Unit,onReply:()->Unit,onReact:()->Unit,onForward:()->Unit,onCopy:()->Unit,onUnsend:()->Unit,onReaction:(String)->Unit,onImage:(NativeChatFile)->Unit,onError:(String)->Unit,conversationId:String="",onLibraryChanged:()->Unit={},readOnly:Boolean=false,onQuote:(String)->Unit={},highlighted:Boolean=false,selectionMode:Boolean=false,selected:Boolean=false,onSelect:()->Unit={},peerPhoto:String?=null,showPeerAvatar:Boolean=false,reservePeerAvatar:Boolean=false,onMeetingResponse:((NativeMessage,String)->Unit)?=null){
    val palette=seraChatColors()
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val haptics=LocalHapticFeedback.current
    val swipeThreshold=with(LocalDensity.current){48.dp.toPx()}
                    val own = message.senderId == userId
                    var swipe by remember(message.id){mutableFloatStateOf(0f)}
                    val swipeOffset by animateFloatAsState(swipe,animationSpec=tween(if(swipe==0f)150 else 0),label="Reply gesture")
                    var armed by remember(message.id){mutableStateOf(false)}
                    val latestReply by rememberUpdatedState(onReply)
                    val latestReaction by rememberUpdatedState(onReaction)
                    val latestMenu by rememberUpdatedState(onMenu)
                    val highlight by animateFloatAsState(if(highlighted)1f else 0f,tween(240),label="Message focus")
                    var info by remember(message.id){mutableStateOf(false)}
                    if(info)SeraMessageInfo(message,own,onDismiss={info=false})
                    var editOpen by remember(message.id){mutableStateOf(false)}
                    if(editOpen)SeraEditMessageDialog(token,message,onDismiss={editOpen=false},onSaved={editOpen=false;onLibraryChanged()})
                    val expanded=menuOpen&&!message.unsent&&!readOnly&&!selectionMode
                    val bring=remember(message.id){BringIntoViewRequester()}
                    LaunchedEffect(expanded){if(expanded){withFrameNanos{};bring.bringIntoView()}}
                    val closeMenu={onMenu(false)}
                    Column(Modifier.fillMaxWidth().bringIntoViewRequester(bring),horizontalAlignment=if(own)Alignment.End else Alignment.Start){
                    if(expanded){
                        Surface(color=palette.surface,shape=RoundedCornerShape(18.dp),border=BorderStroke(1.dp,palette.border),shadowElevation=3.dp,modifier=Modifier.widthIn(max=390.dp).testTag("sera_message_actions_"+message.id)){
                            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=4.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically){
                                SeraCompactMessageAction(Icons.Outlined.Reply,"Reply","Reply"){closeMenu();onReply()}
                                SeraCompactMessageAction(Icons.Outlined.Forward,"Forward","Forward"){closeMenu();onForward()}
                                if(message.body.isNotBlank())SeraCompactMessageAction(Icons.Outlined.ContentCopy,"Copy","Copy text"){closeMenu();onCopy()}
                                if(conversationId.isNotBlank())SeraMessageLibraryActions(token,conversationId,message,userId,true,onClose=closeMenu,onChanged=onLibraryChanged,onError=onError,compact=true)
                                if(own)SeraCompactMessageAction(Icons.Outlined.Info,"Info","Message info"){closeMenu();info=true}
                                if(own)SeraCompactMessageAction(Icons.Outlined.DeleteOutline,"Unsend","Unsend",destructive=true){closeMenu();onUnsend()}
                                SeraCompactMessageAction(Icons.Outlined.Check,"Select","Select message"){closeMenu();onSelect()}
                                if(own&&message.files.isEmpty()&&seraCanEdit(message.createdAt))SeraCompactMessageAction(Icons.Outlined.Edit,"Edit","Edit message"){closeMenu();editOpen=true}
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Surface(color=palette.surface,shape=CircleShape,border=BorderStroke(1.dp,palette.border),shadowElevation=2.dp,modifier=Modifier.testTag("sera_message_reactions_"+message.id)){
                            SeraEmojiReactionStrip(onReaction={emoji->closeMenu();onReaction(emoji)},onMore={closeMenu();onReact()})
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    val time = runCatching { java.time.Instant.parse(message.createdAt).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) }.getOrDefault("")
                    val read = message.readAt.isNotBlank() && message.readAt != "null"
                    val delivered = read || (message.deliveredAt.isNotBlank() && message.deliveredAt != "null")
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if(selectionMode)Modifier.background(if(selected)palette.selection else Color.Transparent).semantics{this.selected=selected}.clickable(enabled=!message.unsent,onClick=onSelect)else Modifier), horizontalArrangement = if (own) Arrangement.End else Arrangement.Start,verticalAlignment=Alignment.Bottom) {
                        if(selectionMode)Checkbox(checked=selected,onCheckedChange={onSelect()},enabled=!message.unsent,modifier=Modifier.align(Alignment.CenterVertically))
                        if(!own&&!selectionMode&&reservePeerAvatar){
                            Box(Modifier.padding(end=6.dp,bottom=2.dp).size(22.dp),contentAlignment=Alignment.Center){
                                if(showPeerAvatar&&!message.unsent){
                                    Box(Modifier.fillMaxSize().clip(CircleShape).background(inboxSoft).testTag("sera_message_avatar_"+message.id),contentAlignment=Alignment.Center){
                                        Text(peerName.trim().take(1).uppercase().ifBlank{"S"},color=accent,fontSize=11.sp,fontWeight=FontWeight.SemiBold)
                                        peerPhoto?.takeIf{it.isNotBlank()}?.let{SeraMediaImage(it,"",64,64,Modifier.fillMaxSize())}
                                    }
                                }
                            }
                        }
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        if(own&&time.isNotBlank())Text(time,color=muted,fontSize=10.sp,maxLines=1,modifier=Modifier.testTag("sera_message_time_"+message.id))
                        Box {
                            if(kotlin.math.abs(swipe)>4f)Box(Modifier.align(if(own)Alignment.CenterEnd else Alignment.CenterStart).size(36.dp),contentAlignment=Alignment.Center){Icon(Icons.Outlined.Reply,null,tint=accent.copy(alpha=(kotlin.math.abs(swipe)/swipeThreshold).coerceIn(.25f,1f)),modifier=Modifier.size(20.dp))}
                            SeraCompactMessageBubble(own=own,
                            color = if(message.unsent) inboxSoft else if (own) outgoing else incoming,
                            modifier = Modifier.widthIn(max = ((if(selectionMode)maxBubbleWidth*.86f else maxBubbleWidth)-44.dp).coerceAtLeast(80.dp)).testTag("sera_message_"+message.id).then(if(expanded||highlight>0f)Modifier.border(2.dp,accent.copy(alpha=if(expanded)1f else highlight),seraChatBubbleShape(own))else Modifier).then(if(!message.unsent&&!readOnly&&!selectionMode)Modifier.semantics{onLongClick(label="Message actions and reactions"){onMenu(true);true};customActions=listOf(CustomAccessibilityAction("Reply"){onReply();true},CustomAccessibilityAction("Quick reaction"){onReaction("❤️");true},CustomAccessibilityAction("Message options"){onMenu(true);true})}else Modifier).offset{IntOffset(swipeOffset.roundToInt(),0)}.then(if(!message.unsent&&!readOnly&&!selectionMode)Modifier.pointerInput(message.id){detectTapGestures(onTap={latestMenu(false)},onLongPress={latestMenu(true)},onDoubleTap={haptics.performHapticFeedback(HapticFeedbackType.LongPress);latestReaction("❤️")})}.pointerInput(message.id,own,swipeThreshold){detectHorizontalDragGestures(onDragStart={armed=false},onDragCancel={swipe=0f;armed=false},onDragEnd={if(kotlin.math.abs(swipe)>=swipeThreshold)latestReply();swipe=0f;armed=false},onHorizontalDrag={change,amount->change.consume();swipe=seraReplyDrag(swipe,amount,own,swipeThreshold);val reached=kotlin.math.abs(swipe)>=swipeThreshold;if(reached&&!armed)haptics.performHapticFeedback(HapticFeedbackType.LongPress);armed=reached})}else Modifier)) {
                                if(message.forwarded&&!message.unsent)Text("Forwarded",style=seraChatMeta(MaterialTheme.typography.labelSmall),color=if(own)palette.outgoingMeta else accent)
                                if(message.replyId.isNotBlank()&&!message.unsent){val original=originalMessage;Surface(color=if(own)palette.outgoingQuote else palette.quote,shape=RoundedCornerShape(12.dp),modifier=Modifier.padding(bottom=5.dp).testTag("sera_quote_"+message.id).then(if(!readOnly&&!selectionMode)Modifier.clickable{onQuote(message.replyId)}else Modifier)){Row(Modifier.height(IntrinsicSize.Min)){Box(Modifier.width(3.dp).fillMaxHeight().background(if(own)palette.outgoingLink else accent));Column(Modifier.padding(horizontal=10.dp,vertical=7.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){Text(if(original?.senderId==userId)"You" else peerName,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold,color=if(own)palette.outgoingLink else accent,maxLines=1);Text(if(original?.unsent==true)"Message unsent" else original?.body?.take(100)?:"Earlier message",style=MaterialTheme.typography.bodySmall,color=if(own)palette.onOutgoing else inboxInk,maxLines=2,overflow=TextOverflow.Ellipsis)}}}}
                                val meeting=if(message.unsent)null else parseSeraMeeting(message.body)
                                var meetingResponse by remember(message.id){mutableStateOf(false)}
                                var alternativeMeeting by remember(message.id){mutableStateOf(false)}
                                if(meeting!=null){SeraMeetingCard(meeting,!own&&!readOnly&&!selectionMode&&onMeetingResponse!=null){meetingResponse=true};if(meetingResponse)AlertDialog(onDismissRequest={meetingResponse=false},title={Text("Respond to meeting")},text={Text(meeting.title)},confirmButton={TextButton(onClick={meetingResponse=false;onMeetingResponse?.invoke(message,"I accept the proposed meeting time.")}){Text("Accept")}},dismissButton={TextButton(onClick={meetingResponse=false;alternativeMeeting=true}){Text("Suggest time")}})}
                                if(alternativeMeeting&&meeting!=null)SeraMeetingDialog(onDismiss={alternativeMeeting=false},onAdd={proposal->alternativeMeeting=false;onMeetingResponse?.invoke(message,proposal)},initialTitle=meeting.title)
                                if(meeting==null&&(message.unsent||message.files.isEmpty()||message.body !in listOf("Attachment","Voice message")))SeraRichMessageText(if(message.unsent) "Message unsent" else message.body,color=if(message.unsent)muted else if(own)palette.onOutgoing else inboxInk,linkColor=if(own)palette.outgoingLink else accent)
                                if(!message.unsent)SeraSharedLinkCards(message.body,if(own)palette.onOutgoing else inboxInk,if(own)palette.outgoingQuote else palette.quote)
                                if(!message.unsent&&message.reactions.isNotEmpty()) Column(verticalArrangement=Arrangement.spacedBy(3.dp)){message.reactions.groupBy{it.second}.entries.chunked(3).forEach{group->Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){group.forEach{(emoji,people)->Surface(color=if(own)palette.outgoingQuote else palette.quote,shape=CircleShape){TextButton(enabled=!readOnly&&!selectionMode,onClick={onReaction(emoji)},contentPadding=PaddingValues(horizontal=5.dp,vertical=2.dp)){Text(emoji+" "+people.size,color=if(own)palette.onOutgoing else inboxInk,fontSize=12.sp)}}}}}}

                                message.files.filter{!message.unsent}.forEach { file ->
                                    if(file.mime.startsWith("audio/")){SeraChatVoicePlayer(playback,file.path,file.durationMs,if(own)palette.outgoingLink else accent,onPlay={scope.launch{playback.toggle(file.path,file.mime,{readChatFile(token,file)},onError)}})}else if(file.mime=="video/mp4"){SeraVideoAttachment(token,file,if(own)palette.outgoingLink else accent,onAudioStart={playback.pause()})}else if(file.mime.startsWith("image/")){SeraPrivateImageCard(token,file,onOpen={onImage(file)},foreground=if(own)palette.onOutgoing else inboxInk)}else{
                                    TextButton(onClick = { scope.launch {
                                        val result = withContext(Dispatchers.IO) { runCatching { downloadChatFile(context,token,file) } }
                                        result.onSuccess { uri -> runCatching { openChatFile(context,uri,file.mime) }.onFailure { onError("No app can open this file.") } }.onFailure { onError(it.message ?: "Could not open attachment.") }
                                    } }, colors = ButtonDefaults.textButtonColors(contentColor = if (own) palette.outgoingLink else accent)) {
                                        Icon(Icons.Outlined.Description,null,Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text(file.name, maxLines=2)
                                    }
                                    Text("${file.bytes / 1024} KB · ${if (file.mime == "application/pdf") "PDF" else "Image"}",fontSize=11.sp,color=if(own) palette.outgoingMeta else muted)}
                                }
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    if((own&&!message.unsent&&!read)||(message.editedAt.isNotBlank()&&!message.unsent))Column{SeraCompactReceipt("",own&&!message.unsent,delivered,read,if(own&&!message.unsent)palette.outgoingMeta else muted,edited=message.editedAt.isNotBlank()&&!message.unsent)}
                                }
                        }

                        }
                        if(!own&&time.isNotBlank())Text(time,color=muted,fontSize=10.sp,maxLines=1,modifier=Modifier.testTag("sera_message_time_"+message.id))
                        }
                    }
                    }
}

@Composable internal fun SeraCompactMessageAction(icon:ImageVector,label:String,description:String,enabled:Boolean=true,destructive:Boolean=false,onClick:()->Unit){
    val p=seraChatColors()
    val tint=if(destructive)MaterialTheme.colorScheme.error else p.accent
    Column(Modifier.width(46.dp).heightIn(min=52.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled=enabled,onClick=onClick).semantics{contentDescription=description}.padding(vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
        Icon(icon,null,tint=if(enabled)tint else p.muted.copy(alpha=.55f),modifier=Modifier.size(19.dp))
        Spacer(Modifier.height(3.dp))
        Text(label,fontSize=10.sp,lineHeight=12.sp,color=if(enabled)(if(destructive)tint else p.ink)else p.muted, textAlign=TextAlign.Center,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable internal fun SeraEmojiReactionStrip(onReaction:(String)->Unit,onMore:(()->Unit)?=null){
    Row(Modifier.widthIn(max=320.dp).horizontalScroll(rememberScrollState()).padding(horizontal=3.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
        listOf("👍","❤️","😂","😮","😢","🔥").forEach{emoji->
            TextButton(onClick={onReaction(emoji)},contentPadding=PaddingValues(0.dp),modifier=Modifier.size(42.dp).semantics{contentDescription="React "+emoji}){Text(emoji,fontSize=22.sp)}
        }
        if(onMore!=null)IconButton(onClick=onMore,modifier=Modifier.size(42.dp)){Icon(Icons.Outlined.Add,"More reactions",tint=seraChatColors().accent)}
    }
}

internal fun seraReplyDrag(current:Float,delta:Float,own:Boolean,threshold:Float):Float = if(own)(current+delta).coerceIn(-threshold*1.4f,0f) else (current+delta).coerceIn(0f,threshold*1.4f)
