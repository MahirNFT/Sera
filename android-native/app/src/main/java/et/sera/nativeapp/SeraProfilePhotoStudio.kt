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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

private data class ProfileCrop(val bitmap:Bitmap,val bytes:ByteArray,val source:Bitmap)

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
    return cropProfileBitmap(src,cover,.5f,.5f,1f)
}

private fun cropProfileBitmap(src:Bitmap,cover:Boolean,x:Float,y:Float,zoom:Float):ProfileCrop {
    val ratio=if(cover)2.5f else 1f
    val w=(minOf(src.width,(src.height*ratio).toInt())/zoom.coerceIn(1f,3f)).toInt().coerceAtLeast(1)
    val h=minOf(src.height,(w/ratio).toInt()).coerceAtLeast(1)
    val cropped=Bitmap.createBitmap(src,((src.width-w)*x.coerceIn(0f,1f)).toInt(),((src.height-h)*y.coerceIn(0f,1f)).toInt(),w,h)
    val targetW=minOf(w,if(cover)1200 else 640)
    val scaled=Bitmap.createScaledBitmap(cropped,targetW,(targetW/ratio).toInt().coerceAtLeast(1),true)
    val out=ByteArrayOutputStream()
    check(scaled.compress(Bitmap.CompressFormat.JPEG,86,out))
    val bytes=out.toByteArray()
    require(bytes.size<=2*1024*1024)
    return ProfileCrop(scaled,bytes,src)
}

@Composable internal fun SeraProfilePhotoStudio(token:String,userId:String,cover:Boolean,onDismiss:()->Unit,onSaved:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var selected by remember{mutableStateOf<Uri?>(null)}
    var crop by remember{mutableStateOf<ProfileCrop?>(null)}
    var busy by remember{mutableStateOf(false)}
    var feedback by remember{mutableStateOf("")}
    var x by remember{mutableFloatStateOf(.5f)}
    var y by remember{mutableFloatStateOf(.5f)}
    var zoom by remember{mutableFloatStateOf(1f)}
    fun recrop(){
        val source=crop?.source?:return
        busy=true
        scope.launch{
            val result=withContext(Dispatchers.IO){runCatching{cropProfileBitmap(source,cover,x,y,zoom)}}
            result.onSuccess{crop=it}.onFailure{feedback="Unable to adjust crop."}
            busy=false
        }
    }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()){bitmap->
        if(bitmap!=null){
            busy=true;feedback="";x=.5f;y=.5f;zoom=1f;crop=null;selected=null
            scope.launch{
                val result=withContext(Dispatchers.IO){runCatching{cropProfileBitmap(bitmap,cover,.5f,.5f,1f)}}
                result.onSuccess{crop=it;selected=Uri.EMPTY}.onFailure{feedback="Could not prepare camera photo."}
                busy=false
            }
        }
    }
    fun openCamera(){runCatching{camera.launch(null)}.onFailure{feedback="Camera unavailable. Choose a photo instead."}}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(granted)openCamera() else feedback="Camera permission denied."}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null){
            busy=true;feedback="";crop=null;selected=null;x=.5f;y=.5f;zoom=1f
            scope.launch{
                val result=withContext(Dispatchers.IO){runCatching{prepareProfileCrop(context,uri,cover)}}
                result.onSuccess{crop=it;selected=uri}.onFailure{feedback="Could not prepare this image. Choose another photo."}
                busy=false
            }
        }
    }
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text(if(cover)"Cover photo" else "Profile photo")},
        text={Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(if(cover)"Adjust the landscape crop before saving." else "Adjust the square crop before saving.")
            crop?.let{Image(it.bitmap.asImageBitmap(),"Cropped photo preview",Modifier.fillMaxWidth().aspectRatio(if(cover)2.5f else 1f).clip(if(cover)RoundedCornerShape(12.dp) else CircleShape),contentScale=ContentScale.Crop)}
            if(crop!=null){
                Text("Zoom",style=MaterialTheme.typography.labelSmall)
                Slider(value=zoom,onValueChange={zoom=it},onValueChangeFinished={recrop()},valueRange=1f..3f,enabled=!busy)
                Text("Horizontal position",style=MaterialTheme.typography.labelSmall)
                Slider(value=x,onValueChange={x=it},onValueChangeFinished={recrop()},enabled=!busy)
                Text("Vertical position",style=MaterialTheme.typography.labelSmall)
                Slider(value=y,onValueChange={y=it},onValueChangeFinished={recrop()},enabled=!busy)
            }
            OutlinedButton(onClick={
                if(androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)openCamera()
                else permission.launch(android.Manifest.permission.CAMERA)
            },enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Take photo")}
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
