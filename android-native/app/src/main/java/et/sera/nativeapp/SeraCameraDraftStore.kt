package et.sera.nativeapp

import android.content.Context
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.UUID

internal data class SeraCaptureDraft(val mode:String,val items:List<NativeChatSelection>)

/** Separate from the message outbox: camera drafts are never transmitted automatically.
 *  A completed encrypted generation is published via a synchronous pointer swap. */
internal class SeraCameraDraftStore(context:Context){
    private val app=context.applicationContext
    private val master=MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    private val prefs=EncryptedSharedPreferences.create(app,"sera_camera_drafts",master,EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    private val dir=File(app.filesDir,"sera_camera_drafts").apply{mkdirs()}
    companion object{private val lock=Any();private val uuid=Regex("[0-9a-fA-F-]{36}")}
    private fun key(user:String,thread:String):String{require(uuid.matches(user)&&uuid.matches(thread));return "$user:$thread"}
    private fun path(id:String):File{require(uuid.matches(id));return File(dir,"$id.bin")}
    private fun encrypted(file:File)=EncryptedFile.Builder(app,file,master,EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB).build()
    fun load(user:String,thread:String):SeraCaptureDraft?=synchronized(lock){
        val id=prefs.getString(key(user,thread),null)?:return@synchronized null
        DataInputStream(encrypted(path(id)).openFileInput()).use{input->
            require(input.readInt()==1)
            val mode=input.readUTF();require(mode in setOf("PHOTO","VIDEO","DOCUMENT"))
            val count=input.readInt();require(count in 1..4)
            val items=(0 until count).map{
                val name=input.readUTF();val mime=input.readUTF();val duration=input.readInt();val size=input.readInt()
                require(mime in setOf("image/jpeg","video/mp4")&&size in 1..SERA_CAMERA_LIMIT)
                val bytes=ByteArray(size);input.readFully(bytes)
                NativeChatSelection(name,mime,bytes,duration.takeIf{it>0})
            }
            require(input.read()==-1)
            require(if(mode=="VIDEO")items.size==1&&items[0].mime=="video/mp4" else items.all{it.mime=="image/jpeg"})
            SeraCaptureDraft(mode,items)
        }
    }
    fun save(user:String,thread:String,draft:SeraCaptureDraft)=synchronized(lock){
        val k=key(user,thread)
        require(draft.mode in setOf("PHOTO","VIDEO","DOCUMENT")&&draft.items.size in 1..4)
        require(if(draft.mode=="VIDEO")draft.items.size==1&&draft.items[0].mime=="video/mp4" else draft.items.all{it.mime=="image/jpeg"})
        val previous=prefs.getString(k,null);val id=UUID.randomUUID().toString();val target=path(id)
        try{
            DataOutputStream(encrypted(target).openFileOutput()).use{out->
                out.writeInt(1);out.writeUTF(draft.mode);out.writeInt(draft.items.size)
                draft.items.forEach{item->require(item.bytes.size in 1..SERA_CAMERA_LIMIT);out.writeUTF(item.name.take(180));out.writeUTF(item.mime);out.writeInt(item.durationMs?:0);out.writeInt(item.bytes.size);out.write(item.bytes)}
            }
            check(prefs.edit().putString(k,id).commit()){"Could not save camera draft"}
        }catch(e:Exception){target.delete();throw e}
        previous?.let{path(it).delete()}
        Unit
    }
    fun clear(user:String,thread:String)=synchronized(lock){
        val k=key(user,thread);val old=prefs.getString(k,null)
        check(prefs.edit().remove(k).commit()){"Could not clear camera draft"}
        old?.let{path(it).delete()};Unit
    }
}
