package et.sera.nativeapp

import android.util.Base64
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

internal const val SERA_VIDEO_CHUNK_BYTES=6*1024*1024
internal fun seraNativeTusEndpoint(project:String):HttpUrl{
    val url=project.toHttpUrl()
    require(url.isHttps&&Regex("^[a-z0-9]+\\.supabase\\.co$").matches(url.host)&&url.port==443)
    return ("https://"+url.host.replace(".supabase.co",".storage.supabase.co")+"/storage/v1/upload/resumable").toHttpUrl()
}
internal fun seraNativeTusCheckpoint(endpoint:HttpUrl,location:String):HttpUrl{
    val target=endpoint.resolve(location)?:error("Invalid checkpoint")
    require(target.isHttps&&target.host==endpoint.host&&target.port==endpoint.port&&
        target.encodedPath.startsWith(endpoint.encodedPath+"/")&&target.username.isEmpty()&&target.password.isEmpty()&&target.fragment==null)
    return target
}
internal fun seraNativeTusOffset(raw:String?,size:Long):Long{
    require(raw!=null&&Regex("^[0-9]+$").matches(raw))
    return (raw.toLongOrNull()?:error("Invalid offset")).also{require(it in 0L..size)}
}
/** Prepared transport only. A separately verified server reservation is mandatory.
 * No UI or job schedules this transport while the database upload hold is active.
 */
internal class SeraNativeVideoTransfer(private val endpoint:HttpUrl,network:android.net.Network?=null){
    private val client=SeraHttp.client.newBuilder().dispatcher(okhttp3.Dispatcher()).apply{
        if(network!=null){socketFactory(network.socketFactory);dns(object:okhttp3.Dns{override fun lookup(hostname:String):List<java.net.InetAddress> = network.getAllByName(hostname).toList()})}
    }.readTimeout(60,TimeUnit.SECONDS)
        .writeTimeout(60,TimeUnit.SECONDS).callTimeout(90,TimeUnit.SECONDS).build()
    fun cancel(){client.dispatcher.cancelAll()}
    fun send(file:File,owner:String,videoId:String,signature:String,checkpoint:String?,
        onCheckpoint:(String)->Unit,onProgress:(Long,Long)->Unit,isActive:()->Boolean){
        val uuid=Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")
        require(uuid.matches(owner)&&uuid.matches(videoId)&&signature.isNotBlank())
        val size=file.length();require(file.isFile&&size in 1L..40_000_000L)
        fun request(url:HttpUrl)=Request.Builder().url(url).header("Tus-Resumable","1.0.0").header("x-signature",signature)
        fun active(){check(isActive()){"Transfer paused"}}
        val url=if(checkpoint!=null)seraNativeTusCheckpoint(endpoint,checkpoint) else{
            active()
            val metadata=mapOf("bucketName" to "sera-video-media","objectName" to "$owner/$videoId.mp4","contentType" to "video/mp4","cacheControl" to "3600")
                .entries.joinToString(","){it.key+" "+Base64.encodeToString(it.value.toByteArray(Charsets.UTF_8),Base64.NO_WRAP)}
            client.newCall(request(endpoint).header("Upload-Length",size.toString()).header("Upload-Metadata",metadata)
                .post(ByteArray(0).toRequestBody(null)).build()).execute().use{
                check(it.code==201);seraNativeTusCheckpoint(endpoint,it.header("Location")?:error("Missing checkpoint"))
            }.also{onCheckpoint(it.toString())}
        }
        active()
        var offset=client.newCall(request(url).head().build()).execute().use{
            check(it.isSuccessful&&it.header("Upload-Length")==size.toString())
            seraNativeTusOffset(it.header("Upload-Offset"),size)
        }
        onProgress(offset,size)
        RandomAccessFile(file,"r").use{source->
            while(offset<size){
                active()
                val length=minOf(SERA_VIDEO_CHUNK_BYTES.toLong(),size-offset).toInt()
                val bytes=ByteArray(length);source.seek(offset);source.readFully(bytes)
                val expected=offset+length
                val next=client.newCall(request(url).header("Upload-Offset",offset.toString())
                    .patch(bytes.toRequestBody("application/offset+octet-stream".toMediaType())).build()).execute().use{
                    check(it.code==204);seraNativeTusOffset(it.header("Upload-Offset"),size)
                }
                check(next==expected);offset=next;onProgress(offset,size)
            }
        }
    }
}
