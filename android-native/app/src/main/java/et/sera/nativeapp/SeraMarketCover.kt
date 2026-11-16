package et.sera.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

internal const val marketCoverBucket = "sera-market-private"
internal fun marketCoverPath(owner:String,listing:String):String =
    UUID.fromString(owner).toString()+"/"+UUID.fromString(listing).toString()+"/cover.jpg"

private const val maxCoverBytes=2*1024*1024
private const val maxCoverSide=1280

/** Decode bounded pixels, normalize orientation on modern Android and remove original metadata. */
internal fun prepareMarketCover(context:Context,uri:Uri):ByteArray {
    val resolver=context.contentResolver
    val bitmap=if(Build.VERSION.SDK_INT>=28){
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)){decoder,info,_->
            val w=info.size.width;val h=info.size.height
            require(w>0&&h>0&&w<=32000&&h<=32000)
            val scale=minOf(1f,maxCoverSide.toFloat()/maxOf(w,h))
            decoder.setTargetSize((w*scale).toInt().coerceAtLeast(1),(h*scale).toInt().coerceAtLeast(1))
            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }else{
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,bounds)}
        require(bounds.outWidth in 1..32000&&bounds.outHeight in 1..32000)
        var sample=1
        while(maxOf(bounds.outWidth,bounds.outHeight)/sample>maxCoverSide)sample*=2
        resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Invalid image")
    }
    try {
        for(quality in listOf(84,72,60)){
            val out=ByteArrayOutputStream()
            require(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,out))
            if(out.size()<=maxCoverBytes)return out.toByteArray()
        }
        error("Cover exceeds limit")
    }finally{bitmap.recycle()}
}

private fun marketCoverConnection(token:String,path:String,method:String):HttpURLConnection {
    require(token.isNotBlank()&&BuildConfig.SUPABASE_URL.startsWith("https://")&&BuildConfig.SUPABASE_ANON_KEY.isNotBlank())
    val prefix=if(method=="GET")"/storage/v1/object/authenticated/" else "/storage/v1/object/"
    return (URL(BuildConfig.SUPABASE_URL.trimEnd('/')+prefix+marketCoverBucket+"/"+path).openConnection() as HttpURLConnection).apply{
        requestMethod=method;connectTimeout=12000;readTimeout=20000;instanceFollowRedirects=false
        setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY)
        setRequestProperty("Authorization","Bearer "+token)
    }
}

/** Immutable upload. A successful existing object is accepted on retry, never overwritten. */
internal fun uploadMarketCover(token:String,owner:String,listing:String,bytes:ByteArray):Boolean {
    if(bytes.isEmpty()||bytes.size>maxCoverBytes)return false
    val path=runCatching{marketCoverPath(owner,listing)}.getOrNull()?:return false
    var conn:HttpURLConnection?=null
    try{
        conn=marketCoverConnection(token,path,"POST").apply{
            doOutput=true;setRequestProperty("Content-Type","image/jpeg");setRequestProperty("x-upsert","false")
            setFixedLengthStreamingMode(bytes.size)
        }
        conn.outputStream.use{it.write(bytes)}
        if(conn.responseCode in 200..299)return true
    }catch(_:Exception){}finally{conn?.disconnect()}
    return runCatching{
        val existing=marketCoverConnection(token,path,"GET")
        try{
            if(existing.responseCode !in 200..299)false
            else existing.inputStream.use{stream->
                val out=ByteArrayOutputStream();val buf=ByteArray(8192)
                var n=stream.read(buf)
                while(n>=0){out.write(buf,0,n);if(out.size()>maxCoverBytes)return@use false;n=stream.read(buf)}
                out.toByteArray().contentEquals(bytes)
            }
        }finally{existing.disconnect()}
    }.getOrDefault(false)
}

@Composable internal fun SeraMarketCover(token:String,item:SeraMarketItem,modifier:Modifier=Modifier,scale:ContentScale=ContentScale.Crop){
    if(!item.photoExpected||item.ownerId.isBlank()||token.isBlank())return
    val path=remember(item.ownerId,item.id){runCatching{marketCoverPath(item.ownerId,item.id)}.getOrNull()}?:return
    val url=BuildConfig.SUPABASE_URL.trimEnd('/')+"/storage/v1/object/authenticated/"+marketCoverBucket+"/"+path
    SeraMediaImage(url,item.title,640,640,modifier,scale,accessToken=token)
}
