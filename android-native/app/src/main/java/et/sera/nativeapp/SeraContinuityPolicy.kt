package et.sera.nativeapp

/** Identical routes are UI events, not new conversations. */
internal fun seraContinuityRouteChanges(current:String?,requested:String?)=requested!=null&&current!=requested

/** Only the duplicate draft of a restored send may be discarded. */
internal fun seraContinuityDiscardDuplicateDraft(draft:String,pendingBody:String)=draft.isNotBlank()&&draft==pendingBody

/** Signed avatar URLs have a short lifetime; reuse only within a conservative window. */
internal fun seraContinuityAvatarFresh(now:Long,signedAt:Long)=signedAt>0L&&now>=signedAt&&now-signedAt<120000L

internal data class SeraContinuityIdentity(val peer:String,val name:String?,val path:String?,val photo:String?,val signedAt:Long)
