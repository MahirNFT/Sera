package et.sera.nativeapp

import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val SERA_ANDROID_FEED_PAGE_SIZE=5

/** A separate account/mode-scoped stream of optional details. Invalidated generations cannot overwrite current rows. */
internal class SeraFeedEnrichment {
    private val mutable=MutableStateFlow<Map<String,SeraPost>>(emptyMap())
    val rows=mutable.asStateFlow()
    private var generation=0L
    @Synchronized fun begin():Long { generation++;mutable.value=emptyMap();return generation }
    @Synchronized fun publish(expected:Long,posts:List<SeraPost>){
        if(expected!=generation)return
        mutable.value=(mutable.value+posts.associateBy{it.id}).entries.toList().takeLast(120).associate{it.key to it.value}
    }
    @Synchronized fun clear(){generation++;mutable.value=emptyMap()}
}

internal class SeraPostPagingSource(
    private val token:String,private val personalized:Boolean=false,private val savedOnly:Boolean=false,
    private val onFirstPage:((List<SeraPost>)->Unit)?=null,
    private val enrichment:SeraFeedEnrichment=SeraFeedEnrichment()
):PagingSource<Int,SeraPost>(){
    private val generation=enrichment.begin()
    private val worker=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+Dispatchers.IO)
    init{registerInvalidatedCallback{worker.cancel()}}
    override fun getRefreshKey(state:PagingState<Int,SeraPost>):Int? {
        val anchor=state.anchorPosition?:return null
        val page=state.closestPageToPosition(anchor)
        return page?.prevKey?.plus(1)?:page?.nextKey?.minus(1)
    }
    override suspend fun load(params:LoadParams<Int>):LoadResult<Int,SeraPost>{
        val page=params.key?:0
        return try{
            val result=withTimeoutOrNull(24_000L){
                runInterruptible(Dispatchers.IO){loadSeraFeedBase(token,page,personalized=personalized,savedOnly=savedOnly,pageSize=SERA_ANDROID_FEED_PAGE_SIZE)}
            }?:return LoadResult.Error(IllegalStateException("Feed request timed out. Please retry."))
            val posts=result.first?:return LoadResult.Error(IllegalStateException(result.second))
            android.util.Log.d("SeraFeed","Returning page to UI: ${posts.size} rows")
            if(page==0&&!personalized&&!savedOnly)onFirstPage?.invoke(posts)
            if(posts.isNotEmpty())worker.launch{
                val details=withTimeoutOrNull(35_000L){runInterruptible(Dispatchers.IO){enrichSeraFeed(token,posts)}}?.first
                if(details!=null&&!invalid){
                    enrichment.publish(generation,details)
                    android.util.Log.d("SeraFeed","Optional details ready: ${details.size} rows")
                    if(page==0&&!personalized&&!savedOnly)onFirstPage?.invoke(details)
                }else android.util.Log.w("SeraFeed","Optional details unavailable; base posts retained")
            }
            LoadResult.Page(posts,if(page==0)null else page-1,if(posts.size<SERA_ANDROID_FEED_PAGE_SIZE)null else page+1)
        }catch(cancelled:kotlinx.coroutines.CancellationException){throw cancelled}
        catch(error:Exception){LoadResult.Error(error)}
    }
}

internal fun pagedSeraPosts(token:String,personalized:Boolean=false,savedOnly:Boolean=false,onFirstPage:((List<SeraPost>)->Unit)?=null,enrichment:SeraFeedEnrichment=SeraFeedEnrichment())=Pager(
    config=PagingConfig(pageSize=SERA_ANDROID_FEED_PAGE_SIZE,initialLoadSize=SERA_ANDROID_FEED_PAGE_SIZE,prefetchDistance=2,maxSize=120,enablePlaceholders=false),
    pagingSourceFactory={SeraPostPagingSource(token,personalized,savedOnly,onFirstPage,enrichment)}
).flow

