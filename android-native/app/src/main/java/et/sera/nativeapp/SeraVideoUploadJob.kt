package et.sera.nativeapp

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.*
import org.json.JSONObject

// Hard release gate. Do not enable until reservation, worker, moderation and end-to-end tests pass.
internal const val SERA_NATIVE_VIDEO_UPLOAD_READY=false
private const val VIDEO_UPLOAD_JOB_ID=189031
private val uploadUuid=Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")

internal data class SeraVideoUploadState(
    val owner:String,val videoId:String,val mediaName:String,val size:Long,val expiresAt:Long,
    val signature:String,val checkpoint:String?=null,val confirmed:Long=0,
    val status:String="queued"
){
    fun valid(now:Long):Boolean=uploadUuid.matches(owner)&&uploadUuid.matches(videoId)&&
        mediaName.endsWith(".mp4")&&uploadUuid.matches(mediaName.removeSuffix(".mp4"))&&
        size in 1L..40_000_000L&&confirmed in 0L..size&&expiresAt>now&&expiresAt-now<=7_200_000L&&
        signature.isNotBlank()&&status in setOf("queued","transferring","paused","transferred")
}
internal class SeraVideoUploadStore(context:Context){
    private val prefs=EncryptedSharedPreferences.create(
        context.applicationContext,"sera_video_upload_jobs",
        MasterKey.Builder(context.applicationContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    fun read(owner:String):SeraVideoUploadState?=runCatching{
        require(uploadUuid.matches(owner))
        val j=JSONObject(prefs.getString(owner,null)?:return null)
        SeraVideoUploadState(owner,j.getString("id"),j.getString("media"),j.getLong("size"),j.getLong("expires"),
            j.getString("signature"),j.optString("checkpoint").takeIf{it.isNotBlank()&&it!="null"},
            j.getLong("confirmed"),j.getString("status"))
    }.getOrNull()
    fun save(state:SeraVideoUploadState){
        require(state.valid(System.currentTimeMillis()))
        val j=JSONObject().put("id",state.videoId).put("media",state.mediaName).put("size",state.size)
            .put("expires",state.expiresAt).put("signature",state.signature).put("checkpoint",state.checkpoint?:JSONObject.NULL)
            .put("confirmed",state.confirmed).put("status",state.status)
        check(prefs.edit().putString(state.owner,j.toString()).commit())
    }
    fun clear(owner:String){if(uploadUuid.matches(owner))prefs.edit().remove(owner).commit()}
}

/** Accepts only a separately obtained, server-authorized reservation; never creates one here. */
internal object SeraVideoUploadScheduler{
    fun schedule(context:Context,state:SeraVideoUploadState):Boolean{
        if(!SERA_NATIVE_VIDEO_UPLOAD_READY)return false
        if(!state.valid(System.currentTimeMillis())||state.status=="transferred")return false
        if(SessionStore(context).actionAccess(state.owner).isNullOrBlank())return false
        val store=SeraVideoUploadStore(context)
        store.save(state)
        val extras=PersistableBundle().apply{putString("owner",state.owner);putString("id",state.videoId)}
        val job=JobInfo.Builder(VIDEO_UPLOAD_JOB_ID,ComponentName(context,SeraVideoUploadJobService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setRequiresStorageNotLow(true).setExtras(extras).build()
        return context.getSystemService(JobScheduler::class.java).schedule(job)==JobScheduler.RESULT_SUCCESS
    }
    fun cancel(context:Context,owner:String){
        context.getSystemService(JobScheduler::class.java).cancel(VIDEO_UPLOAD_JOB_ID)
        runCatching{SeraVideoUploadStore(context).clear(owner)}
    }
}

/** Dormant service: no exported endpoint, no foreground permission or paid dependency. */
class SeraVideoUploadJobService:JobService(){
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var running:Job?=null
    private var transfer:SeraNativeVideoTransfer?=null
    override fun onStartJob(params:JobParameters):Boolean{
        if(!SERA_NATIVE_VIDEO_UPLOAD_READY)return false
        val owner=params.extras.getString("owner").orEmpty()
        val id=params.extras.getString("id").orEmpty()
        if(!uploadUuid.matches(owner)||!uploadUuid.matches(id)||running?.isActive==true)return false
        running=scope.launch{
            try{
                withContext(Dispatchers.IO){
                    val store=SeraVideoUploadStore(applicationContext)
                    var state=store.read(owner)?:return@withContext
                    val session=SessionStore(applicationContext)
                    if(state.videoId!=id||!state.valid(System.currentTimeMillis())||
                        state.status=="transferred"||session.actionAccess(owner).isNullOrBlank())return@withContext
                    val draft=SeraVideoDraftStore(applicationContext,owner).load()?:return@withContext
                    if(draft.file.name!=state.mediaName||draft.file.length()!=state.size)return@withContext
                    val endpoint=seraNativeTusEndpoint(BuildConfig.SUPABASE_URL)
                    val network=if(android.os.Build.VERSION.SDK_INT>=28)params.network else null
                    val engine=SeraNativeVideoTransfer(endpoint,network)
                    transfer=engine
                    val job=currentCoroutineContext()[Job]!!
                    fun active()=job.isActive&&state.valid(System.currentTimeMillis())&&
                        !session.actionAccess(owner).isNullOrBlank()&&store.read(owner)?.videoId==id
                    fun update(next:SeraVideoUploadState){check(active());store.save(next);state=next}
                    try{
                        update(state.copy(status="transferring"))
                        engine.send(draft.file,owner,id,state.signature,state.checkpoint,
                            onCheckpoint={update(state.copy(checkpoint=it))},
                            onProgress={sent,_->update(state.copy(confirmed=sent))},
                            isActive={active()})
                        update(state.copy(status="transferred",confirmed=state.size))
                        // Transfer complete is not submission, moderation approval, or publication.
                    }catch(e:Exception){
                        if(active())update(state.copy(status="paused"))
                        if(e is CancellationException)throw e
                    }finally{transfer=null}
                }
            }finally{
                if(isActive)jobFinished(params,false)
            }
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{
        running?.cancel();transfer?.cancel();running=null
        // Explicit resume after interruption; no unbounded retry or background refresh token rotation.
        return false
    }
    override fun onDestroy(){running?.cancel();transfer?.cancel();scope.cancel();super.onDestroy()}
}
