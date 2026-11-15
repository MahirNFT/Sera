package et.sera.nativeapp

/** Identical routes are UI events, not new conversations. */
internal fun seraContinuityRouteChanges(current:String?,requested:String?)=requested!=null&&current!=requested

/** A single retained destination. A new conversation evicts the old state. */
internal class SeraContinuitySlot<T>(private val create:()->T){
    private var id:String?=null
    private var value=create()
    fun get(requested:String?):T{
        if(id!=requested){id=requested;value=create()}
        return value
    }
}

/** Signed avatar URLs have a short lifetime; reuse only within a conservative window. */
internal fun seraContinuityAvatarFresh(now:Long,signedAt:Long)=signedAt>0L&&now>=signedAt&&now-signedAt<120000L

internal data class SeraContinuityIdentity(val peer:String,val name:String?,val path:String?,val photo:String?,val signedAt:Long)
