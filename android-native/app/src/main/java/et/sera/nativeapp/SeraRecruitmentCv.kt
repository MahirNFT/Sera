package et.sera.nativeapp

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import org.json.JSONObject

private const val cvLimit=5*1024*1024
internal fun validRecruitmentCvPath(candidate:String,path:String):Boolean {
    val owner=runCatching{UUID.fromString(candidate).toString()}.getOrNull()?:return false
    val prefix=owner+"/cv/"
    if(!path.startsWith(prefix))return false
    val file=path.removePrefix(prefix)
    return file.length in 5..180 && file.matches(Regex("[A-Za-z0-9_.-]+[.]pdf",RegexOption.IGNORE_CASE)) && !file.contains("..")
}
internal fun validRecruitmentCvBytes(bytes:ByteArray):Boolean =
    bytes.size in 5..cvLimit && bytes.take(5).toByteArray().contentEquals("%PDF-".toByteArray(Charsets.US_ASCII))

/** Owner-only review RPC first; Storage RLS independently checks the attached application. */
internal fun readRecruitmentCv(token:String,applicationId:String):NativeChatSelection{
    require(token.isNotBlank()&&BuildConfig.SUPABASE_URL.startsWith("https://")&&BuildConfig.SUPABASE_ANON_KEY.isNotBlank())
    val id=UUID.fromString(applicationId).toString()
    val review=chatRpc(token,"sera_candidate_review",JSONObject().put("p_application",id))
    val access=JSONObject(review.first?:error("Application unavailable"))
    require(access.optString("id")==id&&access.optBoolean("has_cv")&&access.optString("stage")!="withdrawn")
    val row=marketRequest(token,"applications?select=candidate_id,cv_path,cv_name,stage&id=eq."+id+"&limit=1").optJSONObject(0)?:error("Application unavailable")
    require(row.optString("stage")!="withdrawn")
    val path=row.optString("cv_path")
    require(validRecruitmentCvPath(row.optString("candidate_id"),path))
    val conn=(URL(BuildConfig.SUPABASE_URL.trimEnd('/')+"/storage/v1/object/authenticated/sera-account-private/"+path).openConnection() as HttpURLConnection).apply{
        requestMethod="GET";instanceFollowRedirects=false;connectTimeout=12000;readTimeout=20000
        setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY)
        setRequestProperty("Authorization","Bearer "+token)
    }
    val bytes=try{
        check(conn.responseCode in 200..299)
        val declared=conn.contentLengthLong
        require(declared<=cvLimit)
        conn.inputStream.use{input->
            val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true){
                val n=input.read(buffer)
                if(n<0)break
                if(n==0)continue
                require(out.size()+n<=cvLimit)
                out.write(buffer,0,n)
            }
            out.toByteArray()
        }
    }finally{conn.disconnect()}
    require(validRecruitmentCvBytes(bytes))
    // Recheck authorization after download to avoid displaying a CV withdrawn during transfer.
    val verified=JSONObject(chatRpc(token,"sera_candidate_review",JSONObject().put("p_application",id)).first?:error("Application unavailable"))
    require(verified.optString("id")==id&&verified.optBoolean("has_cv")&&verified.optString("stage")!="withdrawn")
    return NativeChatSelection("Candidate CV.pdf","application/pdf",bytes)
}
