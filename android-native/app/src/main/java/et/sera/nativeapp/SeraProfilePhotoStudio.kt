package et.sera.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private data class ProfileCrop(val bitmap:Bitmap,val bytes:ByteArray)

private fun prepareProfileCrop(context:Context,uri:Uri,cover:Boolean):ProfileCrop {
    val resolver=context.contentResolver
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,bounds)}
    require(bounds.outWidth>0&&bounds.outHeight>0)
    var sample=1
    while(maxOf(bounds.outWidth,bounds.outHeight)/sample>2400)sample*=2
    val decoded=resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Unreadable image")
    val orientation=runCatching{resolver.openInputStream(uri)?.use{ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)}}.getOrNull()
    val matrix=Matrix()
    when(orientation){
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL->matrix.setScale(-1f,1f)
        ExifInterface.ORIENTATION_ROTATE_180->matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL->matrix.setScale(1f,-1f)
        ExifInterface.ORIENTATION_TRANSPOSE->{matrix.setRotate(90f);matrix.postScale(-1f,1f)}
        ExifInterface.ORIENTATION_ROTATE_90->matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE->{matrix.setRotate(-90f);matrix.postScale(-1f,1f)}
        ExifInterface.ORIENTATION_ROTATE_270->matrix.setRotate(-90f)
    }
    val src=if(matrix.isIdentity)decoded else Bitmap.createBitmap(decoded,0,0,decoded.width,decoded.height,matrix,true)
    val ratio=if(cover)2.5f else 1f
    val w=minOf(src.width,(src.height*ratio).toInt()).coerceAtLeast(1)
    val h=minOf(src.height,(w/ratio).toInt()).coerceAtLeast(1)
    val cropped=Bitmap.createBitmap(src,(src.width-w)/2,(src.height-h)/2,w,h)
    val targetW=minOf(w,if(cover)1200 else 640)
    val scaled=Bitmap.createScaledBitmap(cropped,targetW,(targetW/ratio).toInt().coerceAtLeast(1),true)
    val out=ByteArrayOutputStream()
    check(scaled.compress(Bitmap.CompressFormat.JPEG,86,out))
    val bytes=out.toByteArray()
    require(bytes.size<=2*1024*1024)
    return ProfileCrop(scaled,bytes)
}

@Composable internal fun SeraProfilePhotoStudio(token:String,userId:String,cover:Boolean,onDismiss:()->Unit,onSaved:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var selected by remember{mutableStateOf<Uri?>(null)}
    var crop by remember{mutableStateOf<ProfileCrop?>(null)}
    var busy by remember{mutableStateOf(false)}
    var feedback by remember{mutableStateOf("")}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null){
            busy=true;feedback="";crop=null;selected=null
            scope.launch{
                val result=withContext(Dispatchers.IO){runCatching{prepareProfileCrop(context,uri,cover)}}
                result.onSuccess{crop=it;selected=uri}.onFailure{feedback="Could not prepare this image. Choose another photo."}
                busy=false
            }
        }
    }
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text(if(cover)"Cover photo" else "Profile photo")},
        text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(if(cover)"Preview the centered landscape crop before saving." else "Preview the centered square crop before saving.")
            crop?.let{Image(it.bitmap.asImageBitmap(),"Cropped photo preview",Modifier.fillMaxWidth().aspectRatio(if(cover)2.5f else 1f).clip(if(cover)RoundedCornerShape(12.dp) else CircleShape),contentScale=ContentScale.Crop)}
            OutlinedButton(onClick={picker.launch("image/*")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(crop==null)"Choose photo" else "Choose another photo")}
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(feedback.isNotBlank())Text(feedback,color=MaterialTheme.colorScheme.error)
        }},confirmButton={TextButton(enabled=!busy&&crop!=null&&selected!=null,onClick={
            val uri=selected?:return@TextButton
            val bytes=crop?.bytes?:return@TextButton
            busy=true;feedback=""
            scope.launch{
                val error=withContext(Dispatchers.IO){uploadAccountFile(context,token,userId,uri,if(cover)"cover" else "avatar",bytes)}
                busy=false
                if(error.isBlank())onSaved() else feedback=error
            }
        }){Text("Save photo")}},dismissButton={TextButton(onClick=onDismiss,enabled=!busy){Text("Cancel")}})
}
