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
