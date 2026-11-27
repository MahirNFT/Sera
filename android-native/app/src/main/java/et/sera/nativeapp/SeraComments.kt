package et.sera.nativeapp

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.imePadding
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class NativeComment(
    val id: String,
    val body: String,
    val authorId: String,
    val parentId: String?,
    val createdAt: String,
    val author: String = "SERA member",
    val avatarUrl: String? = null,
    val headline:String="", val liked:Boolean=false, val likes:Int=0,val mediaKind:String?=null
)

fun fetchNativeComments(token: String, postId: String, unified:Boolean=false, page:Int=0): Pair<List<NativeComment>?, String> {
    return try {
        val merged=if(unified){
            val roots=unifiedCommentRows(token,postId,null,null,page*20,20);val all=JSONArray()
            for(i in 0 until roots.length()){val root=roots.getJSONObject(i);all.put(root);if(root.optString("kind")=="text"){val replies=unifiedCommentRows(token,postId,null,root.getString("id"),0,50);for(j in replies.length()-1 downTo 0)all.put(replies.getJSONObject(j))}}
            all
        }else null
        val rows=merged?:run{
        val url = URL(BuildConfig.SUPABASE_URL.trimEnd('/') +
            "/rest/v1/post_comments?select=id,author_id,parent_id,body,created_at&post_id=eq.$postId&order=created_at.desc&limit=100")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000; readTimeout = 15000
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer $token")
        }
        val status = connection.responseCode
        val response = (if (status in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        connection.disconnect()
        if (status !in 200..299) return null to "Unable to load comments (HTTP $status)."
        JSONArray(response)
        }
        val comments = (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            NativeComment(
                row.optString("id"), row.optString("body"), row.optString("author_id"),
                row.optString("parent_id").takeIf { it.isNotBlank() && it != "null" },
                row.optString("created_at"),mediaKind=row.optString("kind").takeIf{it in setOf("image","sticker","gif")}
            )
        }
        val names = mutableMapOf<String, String>()
        val photos = mutableMapOf<String, String>()
        val authors = comments.map { it.authorId }.filter { it.isNotBlank() }.distinct()
        if (authors.isNotEmpty()) {
            try {
                val cards = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') + "/rest/v1/rpc/member_cards")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12000; readTimeout = 12000; doOutput = true
                    setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json")
                }
                cards.outputStream.use {
                    it.write(JSONObject().put("ids", JSONArray(authors)).toString().toByteArray(Charsets.UTF_8))
                }
                if (cards.responseCode in 200..299) {
                    val members = JSONArray(cards.inputStream.bufferedReader().use { it.readText() })
                    for (i in 0 until members.length()) {
                        val card = members.getJSONObject(i)
                        val id = card.optString("id")
                        if (id.isBlank()) continue
                        val name = card.optString("full_name")
                        if (name.isNotBlank() && name != "null") names[id] = name
                        val avatar = card.optString("avatar_path")
                        if (avatar.isNotBlank() && avatar != "null") {
                            signedPostImage(token, avatar, "sera-account-private")?.let { photos[id] = it }
                        }
                    }
                }
                cards.disconnect()
            } catch (_: Exception) {
                // A temporarily unavailable member profile never blocks comments.
            }
        }
        val headlineRows=spaceRows(spaceCall(token,"sera_feed_headlines",JSONObject().put("p_ids",JSONArray(authors))).first).associateBy{it.optString("id")}
        val reactions=spaceRows(spaceCall(token,"sera_comment_reaction_states",JSONObject().put("p_ids",JSONArray(comments.map{it.id}))).first).associateBy{it.optString("id")}
        comments.map { it.copy(
            author = names[it.authorId] ?: "SERA member",
            avatarUrl = photos[it.authorId], headline=headlineRows[it.authorId]?.optString("headline").orEmpty(),liked=reactions[it.id]?.optBoolean("liked")?:false,likes=reactions[it.id]?.optInt("like_count")?:0
        ) } to ""
    } catch (e: Exception) { null to "Unable to load comments. Please retry." }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeraCommentsSheet(token: String, postId: String, onDismiss: () -> Unit, onChanged:()->Unit={}) {
    var comments by remember(token,postId) { mutableStateOf<List<NativeComment>>(emptyList()) }
    var unified by remember(token,postId){mutableStateOf(false)}
    var page by remember(token,postId){mutableIntStateOf(0)}
    var more by remember(token,postId){mutableStateOf(false)}
    var error by remember(postId) { mutableStateOf("") }
    var loading by remember(postId) { mutableStateOf(true) }
    var retry by remember(postId) { mutableIntStateOf(0) }
    var draft by rememberSaveable(postId) { mutableStateOf("") }
    var sending by remember(postId) { mutableStateOf(false) }
    var publishingError by remember(postId) { mutableStateOf("") }
    var replyTarget by remember(postId) { mutableStateOf<NativeComment?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var editing by remember(postId){mutableStateOf<NativeComment?>(null)}
    var removing by remember(postId){mutableStateOf<NativeComment?>(null)}
    var currentUser by remember(token){mutableStateOf("")}
    var avatar by remember(token){mutableStateOf<String?>(null)}
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    LaunchedEffect(token){currentUser=withContext(Dispatchers.IO){loadSeraUserId(token).first.orEmpty()};if(currentUser.isNotBlank())avatar=withContext(Dispatchers.IO){loadSeraCurrentAvatar(token,currentUser)}}
    fun like(c:NativeComment){if(sending)return;sending=true;scope.launch{val r=withContext(Dispatchers.IO){spaceCall(token,"sera_set_comment_like",JSONObject().put("p_comment",c.id).put("p_liked",!c.liked))};sending=false;if(r.first!=null)comments=comments.map{if(it.id==c.id)it.copy(liked=!c.liked,likes=(c.likes+if(c.liked)-1 else 1).coerceAtLeast(0))else it}else publishingError=r.second}}
    LaunchedEffect(token, postId, retry, page) {
        loading = true
        error = ""
        if(page==0)unified=withContext(Dispatchers.IO){unifiedCommentMediaAvailable()}
        val result = withContext(Dispatchers.IO) { fetchNativeComments(token, postId, unified,page) }
        if (result.first != null){val incoming=result.first!!;comments=if(page==0)incoming else (comments+incoming).distinctBy{it.id};more=unified&&incoming.count{it.parentId==null}==20&&page<50} else error = result.second
        loading = false
    }
    fun requestClose() {
        if (sending) return
        if (draft.isNotBlank()) confirmDiscard = true else onDismiss()
    }
    if (confirmDiscard) AlertDialog(
        onDismissRequest = { confirmDiscard = false },
        title = { Text("Discard your comment?") },
        text = { Text("Your unsent message will be lost.") },
        confirmButton = { TextButton(onClick = { confirmDiscard = false; onDismiss() }) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Continue writing") } },
        shape = RoundedCornerShape(24.dp)
    )
    removing?.let{c->AlertDialog(onDismissRequest={removing=null},title={Text("Remove comment?")},text={Text("This also removes replies to your comment.")},confirmButton={TextButton(onClick={removing=null;sending=true;scope.launch{val r=withContext(Dispatchers.IO){mutateNativeComment(token,postId,c.id,"delete","")};sending=false;if(r.first){retry++;onChanged()}else publishingError=r.second}}){Text("Remove")}},dismissButton={TextButton(onClick={removing=null}){Text("Keep")}})}
    SeraSignatureSheet(onDismissRequest = { requestClose() },canDismiss=!sending&&draft.isBlank()) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.94f).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("Comments · "+comments.size,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);IconButton(onClick={requestClose()}){Icon(Icons.Outlined.Close,"Close comments")}}
            HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotBlank()) { Text(error, color = MaterialTheme.colorScheme.error); OutlinedButton(onClick = { retry++ }) { Text(stringResource(R.string.retry)) } }
            if (!loading && comments.isEmpty() && error.isBlank()) Text(stringResource(R.string.no_comments))
            // Keep parent comments and their replies together; the composer
            // stays anchored while the discussion itself scrolls.
            val roots = comments.filter { it.parentId == null }
            val repliesByParent = remember(comments) {
                comments.filter { it.parentId != null }.groupBy { it.parentId }
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(roots, key = { it.id }) { root ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if(root.mediaKind!=null)SeraInlineMediaCell(token,root,currentUser){page=0;retry++} else SeraThreadCommentCard(
                            comment = root,
                            onReply = { replyTarget = root;editing=null },onLike={like(root)},onEdit=if(root.authorId==currentUser){{editing=root;replyTarget=null;draft=root.body}}else null,onDelete=if(root.authorId==currentUser){{removing=root}}else null
                        )
                        if(unified&&root.mediaKind!=null)SeraMoreCommentReplies(token,postId=postId,parentId=root.id,initialOffset=0,mediaRoot=true)
                        if(unified&&root.mediaKind==null&&repliesByParent[root.id].orEmpty().size>=50)SeraMoreCommentReplies(token,postId=postId,parentId=root.id)
                        repliesByParent[root.id].orEmpty().forEach { reply ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 30.dp),
                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                Box(
                                    Modifier.padding(top = 12.dp).width(2.dp).height(46.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                                )
                                Box(Modifier.weight(1f)) {
                                    if(reply.mediaKind!=null)SeraInlineMediaCell(token,reply,currentUser){page=0;retry++} else SeraThreadCommentCard(
                                        comment = reply,
                                        isReply = true,
                                        onReply = { replyTarget = root;editing=null },onLike={like(reply)},onEdit=if(reply.authorId==currentUser){{editing=reply;replyTarget=null;draft=reply.body}}else null,onDelete=if(reply.authorId==currentUser){{removing=reply}}else null
                                    )
                                }
                            }
                        }
                    }
                }
                if(more)item{TextButton(enabled=!loading,onClick={page++}){Text(stringResource(R.string.sera_vh_more))}}
            }
            replyTarget?.let { replying ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Replying to " + replying.author,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = { replyTarget = null }) { Text("Cancel") }
                }
            }
            editing?.let{Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Editing comment",color=MaterialTheme.colorScheme.primary);TextButton(onClick={editing=null;draft=""}){Text("Cancel")}}}
            HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
            SeraWideWritingField(draft,{if(it.length<=2000)draft=it},stringResource(R.string.write_comment),size=16,enabled=!sending,minLines=2,maxLines=5)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                if(avatar!=null)SeraMediaImage(avatar!!,"Your profile",96,96,modifier=Modifier.size(32.dp).clip(CircleShape))
                Spacer(Modifier.weight(1f))
                Text("${draft.length} / 2000",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(editing==null)SeraCommentMediaComposer(token,postId=postId,parentId=replyTarget?.let{it.parentId?:it.id},body=draft,enabled=!sending,onSubmitted={draft="";replyTarget=null;onChanged()})
            if (publishingError.isNotBlank()) Text(publishingError, color = MaterialTheme.colorScheme.error)
            if (sending) LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(onClick = {
                sending = true
                publishingError = ""
                focus.clearFocus()
                scope.launch {
                    val editId=editing?.id;val submitted=draft.trim();val parent=replyTarget?.let{it.parentId?:it.id}
                    val result = withContext(Dispatchers.IO) {
                        if(editId!=null)mutateNativeComment(token,postId,editId,"edit",submitted) else publishNativeComment(token, postId, submitted, parent)
                    }
                    if (result.first) {
                        draft = ""
                        replyTarget = null
                        editing=null
                        retry++
                        onChanged()
                    } else publishingError = result.second
                    sending = false
                }
            }, enabled = !sending && draft.isNotBlank(),
                modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                Text(if (sending) "Saving…" else if(editing!=null)"Save changes" else if (replyTarget != null) "Reply" else "Send comment")
            }

        }
    }
}

