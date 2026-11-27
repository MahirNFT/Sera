package et.sera.nativeapp

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ExitToApp
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
fun SeraProfile(identity: String, loading: Boolean, error: String, onRetry: () -> Unit, onSignOut: () -> Unit, token: String = "", userId: String = "", avatarUrl: String? = null, editRequested:Boolean=false,onEditConsumed:()->Unit={}) {
    val scheme = MaterialTheme.colorScheme
    val profileInk = scheme.onSurface
    val profileTeal = scheme.primary
    val profileMuted = scheme.onSurfaceVariant
    val profileLine = scheme.outlineVariant
    var portfolioExpanded by remember { mutableStateOf(false) }
    var photoSheet by remember(userId) { mutableStateOf(false) }
    var coverSheet by remember(userId) { mutableStateOf(false) }
    var coverUrl by remember(userId,token) { mutableStateOf<String?>(null) }
    var refreshedAvatar by remember(userId,token) { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(editRequested){if(editRequested){editing=true;onEditConsumed()}}
    var changingPassword by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    val context=androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(userId,token,reload) {
        if(userId.isNotBlank() && token.isNotBlank()) {
            coroutineScope {
                // Cover and avatar refreshes are independent and should not block each other.
                val cover=async(Dispatchers.IO){signedPostImage(token,"$userId/cover/profile.jpg","sera-account-private")}
                val avatar=if(reload>0)async(Dispatchers.IO){loadSeraCurrentAvatar(token,userId)} else null
                // Apply each result on its own completion, keeping account-keyed UI state.
                if(avatar!=null)launch { avatar.await()?.let{refreshedAvatar=it} }
                cover.await()?.let{coverUrl=it}
            }
        }
    }
    var details by remember(userId,token) { mutableStateOf<NativeProfileFields?>(null) }
    var savedDetails by remember(userId,token){mutableStateOf(false)}
    LaunchedEffect(token, userId, reload) {
        if (token.isNotBlank() && userId.isNotBlank()) {
            val cache=SeraScreenCache(context,userId)
            val started=android.os.SystemClock.elapsedRealtime()
            val generation=withContext(Dispatchers.IO){cache.generation()}
            if(details==null)withContext(Dispatchers.IO){cache.readProfile()}?.let{details=it;savedDetails=true}
            SeraPerformance.record("profile_cache",started)
            val freshStarted=android.os.SystemClock.elapsedRealtime()
            val result=withContext(Dispatchers.IO){loadNativeProfile(token,userId)}
            SeraPerformance.record("profile_refresh",freshStarted,if(result.first!=null)200 else 0)
            if(result.first!=null){details=result.first;savedDetails=false;withContext(Dispatchers.IO){runCatching{cache.writeProfile(result.first!!,generation)}}}
            else if(result.second.contains("HTTP 401")||result.second.contains("HTTP 403")||result.second.contains("Profile not found")){details=null;savedDetails=false;withContext(Dispatchers.IO){runCatching{cache.clearProfile()}}}
        }
    }
    if (changingPassword && token.isNotBlank()) SeraNativeChangePassword(token, onDismiss = { changingPassword = false })
    if (editing && token.isNotBlank() && userId.isNotBlank()) SeraNativeProfileEditor(token, userId, onDismiss = { editing = false }, onSaved = { editing = false; details=null; savedDetails=false; reload++; onRetry() })
    val name = details?.fullName?.takeIf { it.isNotBlank() } ?: identity.lineSequence().firstOrNull().orEmpty().ifBlank { "SERA member" }
    val email = identity.lineSequence().drop(1).firstOrNull().orEmpty()
    val canEdit = token.isNotBlank() && userId.isNotBlank()
    if(photoSheet && canEdit) SeraProfilePhotoStudio(token,userId,false,{photoSheet=false},{photoSheet=false;reload++;onRetry()})
    if(coverSheet && canEdit) SeraProfilePhotoStudio(token,userId,true,{coverSheet=false},{coverSheet=false;reload++;onRetry()})
    val displayedAvatar=refreshedAvatar ?: avatarUrl
    val verified by produceState(false,token,userId,reload){value=canEdit&&withContext(Dispatchers.IO){userId in identityBadges(token,listOf(userId))}}
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Surface(color = scheme.surface) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(208.dp)) {
                    Canvas(Modifier.fillMaxWidth().height(166.dp).background(Brush.linearGradient(listOf(Color(0xFF272C35), Color(0xFF8998AF))))) {
                        drawPath(Path().apply { moveTo(0f,size.height); lineTo(size.width*.36f,0f); lineTo(size.width*.46f,0f); lineTo(size.width*.12f,size.height); close() }, Color.White.copy(alpha=.045f))
                        drawPath(Path().apply { moveTo(size.width*.45f,0f); lineTo(size.width*.65f,0f); lineTo(size.width*.94f,size.height); lineTo(size.width*.76f,size.height); close() }, Color.White.copy(alpha=.08f))
                    }
                    coverUrl?.let{SeraMediaImage(it,"Cover photo",1200,480,Modifier.fillMaxWidth().height(166.dp),accessToken=token)}
                    if(canEdit) IconButton(onClick={coverSheet=true},modifier=Modifier.align(Alignment.TopEnd).padding(8.dp).size(48.dp)){
                        Surface(shape=CircleShape,color=scheme.surface,modifier=Modifier.size(36.dp)){
                            Box(contentAlignment=Alignment.Center){Icon(Icons.Outlined.PhotoCamera,"Change cover photo",modifier=Modifier.size(19.dp))}
                        }
                    }
                    Box(Modifier.align(Alignment.BottomStart).padding(start = 18.dp).size(88.dp)
                        .clip(CircleShape).background(scheme.surface).padding(4.dp)
                        .clip(CircleShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
                        if (!displayedAvatar.isNullOrBlank()) SeraMediaImage(url = displayedAvatar, description = "Profile photo", widthPx = 256, heightPx = 256, modifier = Modifier.fillMaxSize(), accessToken=token)
                        else Text(name.take(1).uppercase(), color = scheme.onPrimaryContainer, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    }
                    if (canEdit) IconButton(onClick = { photoSheet = true }, modifier = Modifier.align(Alignment.BottomStart).offset(x = 69.dp, y = 4.dp).size(48.dp)) {
                        Surface(shape = CircleShape, color = scheme.primary, border = BorderStroke(2.dp, scheme.surface), modifier = Modifier.size(30.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.PhotoCamera, contentDescription = "Change profile photo", tint = scheme.onPrimary, modifier = Modifier.size(16.dp)) }
                        }
                    }
                    if (canEdit) FilledTonalButton(onClick = { editing = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = scheme.secondaryContainer, contentColor = profileTeal)) {
                        Icon(Icons.Outlined.EditNote, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("Edit profile")
                    }
                }
                Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){Text(name,fontSize=25.sp,lineHeight=30.sp,fontWeight=FontWeight.Bold,color=profileInk,modifier=Modifier.weight(1f,fill=false));if(verified)SeraIdentityBadge()}
                    Text(details?.headline?.takeIf { it.isNotBlank() } ?: "Your professional profile", color = profileMuted, fontSize = 14.sp)
                    details?.location?.takeIf { it.isNotBlank() }?.let { Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(4.dp)) { Icon(Icons.Outlined.LocationOn,null,Modifier.size(16.dp),tint=profileMuted); Text(it,color=profileMuted,fontSize=13.sp) } }
                    if (canEdit) FilledTonalButton(onClick = {
                        val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, listOfNotNull(name, details?.headline, details?.location).filter { it.isNotBlank() }.joinToString("\n"))
                        }
                        context.startActivity(android.content.Intent.createChooser(share, "Share profile"))
                    }, modifier=Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Share,null,Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Share") }
                }
            }
        }
        HorizontalDivider(color=profileLine)
        Surface(color = scheme.surface) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if(savedDetails)Text("Saved profile · checking for updates",style=MaterialTheme.typography.bodySmall,color=profileMuted)
                Text("About", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = profileInk)
                Text(details?.summary?.takeIf { it.isNotBlank() } ?: "Introduce yourself and share what you bring to your work.", color = profileMuted, fontSize = 14.sp, lineHeight = 21.sp)
                HorizontalDivider(color = profileLine)
                Text("Skills", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = profileTeal)
                Text(details?.skills?.takeIf { it.isNotBlank() } ?: "Add the skills that define your expertise.", color = profileMuted, fontSize = 14.sp, lineHeight = 21.sp)
                if (canEdit) TextButton(onClick = { editing = true }, contentPadding = PaddingValues(0.dp)) { Text("Update professional details", color = profileTeal) }
            }
        }
        if(canEdit) {
            HorizontalDivider(color=profileLine)
            TextButton(onClick={portfolioExpanded=!portfolioExpanded},modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)){Text("Professional portfolio",Modifier.weight(1f));Icon(Icons.Outlined.ChevronRight,null)}
            if(portfolioExpanded) SeraPortfolioSettings(token,userId)
            HorizontalDivider(color=profileLine)
            SeraProfilePosts(token,userId)
        }
        if(canEdit) Surface(shape=RoundedCornerShape(22.dp),color=scheme.surface,border=BorderStroke(1.dp,profileLine)){Box(Modifier.fillMaxWidth().padding(18.dp)){SeraPresenceSettings(token,userId)}}
        if(canEdit) Surface(shape=RoundedCornerShape(22.dp),color=scheme.surface,border=BorderStroke(1.dp,profileLine)){Box(Modifier.fillMaxWidth().padding(18.dp)){SeraUsernameSettings(token,userId)}}
        if (loading) SeraLoadingCards(count = 1)
        if (error.isNotBlank()) { Text(error, color = MaterialTheme.colorScheme.error); TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) } }
        Surface(shape = RoundedCornerShape(22.dp), color = scheme.surface, border = BorderStroke(1.dp, profileLine)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                if (token.isNotBlank()) TextButton(onClick = { changingPassword = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(Icons.Outlined.Lock, null, Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)); Text("Change password", Modifier.weight(1f), color = profileInk); Icon(Icons.Outlined.ChevronRight, null)
                }
                HorizontalDivider(color = profileLine)
                TextButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(Icons.Outlined.ExitToApp, null, Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)); Text(stringResource(R.string.sign_out), Modifier.weight(1f), color = profileInk); Icon(Icons.Outlined.ChevronRight, null)
                }
            }
        }
    }
}
