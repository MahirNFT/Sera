package et.sera.nativeapp

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Account-scoped profile posts. Pinning and editing preserve the surrounding profile scroll. */
@Composable
internal fun SeraProfilePosts(token:String,userId:String) {
    var posts by remember(token,userId) { mutableStateOf<List<SeraPost>>(emptyList()) }
    var loading by remember(token,userId) { mutableStateOf(true) }
    var error by remember(token,userId) { mutableStateOf("") }
    var revision by remember(token,userId) { mutableIntStateOf(0) }
    var tab by remember(token,userId){mutableIntStateOf(0)}
    val mediaOnly=tab==1
    var total by remember(token,userId){mutableStateOf<Int?>(null)}
    LaunchedEffect(token,userId,revision){
        total=withContext(Dispatchers.IO){profilePublishedCount(token,userId)}
    }
    var photo by remember(token,userId){mutableStateOf<String?>(null)}
    var detail by remember(token,userId){mutableStateOf<String?>(null)}
    var page by remember(token,userId){mutableIntStateOf(0)}
    var hasMore by remember(token,userId){mutableStateOf(false)}
    LaunchedEffect(token,userId,revision,page) {
        if (token.isBlank() || userId.isBlank()) return@LaunchedEffect
        loading=true
        val response=withContext(Dispatchers.IO) { loadSeraFeed(token,page=page,authorId=userId) }
        loading=false
        if(response.first!=null){val rows=response.first!!;posts=if(page==0) rows else (posts+rows).distinctBy{it.id};hasMore=rows.size==20;error=""} else error=response.second
    }
    Surface(color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Activity",fontSize=18.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick={page=0;revision++},enabled=!loading){Icon(Icons.Outlined.Refresh,contentDescription="Refresh profile activity")}
            }
            if(!loading && error.isBlank()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        Text((total?:posts.size).toString(), fontWeight=FontWeight.Bold)
                        Text(if(total==null)"Loaded posts" else "Published posts", style=MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        Text(posts.sumOf { it.likes.toLong() }.toString(), fontWeight=FontWeight.Bold)
                        Text("Likes", style=MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        Text(posts.sumOf { it.comments.toLong() }.toString(), fontWeight=FontWeight.Bold)
                        Text("Comments", style=MaterialTheme.typography.labelSmall)
                    }
                }
                Text("Likes and comments for loaded posts", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                FilterChip(selected=tab==0,onClick={tab=0},label={Text("Posts")})
                FilterChip(selected=tab==1,onClick={tab=1},label={Text("Media")})
                FilterChip(selected=tab==2,onClick={tab=2},label={Text("Videos")})
            }
            if(tab==2){SeraProfileVideos(token,userId)} else {
            if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(error.isNotBlank()) {
                Text(error,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                TextButton(onClick={revision++}){Text("Retry")}
            }
            if(!loading&&posts.isEmpty()&&error.isBlank()) Text("Your published posts will appear here.",color=MaterialTheme.colorScheme.onSurfaceVariant)
            val visible=if(mediaOnly)posts.filter{it.imageUrl!=null} else posts
            if(mediaOnly&&visible.isEmpty()&&!loading&&error.isBlank())Text("No images in loaded posts.")
            visible.forEachIndexed { index,post ->
                if(index>0) HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if(post.pinnedAt!=null) Text("Pinned",fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.primary,fontSize=12.sp)
                            Text(if(post.repostOf!=null)"Repost" else "Post",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp)
                        }
                        SeraPostOptions(token,post,owner=true){page=0;revision++}
                    }
                    if(post.title.isNotBlank())Text(post.title,fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onSurface,maxLines=2,overflow=TextOverflow.Ellipsis)
                    val copy=if(post.repostOf!=null)post.repostNote else post.body
                    if(copy.isNotBlank())Text(copy,color=MaterialTheme.colorScheme.onSurface,fontSize=13.sp,lineHeight=20.sp,maxLines=5,overflow=TextOverflow.Ellipsis)
                    post.imageUrl?.let{url->SeraMediaImage(url,"Post image",800,480,Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)).clickable{photo=url},accessToken=token,previewUrl=post.imagePreviewUrl)}
                    TextButton(onClick={detail=post.id}){Text("View post")}
                    Text("${post.likes} likes · ${post.comments} comments",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if(hasMore&&!loading&&error.isBlank())TextButton(onClick={page++}){Text("Load more")}
            }
        }
    }
    photo?.let{SeraMediaLightbox(it,"Post image",token){photo=null}}
    detail?.let{SeraNativePostDetail(token,it){detail=null;page=0;revision++}}
}

private fun profilePublishedCount(token:String,userId:String):Int?=runCatching{
    require(Regex("^[0-9a-fA-F-]{36}$").matches(userId))
    val request=okhttp3.Request.Builder().url(BuildConfig.SUPABASE_URL.trimEnd('/')+"/rest/v1/posts?select=id&status=eq.published&author_id=eq.$userId")
        .header("apikey",BuildConfig.SUPABASE_ANON_KEY).header("Authorization","Bearer $token")
        .header("Prefer","count=exact").header("Range-Unit","items").header("Range","0-0").head().build()
    SeraHttp.client.newCall(request).execute().use{response->if(response.isSuccessful)response.header("Content-Range")?.substringAfterLast('/')?.toIntOrNull() else null}
}.getOrNull()
