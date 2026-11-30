package et.sera.nativeapp

/** Retry only a failed read when connectivity returns or a new network arrives.
 * Never retry authorization failures, writes, healthy feeds or active requests.
 */
internal fun seraRetryFeedOnReconnect(before:SeraLinkState,after:SeraLinkState,state:SeraFeedState):Boolean{
    val changed=after.available&&(!before.available||before.networkId!=after.networkId)
    return changed&&!state.refreshing&&!state.appending&&state.error.isNotBlank()&&
        !state.error.contains("HTTP 401")&&!state.error.contains("HTTP 403")&&!state.error.contains("HTTP 404")
}
