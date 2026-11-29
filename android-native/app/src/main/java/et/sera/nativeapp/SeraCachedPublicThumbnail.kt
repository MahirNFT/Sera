package et.sera.nativeapp
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import okhttp3.Request
internal fun seraThumbnailMediaId(url:String?):String=if(url!=null&&Regex("https://sera[.]hisabtech[.]com/api/post-media/[0-9a-fA-F-]{36}").matches(url))url.substringAfterLast('/') else ""
internal fun seraThumbnailKey(postId:String,mediaId:String,version:String)="$postId|$mediaId|$version"
private val thumbnailDownloads=Semaphore(3)
// Fixed-size stripes avoid an unbounded per-URL lock map. Cache keys include owner and media revision.
internal fun seraThumbnailStripe(owner:String,item:String):Int = ("$owner|$item".hashCode() and Int.MAX_VALUE)%64
private val thumbnailLocks=Array(64){Mutex()}
private const val THUMBNAIL_MAX_BYTES=400000
internal fun seraThumbnailDimensionsValid(width:Int,height:Int)=width in 1..480&&height in 1..480
private fun decodeThumbnail(bytes:ByteArray):Bitmap?{
 if(bytes.isEmpty()||bytes.size>THUMBNAIL_MAX_BYTES)return null
 val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
 BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
 if(!seraThumbnailDimensionsValid(opts.outWidth,opts.outHeight))return null
 return BitmapFactory.decodeByteArray(bytes,0,bytes.size)
}
private data class ThumbnailResponse(val denied:Boolean=false,val bytes:ByteArray?=null)
/** Cancel the actual HTTP call when its feed item leaves composition. Read at most 400 KB. */
private suspend fun fetchThumbnail(request:Request):ThumbnailResponse=suspendCancellableCoroutine{continuation->
 val call=SeraHttp.client.newCall(request)
 continuation.invokeOnCancellation{call.cancel()}
 call.enqueue(object:Callback{
  override fun onFailure(call:Call,e:IOException){if(continuation.isActive)continuation.resume(ThumbnailResponse())}
  override fun onResponse(call:Call,response:Response){
   val result=try{response.use responseScope@{r->
    if(r.code in listOf(401,403,404))return@responseScope ThumbnailResponse(denied=true)
    if(!r.isSuccessful)return@responseScope ThumbnailResponse()
    val body=r.body?:return@responseScope ThumbnailResponse()
    if(body.contentLength()>THUMBNAIL_MAX_BYTES)return@responseScope ThumbnailResponse()
    val buffer=java.io.ByteArrayOutputStream()
    val chunk=ByteArray(8192)
    body.byteStream().use{input->
     while(true){
      if(!continuation.isActive)return@responseScope ThumbnailResponse()
      val n=input.read(chunk);if(n<0)break
      if(buffer.size()+n>THUMBNAIL_MAX_BYTES)return@responseScope ThumbnailResponse()
      buffer.write(chunk,0,n)
     }
     ThumbnailResponse(bytes=buffer.toByteArray())
    }
   }}catch(_:Exception){ThumbnailResponse()}
   if(continuation.isActive)continuation.resume(result)
  }
 })
}