/** Dense professional thread cell shared by parent comments and replies. */
@Composable
private fun SeraThreadCommentCard(
    comment: NativeComment,
    isReply: Boolean = false,
    onReply: () -> Unit,
    onLike:()->Unit={},onEdit:(()->Unit)?=null,onDelete:(()->Unit)?=null
) {
    var actionMenu by remember(comment.id) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isReply) 16.dp else 20.dp),
        color = if (isReply) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier.fillMaxWidth().padding(
                horizontal = if (isReply) 4.dp else 0.dp, vertical = 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!comment.avatarUrl.isNullOrBlank()) {
                    SeraMediaImage(
                        url = comment.avatarUrl,
                        description = "Profile photo of " + comment.author,
                        widthPx = 96, heightPx = 96,
                        modifier = Modifier.size(if (isReply) 32.dp else 38.dp).clip(CircleShape)
                    )
                } else {
                    Box(
                        Modifier.size(if (isReply) 32.dp else 38.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            comment.author.take(1).uppercase(),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        comment.author,
                        style = MaterialTheme.typography.labelLarge.copy(lineHeight=16.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if(comment.headline.isNotBlank())Text(comment.headline,color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelSmall.copy(lineHeight=13.sp))
                    val date = remember(comment.createdAt) {
                        runCatching {
                            DateTimeFormatter.ofPattern("d MMM · HH:mm", Locale.getDefault())
                                .withZone(ZoneId.systemDefault())
                                .format(Instant.parse(comment.createdAt))
                        }.getOrDefault("")
                    }
                    if (date.isNotBlank()) Text(
                        date, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onEdit != null || onDelete != null) {
                    Box {
                        IconButton(onClick = { actionMenu = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.MoreHoriz, "Comment options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = actionMenu, onDismissRequest = { actionMenu = false }, modifier = Modifier.widthIn(min = 170.dp, max = 210.dp)) {
                            if (onEdit != null) DropdownMenuItem(
                                text = { Text("Edit comment") },
                                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                onClick = { actionMenu = false; onEdit() }
                            )
                            if (onDelete != null) DropdownMenuItem(
                                text = { Text("Delete comment", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { actionMenu = false; onDelete() }
                            )
                        }
                    }
                }
            }
            Text(
                comment.body,
                style = seraWritingStyle(MaterialTheme.typography.bodyMedium,MaterialTheme.colorScheme.onSurface,16),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically){
                IconButton(onClick=onLike,modifier=Modifier.size(48.dp)){SeraReactionGlyph(SeraReactionKind.LIKE,active=comment.liked,modifier=Modifier.size(18.dp))}
                if(comment.likes>0)Text(comment.likes.toString(),style=MaterialTheme.typography.labelSmall)
                TextButton(onClick=onReply){Text("Reply")}
            }
        }
    }
}

private fun publishNativeComment(token: String, postId: String, body: String, parentId: String? = null): Pair<Boolean, String> {
    return try {
        val connection = (URL("https://sera.hisabtech.com/api/native/comments").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 15000; readTimeout = 20000; doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json")
        }
        connection.outputStream.use { it.write(JSONObject().put("post_id", postId).put("body", body).put("parent_id", parentId).toString().toByteArray()) }
        val status = connection.responseCode
        val response = (if (status in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        connection.disconnect()
        if (status in 200..299) true to "" else false to (try { JSONObject(response).optString("error").ifBlank { "Unable to publish (HTTP $status)." } } catch (_: Exception) { "Unable to publish (HTTP $status)." })
    } catch (_: Exception) { false to "Network unavailable. Your comment is still here." }
}

private val socialCommentHttp=okhttp3.OkHttpClient.Builder().connectTimeout(15,java.util.concurrent.TimeUnit.SECONDS).readTimeout(25,java.util.concurrent.TimeUnit.SECONDS).build()
private fun mutateNativeComment(token:String,postId:String,id:String,action:String,body:String):Pair<Boolean,String>{
    return try{val request=okhttp3.Request.Builder().url("https://sera.hisabtech.com/api/native/comments").header("Authorization","Bearer "+token).post(JSONObject().put("post_id",postId).put("comment_id",id).put("action",action).put("body",body).toString().toRequestBody("application/json".toMediaType())).build()
    socialCommentHttp.newCall(request).execute().use{r->val message=r.body?.string().orEmpty();r.isSuccessful to if(r.isSuccessful)"" else runCatching{JSONObject(message).optString("error")}.getOrDefault("Unable to update comment.")}}
    catch(_:Exception){false to "Connection unavailable. Please retry."}
}

@Composable private fun SeraInlineMediaCell(token:String,comment:NativeComment,currentUser:String,onChanged:()->Unit){
 val scope=rememberCoroutineScope()
 var busy by remember(comment.id){mutableStateOf(false)}
 var message by remember(comment.id){mutableIntStateOf(0)}
 var confirm by remember(comment.id){mutableStateOf(false)}
 val mine=comment.authorId==currentUser
 fun act(){if(busy)return;busy=true;scope.launch{val ok=withContext(Dispatchers.IO){runCatching{approvedAction(token,comment.id,mine)}.getOrDefault(false)};busy=false;message=if(ok)1 else 2;if(ok&&mine)onChanged()}}
 Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
  Text(comment.author,style=MaterialTheme.typography.labelMedium)
  if(comment.body.isNotBlank())Text(comment.body)
  ApprovedImage(token,ApprovedMedia(comment.id,comment.body,comment.mediaKind.orEmpty(),mine,comment.parentId!=null))
  TextButton(enabled=!busy,onClick={if(mine)confirm=true else act()}){Text(stringResource(if(mine)R.string.sera_vh_remove else R.string.sera_vh_report))}
  if(message!=0)Text(stringResource(if(message==1)R.string.sera_cm_action_done else R.string.sera_vh_error))
 }
 if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text(stringResource(R.string.sera_cm_confirm_remove))},confirmButton={TextButton(onClick={confirm=false;act()}){Text(stringResource(R.string.sera_vh_remove))}},dismissButton={TextButton(onClick={confirm=false}){Text(stringResource(R.string.close))}})
}
