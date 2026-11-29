package et.sera.nativeapp

import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private val videoSubmissionUuid=Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")
internal fun validVideoReservation(owner:String,id:String,path:String):Boolean =
    videoSubmissionUuid.matches(owner)&&videoSubmissionUuid.matches(id)&&path=="$owner/$id.mp4"

internal data class SeraVideoReservation(val id:String,val path:String,val signature:String)
internal class SeraVideoSubmissionException(val httpStatus:Int):Exception("Video request unavailable ($httpStatus)")

/** Prepared client for the existing native TUS transfer engine. Call on Dispatchers.IO.
 * Not attached to the public UI until live ingest acceptance. No service credential in Android.
 */
internal class SeraVideoSubmissionClient{
    private val client=SeraHttp.client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    private val endpoint="https://sera.hisabtech.com/api/videos"
    private fun post(token:String,payload:JSONObject):JSONObject{
        require(token.isNotBlank())
        val request=Request.Builder().url(endpoint).header("Authorization","Bearer $token")
            .header("Cache-Control","no-store").post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        return client.newCall(request).execute().use{response->
            if(!response.isSuccessful)throw SeraVideoSubmissionException(response.code)
            JSONObject(response.body?.string()?:error("Missing response"))
        }
    }
    fun reserve(token:String,owner:String,bytes:Long):SeraVideoReservation{
        require(videoSubmissionUuid.matches(owner)&&bytes in 1L..40_000_000L)
        val result=post(token,JSONObject().put("action","reserve").put("mime","video/mp4").put("size",bytes))
        val id=result.getString("id");val path=result.getString("path");val signature=result.getString("token")
        check(validVideoReservation(owner,id,path)&&signature.isNotBlank())
        return SeraVideoReservation(id,path,signature)
    }
    fun finish(token:String,owner:String,reservation:SeraVideoReservation,bytes:Long,duration:Int,caption:String):String{
        require(validVideoReservation(owner,reservation.id,reservation.path))
        require(bytes in 1L..40_000_000L&&duration in 1..120&&caption.length<=2200)
        val result=post(token,JSONObject().put("action","finish").put("id",reservation.id)
            .put("path",reservation.path).put("size",bytes).put("mime","video/mp4")
            .put("duration",duration).put("caption",caption))
        check(result.getString("id")==reservation.id)
        return result.getString("status").also{check(it in setOf("processing","transcoding","processing_failed","pending_review","published","rejected"))}
    }
}