/** Public originals only, following a live feed authorization. Never persists signed URLs. */
@Composable internal fun SeraCachedPublicThumbnail(owner:String,token:String,postId:String,previewUrl:String,version:String,originalUrl:String,modifier:Modifier){
 val context=LocalContext.current.applicationContext
 val link=LocalSeraLink.current
 var bitmap by remember(owner,token,postId,previewUrl,version){mutableStateOf<Bitmap?>(null)}
 var fallback by remember(owner,token,postId,previewUrl,version){mutableStateOf(false)}
 var denied by remember(owner,token,postId,previewUrl,version){mutableStateOf(false)}
 LaunchedEffect(owner,token,postId,previewUrl,version,link.available,link.networkId){
  val started=android.os.SystemClock.elapsedRealtime()
  var cachedHit=false
  var rejected=false
  val result=withContext(Dispatchers.IO){
   try {
    val mediaId=seraThumbnailMediaId(previewUrl)
    if(mediaId.isBlank())return@withContext null
    val store=SeraLocalCache.get(context)
    val item=seraThumbnailKey(postId,mediaId,version)
    val generation=store.generation(owner)
    thumbnailLocks[seraThumbnailStripe(owner,item)].withLock {
    coroutineContext.ensureActive()
    if(store.generation(owner)!=generation)return@withLock null
    val raw=store.read(owner,"thumbnail",item)
    val cached=raw?.let{runCatching{Base64.decode(it,Base64.NO_WRAP)}.getOrNull()}
    if(cached!=null)decodeThumbnail(cached)?.let{cachedHit=true;return@withLock it}
    if(raw!=null)store.remove(owner,"thumbnail",item)
    if(!link.available)return@withLock null
    thumbnailDownloads.withPermit{
    coroutineContext.ensureActive()
    if(store.generation(owner)!=generation)return@withPermit null
    val request=Request.Builder().url(previewUrl+"?w=480").header("Authorization","Bearer "+token).header("Accept","image/*").build()
    val response=fetchThumbnail(request)
    coroutineContext.ensureActive()
    if(store.generation(owner)!=generation)return@withPermit null
    if(response.denied){rejected=true;store.remove(owner,"thumbnail",item);return@withPermit null}
    val bytes=response.bytes?:return@withPermit null
    val decoded=decodeThumbnail(bytes)?:return@withPermit null
    runCatching{store.write(owner,"thumbnail",item,Base64.encodeToString(bytes,Base64.NO_WRAP),System.currentTimeMillis(),300000L,store.thumbnailLimit(),generation)}
    decoded
    }
    }
   }catch(e:CancellationException){throw e}catch(_:Exception){null}
  }
  SeraPerformance.record(if(cachedHit)"thumbnail_cache" else "thumbnail_network",started,if(result!=null)200 else if(rejected)403 else 0)
  bitmap=result;denied=rejected;fallback=result==null&&!rejected&&link.available&&!link.constrained&&withContext(Dispatchers.IO){
   val cm=context.getSystemService(android.net.ConnectivityManager::class.java)
   runCatching{val caps=cm.getNetworkCapabilities(cm.activeNetwork);caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true&&!cm.isActiveNetworkMetered&&SeraLocalCache.get(context).budgetMb()!=15}.getOrDefault(false)
  }
 }
 val image=bitmap
 if(image!=null)Image(image.asImageBitmap(),contentDescription=stringResource(R.string.post_image),modifier=modifier,contentScale=ContentScale.Crop)
 else if(fallback)SeraMediaImage(originalUrl,stringResource(R.string.post_image),1080,720,modifier,accessToken=token,previewUrl=null)
 else if(!denied)Box(modifier.heightIn(min=160.dp),contentAlignment=androidx.compose.ui.Alignment.Center){Text("Image preview · tap to view",style=MaterialTheme.typography.bodySmall)}
}

/** Cache-only preview. No network request or signed URL is used from saved cards. */
@Composable internal fun SeraSavedPostThumbnail(owner:String,post:SeraFeedPreview){
 if(owner.isBlank()||post.mediaId.isBlank())return
 val context=LocalContext.current.applicationContext
 // A keyed state resets synchronously when the account or revision changes.
 var image by remember(owner,post.id,post.mediaId,post.mediaVersion){mutableStateOf<Bitmap?>(null)}
 LaunchedEffect(owner,post.id,post.mediaId,post.mediaVersion){
  image=withContext(Dispatchers.IO){
   val store=SeraLocalCache.get(context)
   val generation=store.generation(owner)
   val item=seraThumbnailKey(post.id,post.mediaId,post.mediaVersion)
   val raw=store.read(owner,"thumbnail",item)?:return@withContext null
   val decoded=runCatching{decodeThumbnail(Base64.decode(raw,Base64.NO_WRAP))}.getOrNull()
   coroutineContext.ensureActive()
   if(store.generation(owner)!=generation)return@withContext null
   if(decoded==null)store.remove(owner,"thumbnail",item)
   decoded
  }
 }
 image?.let{Image(it.asImageBitmap(),contentDescription=stringResource(R.string.post_image),modifier=Modifier.fillMaxWidth().heightIn(min=120.dp,max=280.dp),contentScale=ContentScale.Crop)}
}
