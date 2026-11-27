package et.sera.nativeapp
import androidx.compose.foundation.Image
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class SeraAttachmentKind { PHOTO,CAMERA,DOCUMENT,AUDIO,VIDEO,CV,PROFESSIONAL,LOCATION,CONTACT,MEETING }
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun SeraAttachmentStudio(onDismiss:()->Unit,onChoose:(SeraAttachmentKind)->Unit){
    val colors=MaterialTheme.colorScheme
    val surface=colors.surface
    val tile=colors.surfaceVariant
    val ink=colors.onSurface
    val muted=colors.onSurfaceVariant
    val accent=colors.primary
    val state=rememberModalBottomSheetState(skipPartiallyExpanded=false)
    val scope=rememberCoroutineScope()
    val haptics=LocalHapticFeedback.current
    val viewport=LocalConfiguration.current.screenHeightDp.dp
    val choose:(SeraAttachmentKind)->Unit={kind->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onChoose(kind)
    }
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=state,containerColor=surface,contentColor=ink,
        shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp)){
        Column(Modifier.fillMaxWidth().heightIn(min=viewport*.60f,max=viewport*.88f).navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(start=16.dp,end=16.dp,bottom=16.dp)
            .testTag("sera_attachment_studio"),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text("Attachments",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,color=ink);Text("Choose an attachment",style=MaterialTheme.typography.bodySmall,color=muted)}
                if(state.hasPartiallyExpandedState)TextButton(onClick={scope.launch{
                    if(state.currentValue==SheetValue.Expanded)state.partialExpand() else state.expand()
                }}){Text(if(state.currentValue==SheetValue.Expanded)"Show less" else "Show all")}
                IconButton(onClick=onDismiss,modifier=Modifier.size(48.dp)){Icon(Icons.Outlined.Close,"Close attachment studio",tint=muted)}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                AttachmentTile("Photos", "Up to 4 images",Icons.Outlined.PhotoLibrary,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.PHOTO)}
                AttachmentTile("Camera","Take a photo",Icons.Outlined.CameraAlt,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.CAMERA)}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                AttachmentTile("Document","PDF files",Icons.Outlined.Description,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.DOCUMENT)}
                AttachmentTile("Audio","Choose audio",Icons.Outlined.Headphones,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.AUDIO)}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                AttachmentTile("Video","MP4 · up to 5 MB",Icons.Outlined.Videocam,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.VIDEO)}
                AttachmentTile("Profile CV","Choose saved CV",Icons.Outlined.Description,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.CV)}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                AttachmentTile("Sera content","Profile, portfolio or job",Icons.Outlined.Description,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.PROFESSIONAL)}
                AttachmentTile("Location","Enter a map pin",Icons.Outlined.Place,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.LOCATION)}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                AttachmentTile("Contact","Share name and phone",Icons.Outlined.Person,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.CONTACT)}
                AttachmentTile("Meeting","Propose a time",Icons.Outlined.Description,tile,ink,muted,accent,Modifier.weight(1f)){choose(SeraAttachmentKind.MEETING)}
            }
            Text("Private conversation · Up to 5 MB per file",fontSize=12.sp,color=muted)
        }
    }
}
@Composable private fun AttachmentTile(title:String,subtitle:String,icon:androidx.compose.ui.graphics.vector.ImageVector,tile:Color,ink:Color,muted:Color,accent:Color,modifier:Modifier,onClick:()->Unit){
    Column(modifier.heightIn(min=76.dp).clip(RoundedCornerShape(16.dp)).background(tile).clickable(role=Role.Button,onClick=onClick).padding(10.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Icon(icon,null,tint=accent,modifier=Modifier.size(24.dp))
        Text(title,color=ink,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
        Text(subtitle,color=muted,fontSize=11.sp)
    }
}
@Composable internal fun SeraAttachmentThumbnail(file:NativeChatSelection,accent:Color){
    var bitmap by remember(file){mutableStateOf<android.graphics.Bitmap?>(null)}
    LaunchedEffect(file){if(file.mime.startsWith("image/"))bitmap=withContext(Dispatchers.Default){runCatching{val options=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true};android.graphics.BitmapFactory.decodeByteArray(file.bytes,0,file.bytes.size,options);val sample=maxOf(1,maxOf(options.outWidth,options.outHeight)/160);android.graphics.BitmapFactory.decodeByteArray(file.bytes,0,file.bytes.size,android.graphics.BitmapFactory.Options().apply{inSampleSize=sample})}.getOrNull()}}
    val image=bitmap
    if(image!=null)Image(image.asImageBitmap(),"Selected photo",Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),contentScale=ContentScale.Crop)
    else Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha=.12f)),contentAlignment=Alignment.Center){Icon(Icons.Outlined.Description,null,tint=accent)}
}
