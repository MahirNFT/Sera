package et.sera.nativeapp

import android.content.Context
import android.net.Uri
import android.media.MediaMetadataRetriever
import androidx.core.content.FileProvider
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

internal data class SeraVideoDraft(val file:File,val durationMs:Long){
    fun preview(context:Context):Uri=FileProvider.getUriForFile(context,context.packageName+".chatfiles",file)
}
/** One bounded private media draft per account. Never expose original storage paths. */
internal class SeraVideoDraftStore(private val context:Context,private val owner:String){
    init{require(Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$").matches(owner))}
    private val folder=File(context.filesDir,"video_drafts/"+owner)
    private val prefs=context.getSharedPreferences("sera_video_draft_"+owner,Context.MODE_PRIVATE)
    fun load():SeraVideoDraft?{
        val name=prefs.getString("media",null)?:return null
        if(!Regex("^[a-f0-9-]{36}\\.mp4$").matches(name))return null
        val file=File(folder,name)
        val duration=prefs.getLong("duration",0)
        return if(file.isFile&&seraCreatorVideoValid("video/mp4",file.length(),duration))SeraVideoDraft(file,duration) else null
    }
    suspend fun import(uri:Uri):SeraVideoDraft{
        require(context.contentResolver.getType(uri)=="video/mp4")
        check(folder.exists()||folder.mkdirs())
        val name=UUID.randomUUID().toString()+".mp4"
        val temp=File(folder,name+".part")
        val target=File(folder,name)
        try{
            context.contentResolver.openInputStream(uri)?.use{input->
                FileOutputStream(temp).use{output->
                    val buffer=ByteArray(128*1024);var total=0L
                    while(true){
                        currentCoroutineContext().ensureActive()
                        val n=input.read(buffer);if(n<0)break
                        total+=n;require(total<=40_000_000L)
                        output.write(buffer,0,n)
                    }
                    output.fd.sync()
                }
            }?:error("Unavailable media")
            val retriever=MediaMetadataRetriever()
            val duration=try{retriever.setDataSource(temp.absolutePath)
                require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)=="yes")
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L
            }finally{retriever.release()}
            require(seraCreatorVideoValid("video/mp4",temp.length(),duration))
            currentCoroutineContext().ensureActive()
            check(temp.renameTo(target))
            val old=load()
            check(prefs.edit().putString("media",name).putLong("duration",duration).commit())
            old?.file?.takeIf{it!=target}?.delete()
            return SeraVideoDraft(target,duration)
        }finally{temp.delete();if(prefs.getString("media",null)!=name)target.delete()}
    }
    fun clear(){
        if(!prefs.edit().clear().commit())return
        folder.listFiles()?.forEach{if(it.isFile)it.delete()}
    }
}
