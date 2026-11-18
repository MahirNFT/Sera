package et.sera.nativeapp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    LaunchedEffect(token,userId,revision) {
        if (token.isBlank() || userId.isBlank()) return@LaunchedEffect
        loading=true
        val response=withContext(Dispatchers.IO) { loadSeraFeed(token,authorId=userId) }
        loading=false
        if(response.first!=null){posts=response.first!!;error=""} else error=response.second
    }
    Surface(shape=RoundedCornerShape(22.dp),color=Color.White,
        border=BorderStroke(1.dp,Color(0xFFDCEAE8)),modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Your posts",fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color(0xFF173A3F))
                    Text("Pinned posts appear first on your profile",fontSize=12.sp,color=Color(0xFF607478))
                }
                TextButton(onClick={revision++},enabled=!loading){Text("Refresh")}
            }
            if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(error.isNotBlank()) {
                Text(error,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                TextButton(onClick={revision++}){Text("Retry")}
            }
            if(!loading&&posts.isEmpty()&&error.isBlank()) Text("Your published posts will appear here.",color=Color(0xFF607478))
            posts.forEachIndexed { index,post ->
                if(index>0) HorizontalDivider(color=Color(0xFFDCEAE8))
                Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if(post.pinnedAt!=null) Text("📌 Pinned",fontWeight=FontWeight.SemiBold,color=Color(0xFF087E83),fontSize=12.sp)
                            Text(if(post.repostOf!=null)"Repost" else "Post",color=Color(0xFF607478),fontSize=12.sp)
                        }
                        SeraPostOptions(token,post,owner=true){revision++}
                    }
                    if(post.title.isNotBlank())Text(post.title,fontWeight=FontWeight.SemiBold,color=Color(0xFF173A3F),maxLines=2,overflow=TextOverflow.Ellipsis)
                    val copy=if(post.repostOf!=null)post.repostNote else post.body
                    if(copy.isNotBlank())Text(copy,color=Color(0xFF173A3F),fontSize=13.sp,lineHeight=20.sp,maxLines=5,overflow=TextOverflow.Ellipsis)
                    Text("${post.likes} likes · ${post.comments} comments",fontSize=11.sp,color=Color(0xFF607478))
                }
            }
        }
    }
}
