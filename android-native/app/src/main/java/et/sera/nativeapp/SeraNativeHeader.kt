package et.sera.nativeapp

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


@Composable internal fun SeraAccountAvatar(name:String,url:String?,size:Int=36){
    val initials=name.trim().split(Regex("\\s+")).filter{it.isNotBlank()}.take(2).joinToString(""){it.take(1).uppercase()}.ifBlank{"S"}
    Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),contentAlignment=Alignment.Center){
        if(!url.isNullOrBlank())SeraMediaImage(url,"Profile photo",128,128,Modifier.fillMaxSize())
        else Text(initials,fontSize=(size*.39f).sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onPrimaryContainer)
    }
}
@Composable internal fun SeraNativeHeader(
    notificationCount:Int=0,inboxCount:Int=0,section:String,canCompose:Boolean,onCompose:()->Unit,showCreate:Boolean,
    onMessaging:()->Unit,onSearch:()->Unit,onNotifications:()->Unit,onMenu:()->Unit,
    avatarUrl:String?=null,profileName:String="SERA member",profileHeadline:String="",identityVerified:Boolean=false,
    onProfile:()->Unit={},onEditProfile:()->Unit={},onSettings:()->Unit={},onSignOut:()->Unit={},showMessaging:Boolean=true,onHome:()->Unit={}
){
    val colors=MaterialTheme.colorScheme
    val haptics=androidx.compose.ui.platform.LocalHapticFeedback.current
    val tick={haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)}
    Surface(color=colors.surface.copy(alpha=.97f),shadowElevation=0.dp,tonalElevation=0.dp){
        Column{
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal=8.dp).testTag("sera_signature_header"),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.weight(1f),contentAlignment=Alignment.CenterStart){
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role=Role.Button){tick();onHome()}.semantics{contentDescription="Sera, home"}.testTag("sera_header_home"),contentAlignment=Alignment.Center){SeraOfficialMark(34.dp)}
                }
                IconButton(onClick={tick();onSearch()},modifier=Modifier.size(48.dp).testTag("sera_header_search")){SeraSignatureGlyph("Search",colors.onSurface,description=stringResource(R.string.sera_nav_search),size=25.dp)}
                IconButton(onClick={tick();onNotifications()},modifier=Modifier.size(48.dp).testTag("sera_header_notifications")){
                    BadgedBox(badge={SeraUnreadBadge(notificationCount)}){SeraSignatureGlyph("NotificationsNone",colors.onSurface,description=if(notificationCount>0)stringResource(R.string.sera_nav_unread_notifications,notificationCount) else stringResource(R.string.notifications),size=25.dp)}
                }
                IconButton(onClick={tick();onMenu()},modifier=Modifier.size(48.dp).testTag("sera_header_menu")){SeraSignatureGlyph("Menu",colors.onSurface,description=stringResource(R.string.sera_nav_menu),size=25.dp)}
            }
            HorizontalDivider(thickness=.5.dp,color=colors.outlineVariant.copy(alpha=.7f))
        }
    }
}
@Composable private fun SeraUnreadBadge(count:Int){if(count>0)Badge(containerColor=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary){Text(if(count>99)"99+" else count.toString(),fontSize=10.sp,fontWeight=FontWeight.SemiBold)}}