/** Account-scoped feed generations; cancellation drops all cached pages and details. */
internal class SeraFeedSession(private val token:String,context:android.content.Context,private val user:String){
    val accountId:String get()=user
    private val cacheLock=Any()
    private var closed=false
    private val cache by lazy{runCatching{SeraFeedPreviewCache(context.applicationContext,user)}.getOrNull()}
    fun readPreview():List<SeraFeedPreview> = synchronized(cacheLock){if(closed)emptyList() else runCatching{cache?.read().orEmpty()}.getOrDefault(emptyList())}
    private val scope=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+Dispatchers.Main.immediate)
    private val streams=mutableMapOf<Pair<Boolean,Boolean>,kotlinx.coroutines.flow.Flow<androidx.paging.PagingData<SeraPost>>>()
    private val details=mutableMapOf<Pair<Boolean,Boolean>,SeraFeedEnrichment>()
    private val revisions=mutableMapOf<Pair<Boolean,Boolean>,Int>()
    private val directFeeds=mutableMapOf<Pair<Boolean,Boolean>,SeraDirectFeed>()
    fun direct(personalized:Boolean,saved:Boolean)=directFeeds.getOrPut(personalized to saved){SeraDirectFeed(token,personalized,saved,::storePreview,onAccessLost=::invalidatePreview)}
    fun enrichment(personalized:Boolean,saved:Boolean)=details.getOrPut(personalized to saved){SeraFeedEnrichment()}
    fun invalidatePreview(){scope.launch(Dispatchers.IO){synchronized(cacheLock){if(!closed)runCatching{cache?.clear()};Unit}}}
    private fun storePreview(rows:List<SeraPost>){scope.launch(Dispatchers.IO){synchronized(cacheLock){if(!closed)runCatching{cache?.write(rows)};Unit}}}
    fun stream(personalized:Boolean,saved:Boolean)=streams.getOrPut(personalized to saved){pagedSeraPosts(token,personalized,saved,::storePreview,enrichment(personalized,saved)).cachedIn(scope)}
    fun changed(personalized:Boolean,saved:Boolean,revision:Int):Boolean{val previous=revisions.put(personalized to saved,revision);return previous!=null&&previous!=revision}
    fun clearOnSignOut()=synchronized(cacheLock){closed=true;runCatching{cache?.clear()};Unit}
    fun close(){synchronized(cacheLock){closed=true};directFeeds.values.forEach{it.close()};directFeeds.clear();scope.cancel();streams.clear();details.values.forEach{it.clear()};details.clear();revisions.clear()}
}

