package et.sera.nativeapp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Coarse LRU touches reduce write amplification without extending snapshot expiry. */
internal fun seraCacheTouchDue(last:Long,now:Long):Boolean =
    last<=0L || now<last || now-last>=30_000L

/** Structured, bounded fan-out for independent authenticated read requests. */
internal suspend fun <A,B,C> seraParallelReads(first:()->A,second:()->B,third:()->C):Triple<A,B,C> = coroutineScope {
    val a=async(Dispatchers.IO){first()}
    val b=async(Dispatchers.IO){second()}
    val c=async(Dispatchers.IO){third()}
    Triple(a.await(),b.await(),c.await())
}

/** Preserve first-match semantics while replacing repeated linear scans by a single index. */
internal fun <T,K> seraFirstByKeys(rows:List<T>,keys:(T)->Iterable<K>):Map<K,T> =
    buildMap { for(row in rows)for(key in keys(row))if(!containsKey(key))put(key,row) }

/** Smaller authenticated image variants on limited links, using only server-supported sizes. */
internal fun seraPreviewWidth(width:Int,height:Int,constrained:Boolean):Int {
    val requested=maxOf(width,height)
    return when {
        constrained || requested<=480 -> 480
        requested<=800 -> 800
        else -> 1200
    }
}

/** Keep essential scrolling usable during calls, but avoid speculative requests. */
internal fun seraFeedPrefetchDistance(constrained:Boolean,activeCall:Boolean):Int =
    if(constrained||activeCall)1 else 3
