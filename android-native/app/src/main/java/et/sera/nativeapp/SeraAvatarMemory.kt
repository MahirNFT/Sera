package et.sera.nativeapp

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
/** Short-lived signed URL reuse. Never persist a bearer URL to the new cache. */
internal object SeraAvatarMemory {
    private data class Entry(val url:String,val at:Long)
    private val entries=object:LinkedHashMap<String,Entry>(32,.75f,true){}
    @Synchronized fun get(token:String,path:String):String? {
        val k=token+"|"+path
        return entries[k]?.takeIf{android.os.SystemClock.elapsedRealtime()-it.at in 0L..60000L}?.url.also{if(it==null)entries.remove(k)}
    }
    @Synchronized fun put(token:String,path:String,url:String){
        entries[token+"|"+path]=Entry(url,android.os.SystemClock.elapsedRealtime())
        while(entries.size>100)entries.remove(entries.keys.first())
    }
    private val locks=Array(64){Mutex()}
    private var generation=0L
    @Synchronized private fun stamp()=generation
    @Synchronized private fun putIfCurrent(token:String,path:String,url:String,expected:Long):Boolean {
        if(expected!=generation)return false
        put(token,path,url)
        return true
    }
    suspend fun resolve(token:String,path:String,load:()->String?):String? {
        val expected=stamp()
        return locks[((token+"|"+path).hashCode() and Int.MAX_VALUE)%locks.size].withLock {
            coroutineContext.ensureActive()
            if(stamp()!=expected)return@withLock null
            get(token,path)?.let{return@withLock it}
            val url=load()?:return@withLock null
            coroutineContext.ensureActive()
            if(putIfCurrent(token,path,url,expected))url else null
        }
    }
    @Synchronized fun clear(){generation++;entries.clear()}
}
