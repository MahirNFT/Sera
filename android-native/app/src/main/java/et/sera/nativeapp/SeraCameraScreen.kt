package et.sera.nativeapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfDocument
import android.media.MediaMetadataRetriever
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.ByteArrayOutputStream

private enum class CameraMode { PHOTO, VIDEO, DOCUMENT }
private enum class CameraQuality(val label:String,val quality:Quality){SD("480p",Quality.SD),HD("720p",Quality.HD),FHD("1080p",Quality.FHD),UHD("4K",Quality.UHD)}
internal enum class SeraPhotoEdit { ROTATE, SQUARE, MONOCHROME, WARM, BRIGHTEN }
internal const val SERA_CAMERA_LIMIT=5*1024*1024
private val cameraTeal=Color(0xFF087E83)
private fun granted(c:Context,p:String)=ContextCompat.checkSelfPermission(c,p)==PackageManager.PERMISSION_GRANTED
private fun cameraTemp(c:Context,ext:String)=File.createTempFile("capture-",".${ext}",File(c.cacheDir,"sera_camera").apply{mkdirs()})
internal fun seraCameraPhoto(file:File):NativeChatSelection{
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    BitmapFactory.decodeFile(file.path,bounds)
    require(bounds.outWidth>0&&bounds.outHeight>0){"Unreadable photo"}
    var sample=1
    while(maxOf(bounds.outWidth,bounds.outHeight)/sample>2000)sample*=2
    val original=BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=sample})?:error("Unreadable photo")
    val orientation=runCatching{ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)}.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix=Matrix().apply{when(orientation){
        ExifInterface.ORIENTATION_ROTATE_90->postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180->postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270->postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL->postScale(-1f,1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL->postScale(1f,-1f)
        ExifInterface.ORIENTATION_TRANSPOSE->{postRotate(90f);postScale(-1f,1f)}
        ExifInterface.ORIENTATION_TRANSVERSE->{postRotate(270f);postScale(-1f,1f)}
    }}
    val bitmap=Bitmap.createBitmap(original,0,0,original.width,original.height,matrix,true)
    try{
        val output=ByteArrayOutputStream()
        var quality=90
        do{output.reset();check(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,output));quality-=10}while(output.size()>SERA_CAMERA_LIMIT&&quality>=40)
        require(output.size() in 1..SERA_CAMERA_LIMIT){"Photo exceeds 5 MB"}
        return NativeChatSelection("Photo-${System.currentTimeMillis()}.jpg","image/jpeg",output.toByteArray())
    }finally{if(bitmap!==original)bitmap.recycle();original.recycle()}
}
internal fun seraCameraDocument(pages:List<NativeChatSelection>):NativeChatSelection{
    require(pages.size in 1..4&&pages.all{it.mime=="image/jpeg"})
    val doc=PdfDocument()
    try{
        pages.forEachIndexed{i,file->
            val bitmap=BitmapFactory.decodeByteArray(file.bytes,0,file.bytes.size)?:error("Unreadable page")
            try{
                val width=595;val height=842
                val page=doc.startPage(PdfDocument.PageInfo.Builder(width,height,i+1).create())
                val factor=minOf((width-32f)/bitmap.width,(height-32f)/bitmap.height)
                val w=bitmap.width*factor;val h=bitmap.height*factor
                page.canvas.drawBitmap(bitmap,null,android.graphics.RectF((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2),android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                doc.finishPage(page)
            }finally{bitmap.recycle()}
        }
        val output=ByteArrayOutputStream();doc.writeTo(output)
        require(output.size() in 1..SERA_CAMERA_LIMIT){"PDF exceeds 5 MB. Use fewer pages."}
        return NativeChatSelection("Document-${System.currentTimeMillis()}.pdf","application/pdf",output.toByteArray())
    }finally{doc.close()}
}
internal fun seraCameraRotate(file:NativeChatSelection)=seraCameraEdit(file,SeraPhotoEdit.ROTATE)
internal fun seraCameraEdit(file:NativeChatSelection,edit:SeraPhotoEdit):NativeChatSelection{
    require(file.mime=="image/jpeg")
    val original=BitmapFactory.decodeByteArray(file.bytes,0,file.bytes.size)?:error("Unreadable photo")
    val edited=when(edit){
        SeraPhotoEdit.ROTATE->Bitmap.createBitmap(original,0,0,original.width,original.height,Matrix().apply{postRotate(90f)},true)
        SeraPhotoEdit.SQUARE->{val side=minOf(original.width,original.height);Bitmap.createBitmap(original,(original.width-side)/2,(original.height-side)/2,side,side)}
        else->Bitmap.createBitmap(original.width,original.height,Bitmap.Config.ARGB_8888).also{output->
            val matrix=android.graphics.ColorMatrix()
            when(edit){
                SeraPhotoEdit.MONOCHROME->matrix.setSaturation(0f)
                SeraPhotoEdit.WARM->matrix.set(floatArrayOf(1.06f,0f,0f,0f,5f,0f,1.01f,0f,0f,0f,0f,0f,.94f,0f,0f,0f,0f,0f,1f,0f))
                SeraPhotoEdit.BRIGHTEN->matrix.set(floatArrayOf(1f,0f,0f,0f,18f,0f,1f,0f,0f,18f,0f,0f,1f,0f,18f,0f,0f,0f,1f,0f))
                else->Unit
            }
            android.graphics.Canvas(output).drawBitmap(original,0f,0f,android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply{colorFilter=android.graphics.ColorMatrixColorFilter(matrix)})
        }
    }
    try{val out=ByteArrayOutputStream();var quality=90;do{out.reset();check(edited.compress(Bitmap.CompressFormat.JPEG,quality,out));quality-=10}while(out.size()>SERA_CAMERA_LIMIT&&quality>=40);require(out.size() in 1..SERA_CAMERA_LIMIT);return file.copy(bytes=out.toByteArray())}finally{if(edited!==original)edited.recycle();original.recycle()}
}
private fun cameraVideo(file:File):NativeChatSelection{
    require(file.length() in 1..SERA_CAMERA_LIMIT.toLong()){"Video exceeds 5 MB"}
    val retriever=MediaMetadataRetriever()
    val duration=try{retriever.setDataSource(file.path);require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)=="yes"){"No video frames"};retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull()?:0}finally{retriever.release()}
    require(duration>0){"Video is empty"}
    val bytes=file.readBytes();require(bytes.size>=12&&String(bytes,4,4)=="ftyp"){"Invalid MP4"}
    return NativeChatSelection("Video-${System.currentTimeMillis()}.mp4","video/mp4",bytes,duration)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun SeraCameraScreen(recipient:String,onDismiss:()->Unit,onMedia:(List<NativeChatSelection>)->Unit,draftUser:String?=null,draftThread:String?=null){
    val context=LocalContext.current
    val language=androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    fun tr(s:String)=seraCameraLabel(language,s)
    val owner=LocalLifecycleOwner.current
    val executor=remember(context){ContextCompat.getMainExecutor(context)}
    val scope=rememberCoroutineScope()
    var permission by remember{mutableStateOf(granted(context,Manifest.permission.CAMERA))}
    var mode by remember{mutableStateOf(CameraMode.PHOTO)}
    var quality by remember{mutableStateOf(CameraQuality.HD)}
    var availableQualities by remember{mutableStateOf(listOf(CameraQuality.SD,CameraQuality.HD))}
    var front by remember{mutableStateOf(false)}
    var flash by remember{mutableIntStateOf(ImageCapture.FLASH_MODE_OFF)}
    var grid by remember{mutableStateOf(false)}
    var sound by remember{mutableStateOf(false)}
    var camera by remember{mutableStateOf<Camera?>(null)}
    var photo by remember{mutableStateOf<ImageCapture?>(null)}
    var video by remember{mutableStateOf<VideoCapture<Recorder>?>(null)}
    var recording by remember{mutableStateOf<Recording?>(null)}
    var paused by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var seconds by remember{mutableLongStateOf(0L)}
    var error by remember{mutableStateOf("")}
    var items by remember{mutableStateOf<List<NativeChatSelection>>(emptyList())}
    var review by remember{mutableStateOf(false)}
    var draftStore by remember(draftUser,draftThread){mutableStateOf<SeraCameraDraftStore?>(null)}
    var draftReady by remember(draftUser,draftThread){mutableStateOf(draftUser==null||draftThread==null)}
    var draftSaved by remember{mutableStateOf(false)}
    var handingOff by remember{mutableStateOf(false)}
    val draftMutex=remember{Mutex()}
    var selected by remember{mutableIntStateOf(0)}
    var timer by remember{mutableIntStateOf(0)}
    var countdown by remember{mutableIntStateOf(0)}
    var undo by remember{mutableStateOf<NativeChatSelection?>(null)}
    var editDialog by remember{mutableStateOf<String?>(null)}
    var textOverlay by remember{mutableStateOf("")}
    var textTop by remember{mutableStateOf(false)}
    var clipRange by remember{mutableStateOf(0f..1f)}
    var clipDuration by remember{mutableLongStateOf(0L)}
    var muteClip by remember{mutableStateOf(false)}
    var alive by remember{mutableStateOf(true)}
    val previewView=remember(context){PreviewView(context).apply{implementationMode=PreviewView.ImplementationMode.COMPATIBLE;scaleType=PreviewView.ScaleType.FILL_CENTER}}
    val cameraPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){permission=it}
    val micPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){sound=it}
    LaunchedEffect(Unit){if(!permission)cameraPermission.launch(Manifest.permission.CAMERA)}
    DisposableEffect(owner){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP)runCatching{recording?.stop()}};owner.lifecycle.addObserver(observer);onDispose{owner.lifecycle.removeObserver(observer);alive=false;runCatching{recording?.stop()}}}
    DisposableEffect(permission,mode,front,review,owner,quality){
        var active=true
        var provider:ProcessCameraProvider?=null
        var uses:List<UseCase> = emptyList()
        camera=null;photo=null;video=null
        if(permission&&!review){
            val future=ProcessCameraProvider.getInstance(context)
            future.addListener({
                if(active)try{
                    val p=future.get();provider=p
                    val selector=if(front)CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    val preview=Preview.Builder().build().also{it.setSurfaceProvider(previewView.surfaceProvider)}
                    val capture=if(mode==CameraMode.VIDEO)null else ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).setFlashMode(flash).build()
                    val movie=if(mode==CameraMode.VIDEO)VideoCapture.withOutput(Recorder.Builder().setQualitySelector(QualitySelector.from(quality.quality,FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))).build()) else null
                    uses=listOfNotNull(preview,capture,movie)
                    camera=p.bindToLifecycle(owner,selector,*uses.toTypedArray());photo=capture;video=movie
                    val supported=camera?.cameraInfo?.let{QualitySelector.getSupportedQualities(it)}.orEmpty()
                    availableQualities=CameraQuality.entries.filter{it.quality in supported}.ifEmpty{listOf(CameraQuality.SD,CameraQuality.HD)}
                    error=""
                }catch(e:Exception){error="Camera unavailable. Try switching cameras or use Gallery.";camera=null;photo=null;video=null}
            },executor)
        }
        onDispose{active=false;runCatching{recording?.stop()};provider?.let{p->if(uses.isNotEmpty())runCatching{p.unbind(*uses.toTypedArray())}};previewView.setOnTouchListener(null)}
    }
    LaunchedEffect(camera,flash){photo?.flashMode=flash}
    DisposableEffect(camera){
        val current=camera
        val scale=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
            override fun onScale(detector:ScaleGestureDetector):Boolean{val bound=current?:return false;val zoom=bound.cameraInfo.zoomState.value?:return false;bound.cameraControl.setZoomRatio((zoom.zoomRatio*detector.scaleFactor).coerceIn(zoom.minZoomRatio,zoom.maxZoomRatio));return true}
        })
        previewView.setOnTouchListener{_,event->scale.onTouchEvent(event);if(event.action==MotionEvent.ACTION_UP&&!scale.isInProgress&&current!=null){runCatching{current.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(previewView.meteringPointFactory.createPoint(event.x,event.y)).build())}};true}
        onDispose{previewView.setOnTouchListener(null)}
    }
    fun accept(file:NativeChatSelection){if(!alive)return;undo=null;items=if(mode==CameraMode.VIDEO)listOf(file) else (items+file).take(4);selected=items.lastIndex;review=true}
    fun takePhoto(){
        val capture=photo?:return
        if(busy||items.size>=4)return
        busy=true;error=""
        val file=try{cameraTemp(context,"jpg")}catch(e:Exception){busy=false;error="Storage unavailable";return}
        capture.targetRotation=previewView.display?.rotation?:android.view.Surface.ROTATION_0
        capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),executor,object:ImageCapture.OnImageSavedCallback{
            override fun onImageSaved(result:ImageCapture.OutputFileResults){
                if(!alive){file.delete();return}
                scope.launch{try{val selected=withContext(Dispatchers.IO){try{seraCameraPhoto(file)}finally{file.delete()}};accept(selected)}catch(e:Exception){error=e.message?:"Photo failed"}finally{busy=false}}
            }
            override fun onError(exception:ImageCaptureException){file.delete();if(alive){busy=false;error="Photo capture failed. Try again."}}
        })
    }
    fun record(){
        if(recording!=null){recording?.stop();return}
        val capture=video?:return
        if(busy)return
        busy=true;seconds=0;paused=false;error=""
        val file=try{cameraTemp(context,"mp4")}catch(e:Exception){busy=false;error="Storage unavailable";return}
        try{
            capture.targetRotation=previewView.display?.rotation?:android.view.Surface.ROTATION_0
            var pending=capture.output.prepareRecording(context,FileOutputOptions.Builder(file).setFileSizeLimit(4_700_000L).setDurationLimitMillis(30_000L).build())
            if(sound&&granted(context,Manifest.permission.RECORD_AUDIO))pending=pending.withAudioEnabled()
            recording=pending.start(executor){event->
                if(event is VideoRecordEvent.Status&&alive)seconds=event.recordingStats.recordedDurationNanos/1_000_000_000
                if(event is VideoRecordEvent.Finalize){
                    if(!alive){file.delete()}else{
                        recording=null;paused=false
                        scope.launch{try{
                            require(event.error in listOf(VideoRecordEvent.Finalize.ERROR_NONE,VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED,VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED)){"Recording interrupted"}
                            val selected=withContext(Dispatchers.IO){try{cameraVideo(file)}finally{file.delete()}}
                            accept(selected)
                        }catch(e:Exception){file.delete();error=e.message?:"Video failed"}finally{busy=false}}
                    }
                }
            }
        }catch(e:Exception){file.delete();recording=null;busy=false;error="Recording unavailable. Try silent video."}
    }
    fun shutter(){if(mode==CameraMode.VIDEO){record();return};if(timer==0){takePhoto();return};if(busy)return;busy=true;scope.launch{try{for(n in timer downTo 1){countdown=n;delay(1000)}}finally{countdown=0;busy=false};if(alive)takePhoto()}}
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){uri->
        if(uri!=null){busy=true;scope.launch{try{val file=withContext(Dispatchers.IO){
            val imported=selectChatFile(context,uri)
            if(imported.mime.startsWith("image/")){val temp=cameraTemp(context,"jpg");try{temp.writeBytes(imported.bytes);seraCameraPhoto(temp)}finally{temp.delete()}}else imported
        };items=listOf(file);mode=if(file.mime=="video/mp4")CameraMode.VIDEO else CameraMode.PHOTO;selected=0;review=true}catch(e:Exception){error=e.message?:"Could not import media"}finally{busy=false}}}
    }
    LaunchedEffect(draftUser,draftThread){
        if(draftUser!=null&&draftThread!=null){try{val store=withContext(Dispatchers.IO){SeraCameraDraftStore(context)};draftStore=store;val saved=withContext(Dispatchers.IO){store.load(draftUser,draftThread)};if(saved!=null){mode=CameraMode.valueOf(saved.mode);items=saved.items;selected=0;review=true;draftSaved=true}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error="Private draft unavailable. You can capture new media."}finally{draftReady=true}}
    }
    LaunchedEffect(items,mode,draftReady){
        val store=draftStore
        if(draftReady&&store!=null&&draftUser!=null&&draftThread!=null&&!handingOff){
            val snapshot=items;val captureMode=mode.name
            try{draftMutex.withLock{if(!handingOff){withContext(kotlinx.coroutines.NonCancellable+Dispatchers.IO){if(snapshot.isEmpty())store.clear(draftUser,draftThread)else store.save(draftUser,draftThread,SeraCaptureDraft(captureMode,snapshot))};draftSaved=snapshot.isNotEmpty()}}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){draftSaved=false;error="Could not save private draft. Keep this camera open."}
        }
    }
    val editItem=items.getOrNull(selected)
    LaunchedEffect(editItem){clipRange=0f..1f;muteClip=false;clipDuration=if(editItem?.mime=="video/mp4")withContext(Dispatchers.IO){runCatching{seraCameraVideoDuration(context,editItem)}.getOrDefault(0L)}else 0L}
    fun applyEdit(transform:(NativeChatSelection)->NativeChatSelection){val index=selected;val original=items.getOrNull(index)?:return;busy=true;scope.launch{try{val changed=withContext(Dispatchers.IO){transform(original)};if(alive){undo=original;items=items.mapIndexed{i,item->if(i==index)changed else item}}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error=e.message?:"Could not edit media"}finally{busy=false}}}
    fun closeCamera(){if(busy||!draftReady)return;val store=draftStore;if(store==null||draftUser==null||draftThread==null){onDismiss();return};busy=true;handingOff=true;val snapshot=items;val captureMode=mode.name;scope.launch{try{draftMutex.withLock{withContext(kotlinx.coroutines.NonCancellable+Dispatchers.IO){if(snapshot.isEmpty())store.clear(draftUser,draftThread)else store.save(draftUser,draftThread,SeraCaptureDraft(captureMode,snapshot))}};onDismiss()}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error="Could not save private draft. Try again.";handingOff=false}finally{busy=false}}}
    Dialog(onDismissRequest={closeCamera()},properties=DialogProperties(usePlatformDefaultWidth=false,dismissOnBackPress=!busy,dismissOnClickOutside=false)){
        Column(Modifier.fillMaxSize().background(Color(0xFF101717)).systemBarsPadding().padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                IconButton(onClick={closeCamera()},enabled=!busy&&draftReady){Icon(Icons.Outlined.Close,tr("Close camera"),tint=Color.White)}
                Column(Modifier.weight(1f)){Text("Sera Camera",color=Color.White,fontSize=19.sp);Text(if(review)tr("Review for")+" "+recipient else tr("Capture · Create · Connect"),color=Color(0xFFB8D6D4),fontSize=12.sp)}
                if(!review){if(mode!=CameraMode.VIDEO)TextButton(onClick={timer=when(timer){0->3;3->10;else->0}},enabled=!busy){Text(if(timer==0)tr("Timer") else "${timer}s",color=Color.White)};IconButton(onClick={grid=!grid}){Icon(Icons.Outlined.GridOn,tr("Composition grid"),tint=if(grid)Color(0xFF66DAD0)else Color.White)}
                    if(mode!=CameraMode.VIDEO)IconButton(onClick={flash=when(flash){ImageCapture.FLASH_MODE_OFF->ImageCapture.FLASH_MODE_AUTO;ImageCapture.FLASH_MODE_AUTO->ImageCapture.FLASH_MODE_ON;else->ImageCapture.FLASH_MODE_OFF}}){Icon(Icons.Outlined.FlashOn,tr("Flash"),tint=if(flash==ImageCapture.FLASH_MODE_OFF)Color.Gray else Color.White)}
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.Black),contentAlignment=Alignment.Center){
                if(review&&items.isNotEmpty()){
                    val file=items[selected.coerceIn(0,items.lastIndex)]
                    if(file.mime=="video/mp4")SeraVideoDraftPreview(file,cameraTeal,onAudioStart={})
                    else{
                        var bitmap by remember(file){mutableStateOf<Bitmap?>(null)}
                        LaunchedEffect(file){bitmap=withContext(Dispatchers.Default){BitmapFactory.decodeByteArray(file.bytes,0,file.bytes.size)}}
                        DisposableEffect(file){onDispose{bitmap?.recycle()}}
                        bitmap?.let{Image(it.asImageBitmap(),tr("Captured photo"),Modifier.fillMaxSize(),contentScale=ContentScale.Fit)}
                    }
                }else if(permission){AndroidView(factory={previewView},modifier=Modifier.fillMaxSize())
                    if(grid)androidx.compose.foundation.Canvas(Modifier.fillMaxSize()){for(i in 1..2){drawLine(Color.White.copy(alpha=.35f),androidx.compose.ui.geometry.Offset(size.width*i/3,0f),androidx.compose.ui.geometry.Offset(size.width*i/3,size.height));drawLine(Color.White.copy(alpha=.35f),androidx.compose.ui.geometry.Offset(0f,size.height*i/3),androidx.compose.ui.geometry.Offset(size.width,size.height*i/3))}}
                    if(camera==null)CircularProgressIndicator(color=cameraTeal)
                }else Column(horizontalAlignment=Alignment.CenterHorizontally){Text(tr("Camera permission is required"),color=Color.White);TextButton(onClick={cameraPermission.launch(Manifest.permission.CAMERA)}){Text(tr("Allow camera"))}}
                if(countdown>0)Text(countdown.toString(),color=Color.White,fontSize=64.sp)
                if(recording!=null)Surface(color=Color(0xFFB52D3E),shape=CircleShape,modifier=Modifier.align(Alignment.TopCenter).padding(14.dp)){Text("REC · ${seconds}s",color=Color.White,modifier=Modifier.padding(horizontal=16.dp,vertical=6.dp))}
            }
            if(error.isNotBlank())Text(error,color=Color(0xFFFFB4AB),fontSize=13.sp)
            if(review){
                Text("${items.size} · ${items.sumOf{it.bytes.size}/1024} KB · "+tr("Review before sending"),color=Color.White,fontSize=12.sp)
                if(items.size>1)LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){itemsIndexed(items){i,file->Box(Modifier.border(2.dp,if(i==selected)cameraTeal else Color.Transparent,RoundedCornerShape(10.dp)).clickable{if(!busy){selected=i;undo=null}}){SeraAttachmentThumbnail(file,cameraTeal)}}}
                if(items.getOrNull(selected)?.mime?.startsWith("image/")==true)Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    listOf(SeraPhotoEdit.ROTATE to "Rotate",SeraPhotoEdit.SQUARE to "Square crop",SeraPhotoEdit.MONOCHROME to "B&W",SeraPhotoEdit.WARM to "Warm",SeraPhotoEdit.BRIGHTEN to "Brighten").forEach{(edit,label)->TextButton(enabled=!busy,onClick={val index=selected;val original=items[index];busy=true;scope.launch{try{val changed=withContext(Dispatchers.Default){seraCameraEdit(original,edit)};undo=original;items=items.mapIndexed{i,item->if(i==index)changed else item}}catch(e:Exception){error="Could not edit photo"}finally{busy=false}}}){Text(tr(label),color=Color.White)}}
                    TextButton(enabled=!busy,onClick={textOverlay="";editDialog="text"}){Text(tr("Text"),color=Color.White)}
                    TextButton(enabled=!busy,onClick={editDialog="draw"}){Text(tr("Draw"),color=Color.White)}
                    if(mode==CameraMode.DOCUMENT)TextButton(enabled=!busy,onClick={editDialog="corners"}){Text(tr("Correct edges"),color=Color.White)}
                    TextButton(enabled=!busy&&undo!=null,onClick={val old=undo;if(old!=null){items=items.mapIndexed{i,item->if(i==selected)old else item};undo=null}}){Text(tr("Undo"),color=Color.White)}
                    TextButton(enabled=!busy&&selected>0,onClick={val next=items.toMutableList();java.util.Collections.swap(next,selected,selected-1);items=next;selected--;undo=null}){Text(tr("Move left"),color=Color.White)}
                }
                if(editItem?.mime=="video/mp4")Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                    TextButton(enabled=!busy&&clipDuration>=500,onClick={editDialog="trim"}){Text(tr("Trim & sound"),color=Color.White)}
                    TextButton(enabled=!busy&&undo!=null,onClick={undo?.let{old->items=listOf(old);undo=null}}){Text(tr("Undo"),color=Color.White)}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                    TextButton(enabled=!busy,onClick={undo=null;items=items.filterIndexed{i,_->i!=selected};selected=0;if(items.isEmpty())review=false}){Text(tr("Remove"),color=Color.White)}
                    TextButton(enabled=!busy&&mode!=CameraMode.VIDEO&&items.size<4,onClick={undo=null;review=false}){Text(tr("Add another"),color=Color.White)}
                    TextButton(enabled=!busy,onClick={undo=null;items=emptyList();review=false}){Text(tr("Retake"),color=Color.White)}
                }
                if(draftSaved)Text(tr("Private draft saved"),color=Color(0xFFB8D6D4),fontSize=11.sp)
                Button(enabled=!busy&&draftReady,onClick={busy=true;handingOff=true;scope.launch{try{val result=if(mode==CameraMode.DOCUMENT)listOf(withContext(Dispatchers.IO){seraCameraDocument(items)})else items;draftMutex.withLock{withContext(Dispatchers.IO){if(draftUser!=null&&draftThread!=null)draftStore?.clear(draftUser,draftThread)}};onMedia(result)}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error=e.message?:"Could not prepare attachment";handingOff=false}finally{busy=false}}},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=cameraTeal)){Text(if(mode==CameraMode.DOCUMENT)tr("Add PDF to chat") else tr("Add to chat"))}
            }else{
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){CameraMode.entries.forEach{m->TextButton(enabled=!busy&&draftReady,onClick={if(mode!=m){items=emptyList();mode=m}},colors=ButtonDefaults.textButtonColors(contentColor=if(mode==m)Color(0xFF66DAD0)else Color.White)){Text(tr(m.name))}}}
                if(mode==CameraMode.VIDEO)Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.Center){availableQualities.forEach{q->TextButton(enabled=!busy,onClick={quality=q}){Text(q.label,color=if(q==quality)Color(0xFF66DAD0)else Color.White)}}}
                if(mode==CameraMode.VIDEO)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){Text(tr("Sound"),color=Color.White);Switch(checked=sound,onCheckedChange={if(it&&!granted(context,Manifest.permission.RECORD_AUDIO))micPermission.launch(Manifest.permission.RECORD_AUDIO)else sound=it},enabled=!busy);Text(tr(" · Up to 30s / 5 MB"),color=Color.White,fontSize=11.sp)}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick={gallery.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))},enabled=!busy&&draftReady){Icon(Icons.Outlined.PhotoLibrary,tr("Gallery"),tint=Color.White)}
                    Box(Modifier.size(76.dp).border(3.dp,Color.White,CircleShape).padding(7.dp).clip(CircleShape).background(if(recording!=null)Color(0xFFDA424C)else if(mode==CameraMode.VIDEO)cameraTeal else Color.White).semantics{contentDescription=if(recording!=null)tr("Stop recording") else if(mode==CameraMode.VIDEO)tr("Record video") else tr("Take photo")}.clickable(enabled=draftReady&&camera!=null&&(!busy||recording!=null),role=Role.Button){shutter()},contentAlignment=Alignment.Center){if(recording!=null)Icon(Icons.Outlined.Stop,tr("Stop recording"),tint=Color.White)}
                    IconButton(onClick={front=!front},enabled=!busy){Icon(Icons.Outlined.Cameraswitch,tr("Switch camera"),tint=Color.White)}
                }
                if(recording!=null)TextButton(onClick={runCatching{if(paused)recording?.resume()else recording?.pause();paused=!paused}}){Text(if(paused)tr("Resume") else tr("Pause"),color=Color.White)}
                if(busy&&recording==null)LinearProgressIndicator(Modifier.fillMaxWidth(),color=cameraTeal)
                Text(tr("Private capture · Nothing is sent until you send in chat"),color=Color(0xFFB8D6D4),fontSize=11.sp,modifier=Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
    if(editDialog=="text")AlertDialog(onDismissRequest={editDialog=null},title={Text(tr("Photo text"))},text={
        Column{OutlinedTextField(value=textOverlay,onValueChange={textOverlay=it.take(80)},label={Text(tr("Text overlay"))},singleLine=true);Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Place at top"));Switch(checked=textTop,onCheckedChange={textTop=it})}}
    },confirmButton={TextButton(enabled=textOverlay.isNotBlank(),onClick={val value=textOverlay;val top=textTop;editDialog=null;applyEdit{seraCameraText(it,value,top)}}){Text(tr("Apply"))}},dismissButton={TextButton(onClick={editDialog=null}){Text(tr("Cancel"))}})
    if(editDialog=="trim")AlertDialog(onDismissRequest={editDialog=null},title={Text(tr("Trim video"))},text={
        Column{Text(tr("Start")+" ${(clipRange.start*clipDuration/1000).toInt()}s · "+tr("End")+" ${(clipRange.endInclusive*clipDuration/1000).toInt()}s")
            RangeSlider(value=clipRange,onValueChange={clipRange=it},valueRange=0f..1f)
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Mute original sound"));Switch(checked=muteClip,onCheckedChange={muteClip=it})}
            Text(tr("Start aligns to a video keyframe for reliable playback."),fontSize=12.sp)}
    },confirmButton={TextButton(enabled=(clipRange.endInclusive-clipRange.start)*clipDuration>=500,onClick={val start=(clipRange.start*clipDuration).toLong();val end=(clipRange.endInclusive*clipDuration).toLong();val mute=muteClip;editDialog=null;applyEdit{seraCameraTrim(context,it,start,end,mute)}}){Text(tr("Apply"))}},dismissButton={TextButton(onClick={editDialog=null}){Text(tr("Cancel"))}})
    if(editDialog=="draw"&&editItem!=null)SeraCameraMarkup(editItem,onDismiss={editDialog=null},onApply={strokes->editDialog=null;applyEdit{seraCameraDraw(it,strokes)}})
    if(editDialog=="corners"&&editItem!=null)SeraCameraCorners(editItem,onDismiss={editDialog=null},onApply={corners->editDialog=null;applyEdit{seraCameraDeskew(it,corners)}})

}