// Direct publication from the IO worker avoids a suspended PagingSource handoff.
// Each mode and authenticated session has independent state and generation.
internal data class SeraFeedState(
    val rows:List<SeraPost> = emptyList(),
    val details:Map<String,SeraPost> = emptyMap(),
    val refreshing:Boolean=true,
    val appending:Boolean=false,
    val error:String="",
    val nextPage:Int=0,
    val hasMore:Boolean=true
)
/** Fresh base fields always win; only display metadata survives an in-flight refresh. */
internal fun retainFeedDisplay(base:SeraPost, previous:SeraPost?):SeraPost? {
    if(previous==null||base.id!=previous.id||base.authorId!=previous.authorId)return null
    val sameSource=base.repostOf!=null&&base.repostOf==previous.repostOf&&base.audience==previous.audience
    return base.copy(author=previous.author,headline=previous.headline,avatarUrl=previous.avatarUrl,
        identityVerified=previous.identityVerified,authorResolved=previous.authorResolved,
        originalAvailable=if(sameSource)previous.originalAvailable else null,
        originalAuthorId=if(sameSource)previous.originalAuthorId else null,
        repostAuthor=if(sameSource)previous.repostAuthor else null,
        originalTime=if(sameSource)previous.originalTime else null,
        originalTitle=if(sameSource)previous.originalTitle else null,
        originalBody=if(sameSource)previous.originalBody else null,
        originalAvatar=if(sameSource)previous.originalAvatar else null,
        imageUrl=if(sameSource||base.repostOf==null&&base.editedAt==previous.editedAt)previous.imageUrl else null,
        imagePreviewUrl=if(sameSource||base.repostOf==null&&base.editedAt==previous.editedAt)previous.imagePreviewUrl else null,
        liked=previous.liked,saved=previous.saved,repostCount=previous.repostCount,reposted=previous.reposted,interactionsReady=false)
}
internal fun mergeFeedDetails(fresh:SeraPost,previous:SeraPost?):SeraPost {
    if(previous==null||fresh.authorId!=previous.authorId||fresh.id!=previous.id)return fresh
    val keepAuthor=!fresh.authorResolved&&previous.authorResolved
    val keepOriginalAuthor=!fresh.authorResolved&&fresh.originalAvailable==true&&fresh.originalAuthorId!=null&&fresh.originalAuthorId==previous.originalAuthorId&&fresh.repostOf==previous.repostOf
    return fresh.copy(author=if(keepAuthor)previous.author else fresh.author,
        avatarUrl=if(keepAuthor)previous.avatarUrl else fresh.avatarUrl,headline=if(keepAuthor)previous.headline else fresh.headline,
        authorResolved=fresh.authorResolved||keepAuthor,identityVerified=if(keepAuthor)previous.identityVerified else fresh.identityVerified,
        repostAuthor=if(keepOriginalAuthor)previous.repostAuthor?:fresh.repostAuthor else fresh.repostAuthor,
        originalAvatar=if(keepOriginalAuthor)previous.originalAvatar else fresh.originalAvatar)
}
internal class SeraDirectFeed(
    private val token:String,
    private val personalized:Boolean,
    private val savedOnly:Boolean,
    private val onFirstPage:((List<SeraPost>)->Unit)?=null,
    private val fetch: (Int) -> Pair<List<SeraPost>?, String> = {page->loadSeraFeedChecked(token,page,personalized,savedOnly,SERA_ANDROID_FEED_PAGE_SIZE)},
    private val enrich: (List<SeraPost>) -> List<SeraPost>? = {rows->enrichSeraFeed(token,rows).first},
    private val onAccessLost:()->Unit={},
    private val requestTimeoutMs:Long=45000L
){
    private val mutable=MutableStateFlow(SeraFeedState())
    val state=mutable.asStateFlow()
    private val worker=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+Dispatchers.IO)
    private var generation=0L
    private var closed=false
    private var started=false
    private val baseExecutor=java.util.concurrent.Executors.newFixedThreadPool(2){task->Thread(task,"sera-feed-base").apply{isDaemon=true}}
    private var baseJob:java.util.concurrent.Future<*>?=null
    private val mainHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private var deadline:Runnable?=null
    private var requestSequence=0L
    private var failedPage=0
    private val detailJobs=mutableListOf<kotlinx.coroutines.Job>()
    @Synchronized fun start(){if(!closed&&!started)refresh()}
    @Synchronized fun refresh(){
        if(closed)return
        started=true
        generation++
        failedPage=0
        baseJob?.cancel(true)
        deadline?.let{mainHandler.removeCallbacks(it)};deadline=null
        detailJobs.forEach{it.cancel()};detailJobs.clear()
        mutable.value=mutable.value.copy(refreshing=true,appending=false,error="",nextPage=0,hasMore=true)
        load(generation,0)
    }
    @Synchronized fun append(){
        val s=mutable.value
        if(closed||!started||s.refreshing||s.appending||!s.hasMore||s.error.isNotBlank())return
        mutable.value=s.copy(appending=true)
        load(generation,s.nextPage)
    }
    @Synchronized fun retry(){
        val s=mutable.value
        if(failedPage==0||s.nextPage==0||s.refreshing||s.rows.isEmpty())refresh()
        else {mutable.value=s.copy(error="");append()}
    }
    private fun load(expected:Long,page:Int){
        val sequence=++requestSequence
        val timeout=Runnable{
            synchronized(this){
                if(closed||expected!=generation||sequence!=requestSequence||deadline==null)return@synchronized
                deadline=null
                baseJob?.cancel(true)
                fail(expected,page,"Feed request timed out. Please retry.")
                // Late responses (including transport calls ignoring interruption) cannot commit.
                generation++
                android.util.Log.w("SeraFeed","Base request deadline reached page=$page")
            }
        }
        deadline=timeout
        mainHandler.postDelayed(timeout,requestTimeoutMs)
        baseJob=baseExecutor.submit{
            val response=try{
                android.util.Log.d("SeraFeed","Base request start generation=$expected page=$page")
                val initial=fetch(page)
                android.util.Log.d("SeraFeed","Base request returned generation=$expected page=$page rows=${initial.first?.size ?: -1}")
                if(initial.first==null&&page==0&&!initial.second.contains("HTTP 401")&&!initial.second.contains("HTTP 403")){
                    Thread.sleep(750L)
                    if(Thread.currentThread().isInterrupted)return@submit
                    fetch(page)
                }else initial
            }catch(e:InterruptedException){Thread.currentThread().interrupt();return@submit}
            catch(e:Throwable){
                android.util.Log.e("SeraFeed","Base request failure type="+e.javaClass.simpleName)
                if(e is VirtualMachineError||e is ThreadDeath)throw e
                null to "Unable to load posts. Please retry."
            }
            // The exact base row commit runs on Android's UI dispatcher.
            mainHandler.post{
                synchronized(this){
                    if(closed||expected!=generation||sequence!=requestSequence){
                        android.util.Log.d("SeraFeed","Discard base rows generation=$expected current=$generation")
                        return@synchronized
                    }
                    mainHandler.removeCallbacks(timeout);deadline=null
                    val rows=response.first
                    if(rows==null){fail(expected,page,response.second.ifBlank{"Unable to load posts."});return@synchronized}
                    if(!publish(expected,page,rows))return@synchronized
                    if(page==0&&!personalized&&!savedOnly&&rows.isEmpty())runCatching{onFirstPage?.invoke(rows)}
                    scheduleDetails(expected,page,rows)
                }
            }
        }
    }
    @Synchronized private fun publish(expected:Long,page:Int,rows:List<SeraPost>):Boolean{
        if(closed||expected!=generation){android.util.Log.d("SeraFeed","Discard base rows generation=$expected current=$generation closed=$closed");return false}
        android.util.Log.d("SeraFeed","Publishing base rows generation=$expected page=$page size=${rows.size}")
        val prior=mutable.value
        val combined=if(page==0)rows.distinctBy{it.id} else (prior.rows+rows).distinctBy{it.id}
        val retained=combined.mapNotNull{base->retainFeedDisplay(base,prior.details[base.id])?.let{base.id to it}}.toMap()
        mutable.value=prior.copy(rows=combined,details=if(page==0)retained else prior.details,refreshing=false,appending=false,error="",nextPage=page+1,hasMore=rows.size==SERA_ANDROID_FEED_PAGE_SIZE)
        android.util.Log.d("SeraFeed","Direct feed published: ${combined.size} rows")
        return true
    }
    @Synchronized private fun fail(expected:Long,page:Int,message:String){
        if(!closed&&expected==generation){android.util.Log.w("SeraFeed","Base request failed generation=$expected page=$page");failedPage=page;val denied=message.contains("HTTP 401")||message.contains("HTTP 403");if(denied)onAccessLost();mutable.value=mutable.value.copy(rows=if(denied)emptyList() else mutable.value.rows,details=if(denied)emptyMap() else mutable.value.details,refreshing=false,appending=false,error=message)}
    }
    @Synchronized private fun scheduleDetails(expected:Long,page:Int,rows:List<SeraPost>){
        if(closed||expected!=generation||rows.isEmpty())return
        detailJobs.removeAll{it.isCompleted}
        detailJobs.add(worker.launch{
            try{
                var details=enrich(rows)
                if(details==null||details.any{!it.authorResolved||it.repostOf!=null&&it.originalAvailable==null}){
                    kotlinx.coroutines.delay(750L)
                    val retry=enrich(rows)
                    if(retry!=null)details=retry
                }
                val resolved=details?:rows
                if(publishDetails(expected,resolved)&&page==0&&!personalized&&!savedOnly){
                    val current=mutable.value.details
                    val cacheRows=rows.mapNotNull{current[it.id]}
                    if(cacheRows.all{it.authorResolved})onFirstPage?.invoke(cacheRows)
                }
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){android.util.Log.w("SeraFeed","Optional details failed: "+e.javaClass.simpleName)}
        })
    }
    @Synchronized private fun publishDetails(expected:Long,rows:List<SeraPost>):Boolean{
        if(closed||expected!=generation)return false
        val prior=mutable.value
        val merged=rows.associate{it.id to mergeFeedDetails(it,prior.details[it.id])}
        mutable.value=prior.copy(details=prior.details+merged)
        android.util.Log.d("SeraFeed","Direct feed details ready: ${rows.size} rows")
        return true
    }
    @Synchronized fun close(){closed=true;generation++;deadline?.let{mainHandler.removeCallbacks(it)};deadline=null;baseJob?.cancel(true);baseExecutor.shutdownNow();worker.cancel();mutable.value=SeraFeedState(refreshing=false,hasMore=false);android.util.Log.d("SeraFeed","Direct feed closed generation=$generation")}
}

/** ViewModel owns the authenticated feed across configuration changes and transient UI disposal.
 * No credentials or account identifiers are logged. Different accounts never share rows. */
internal class SeraFeedOwner:androidx.lifecycle.ViewModel(){
    private var session:SeraFeedSession?=null
    private var token:String?=null
    private var account:String?=null
    @Synchronized fun acquire(access:String,context:android.content.Context,user:String):SeraFeedSession{
        require(access.isNotBlank()&&user.isNotBlank())
        val existing=session
        if(existing!=null&&token==access&&account==user){android.util.Log.d("SeraFeed","Reusing authenticated feed session");return existing}
        if(existing!=null){if(account!=user)existing.clearOnSignOut();existing.close()}
        return SeraFeedSession(access,context.applicationContext,user).also{session=it;token=access;account=user;android.util.Log.d("SeraFeed","Created authenticated feed session")}
    }
    @Synchronized fun signOut(){session?.clearOnSignOut();session?.close();session=null;token=null;account=null;android.util.Log.d("SeraFeed","Feed owner signed out")}
    override fun onCleared(){synchronized(this){session?.close();session=null;token=null;account=null};android.util.Log.d("SeraFeed","Feed owner cleared");super.onCleared()}
}
