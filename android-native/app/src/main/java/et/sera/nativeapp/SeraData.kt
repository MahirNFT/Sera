package et.sera.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class SeraPost(val id: String, val authorId: String, val title: String, val body: String, val likes: Int, val comments: Int, val shares: Int, val kind: String, val publishedAt: String, val author: String = "SERA member", val headline: String = "", val imageUrl: String? = null, val liked: Boolean = false, val avatarUrl: String? = null, val repostOf: String? = null, val repostAuthor: String? = null, val originalTime: String? = null, val originalTitle: String? = null, val originalBody: String? = null, val repostNote: String = "", val repostCount: Int = 0, val reposted: Boolean = false, val originalAvatar: String? = null, val originalAuthorId: String? = null, val audience:String="public", val editedAt:String?=null, val saved:Boolean=false,val identityVerified:Boolean=false,val imagePreviewUrl:String?=null, val authorResolved:Boolean=false, val originalAvailable:Boolean?=null, val interactionsReady:Boolean=false)

// Bound the entire HTTP exchange, including reading the response body. Never log credentials.
private val seraFeedHttp=SeraHttp.client

private fun request(token: String, path: String, auth: Boolean = false): Pair<String?, String> {
    return try {
        val base=BuildConfig.SUPABASE_URL.trimEnd('/')
        val req=Request.Builder().url(base+(if(auth)"/auth/v1/" else "/rest/v1/")+path)
            .header("apikey",BuildConfig.SUPABASE_ANON_KEY)
            .header("Authorization","Bearer $token").header("Accept","application/json").build()
        seraFeedHttp.newCall(req).execute().use { response ->
            if(!response.isSuccessful) return null to "Sera request failed (HTTP ${response.code})."
            val body=response.body?.string()?:return null to "Empty server response. Please retry."
            if(path.startsWith("posts?"))android.util.Log.d("SeraFeed","Post response decoded: ${body.length} characters")
            body to ""
        }
    } catch(e:Exception) {
        if(path.startsWith("posts?"))android.util.Log.w("SeraFeed","Post transport failed: "+e.javaClass.simpleName)
        null to "Network unavailable. Please retry."
    }
}

fun loadSeraFeed(token: String, page: Int = 0, postId: String? = null, personalized:Boolean=false,savedOnly:Boolean=false,onBasePosts:((List<SeraPost>)->Unit)?=null,pageSize:Int=20): Pair<List<SeraPost>?, String> {
    val base=loadSeraFeedBase(token,page,postId,personalized,savedOnly,pageSize)
    val rows=base.first?:return base
    onBasePosts?.invoke(rows)
    return enrichSeraFeed(token,rows)
}

/** Main feed reads use the same authenticated RLS query as the SERA website. */
private fun requestNativeFeed(token:String,page:Int,personalized:Boolean,pageSize:Int):Pair<String?,String>{
    val started=android.os.SystemClock.elapsedRealtime()
    var status=0
    val result=try{
        val view=if(personalized)"for-you" else "latest"
        val url="https://sera.hisabtech.com/api/native/feed?page=$page&limit=$pageSize&view=$view"
        val request=Request.Builder().url(url)
            .header("Authorization","Bearer $token")
            .header("Accept","application/json")
            .header("Cache-Control","no-store")
            .get().build()
        seraFeedHttp.newCall(request).execute().use{response->
            status=response.code
            val body=response.body?.string().orEmpty()
            if(response.isSuccessful&&body.isNotBlank())body to ""
            else {
                val message=runCatching{JSONObject(body).optString("error")}.getOrNull()
                    ?.takeIf{it.isNotBlank()}?:"Unable to load posts. Please retry."
                null to if(status==401||status==403)"Feed access denied (HTTP $status)." else message
            }
        }
    }catch(e:Exception){
        null to "Network unavailable. Please retry."
    }
    SeraPerformance.record("feed",started,status)
    return result
}

internal fun loadSeraFeedBase(token:String,page:Int=0,postId:String?=null,personalized:Boolean=false,savedOnly:Boolean=false,pageSize:Int=20):Pair<List<SeraPost>?,String>{
    require(pageSize in 1..20)
    if(postId!=null && !Regex("^[0-9a-fA-F-]{36}$").matches(postId))return null to "Invalid post."
    val filter=postId?.let{"&id=eq.$it"}?:""
    val savedJoin=if(savedOnly)",post_saves!inner(post_id)" else ""
    val nativeFeed=postId==null&&!savedOnly
    var nativeFeedResponse=nativeFeed
    val directPostPath="posts?select=id,author_id,title,body,kind,like_count,comment_count,share_count,published_at,repost_of,repost_note,audience,edited_at$savedJoin&status=eq.published&order=published_at.desc,id.desc&limit=$pageSize&offset=${page * pageSize}$filter"
    val result = if(nativeFeed){
        val primary=requestNativeFeed(token,page,personalized,pageSize)
        val denied=primary.second.contains("HTTP 401")||primary.second.contains("HTTP 403")
        if(primary.first!=null||personalized||denied)primary
        else{
            android.util.Log.w("SeraFeed","Native Latest endpoint unavailable; retrying authenticated RLS query")
            nativeFeedResponse=false
            request(token,directPostPath)
        }
    }else request(token,directPostPath)
    val body = result.first ?: return null to result.second
    return try {
        val array = if(nativeFeedResponse) JSONObject(body).optJSONArray("posts") ?: return null to "Unable to read the feed response." else JSONArray(body)
        val posts = (0 until array.length()).map {
            val item = array.getJSONObject(it)
            SeraPost(
                id = item.optString("id"),
                authorId = item.optString("author_id"),
                title = item.optString("title"),
                body = item.optString("body"),
                likes = item.optInt("like_count"),
                comments = item.optInt("comment_count"),
                shares = item.optInt("share_count"),
                kind = item.optString("kind"),
                publishedAt = item.optString("published_at"),
                repostOf = item.optString("repost_of").takeIf { it.isNotBlank() && it != "null" }, repostNote = item.optString("repost_note").takeUnless{it=="null"}.orEmpty(), audience=item.optString("audience","public"),editedAt=item.optString("edited_at").takeUnless{it.isBlank()||it=="null"}
            )
        }
        android.util.Log.d("SeraFeed","Decoded ${posts.size} post rows")
        posts to ""
    } catch(e:Exception){null to "Unable to read the feed response."}
}

/** Confirm a surprising empty Latest response against a minimal RLS-filtered head read.
 * Never bypass authentication or return posts from a different audience. */
internal fun loadSeraFeedChecked(token:String,page:Int,personalized:Boolean,savedOnly:Boolean,pageSize:Int):Pair<List<SeraPost>?,String>{
    val first=loadSeraFeedBase(token,page,personalized=personalized,savedOnly=savedOnly,pageSize=pageSize)
    val firstRows=first.first
    if(page!=0||savedOnly||firstRows?.isNotEmpty()==true){android.util.Log.d("SeraFeed","Checked feed returning rows=${firstRows?.size ?: -1}");return first}
    if(first.first==null)return first

    val visible=seraLatestFeedVisibleCount(token)
    if(visible.second.isNotBlank())return null to visible.second
    if(visible.first==0)return first

    // A positive RLS count means an empty page is suspect. Retry Latest once,
    // then confirm the count again before publishing a genuinely empty result.
    val retry=loadSeraFeedBase(token,page,personalized=false,savedOnly=false,pageSize=pageSize)
    val retryRows=retry.first
    if(retryRows==null||retryRows.isNotEmpty())return retry
    val confirmed=seraLatestFeedVisibleCount(token)
    if(confirmed.second.isNotBlank())return null to confirmed.second
    if(confirmed.first==0)return retry
    return null to "Published posts are available but could not be loaded. Please retry."
}

internal fun enrichSeraFeed(token:String,posts:List<SeraPost>):Pair<List<SeraPost>?,String>{
    if(posts.isEmpty())return emptyList<SeraPost>() to ""
    return try {
        val sourceAuthors = mutableMapOf<String, String>()
        val sourceRows = mutableMapOf<String, JSONObject>()
        val sourceIds = posts.mapNotNull { it.repostOf }.distinct()
        var originalsResolved=sourceIds.isEmpty()
        if (sourceIds.isNotEmpty()) {
            val originals = request(token,
                "posts?select=id,author_id,title,body,published_at&status=eq.published&id=in.(${sourceIds.joinToString(",")})")
            originals.first?.let { json ->
                val rows = JSONArray(json)
                originalsResolved=true
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    sourceAuthors[row.optString("id")] = row.optString("author_id"); sourceRows[row.optString("id")] = row
                }
            }
        }
        val authors = (posts.map { it.authorId } + sourceAuthors.values)
            .filter { it.isNotBlank() }.distinct()
        // Resolve visible profile names and avatars through the live member_cards RPC.
        // The old post_authors relation does not exist in the hosted schema.
        // Independent enrichment requests share one network round instead of a waterfall.
        val names = mutableMapOf<String,String>()
        val avatars = mutableMapOf<String,String>()
        val headlines = mutableMapOf<String,String>()
        val likedIds = mutableSetOf<String>()
        val savedIds = mutableSetOf<String>()
        val images = mutableMapOf<String,String>()
        val previews = mutableMapOf<String,String>()
        val idsForLikes = posts.joinToString(","){it.id}
        val ids = (posts.map{it.id}+sourceIds).distinct().joinToString(",")
        val stateIds=posts.map{it.repostOf?:it.id}.distinct()
        val badgesAndStates = kotlinx.coroutines.runBlocking {
            val badges = async(Dispatchers.IO){identityBadges(token,authors)}
            val heads = async(Dispatchers.IO){spaceRows(spaceCall(token,"sera_feed_headlines",JSONObject().put("p_ids",JSONArray(authors))).first)}
            val people = async(Dispatchers.IO){
                val raw=spaceCall(token,"member_cards",JSONObject().put("ids",JSONArray(authors))).first
                val rows=spaceRows(raw)
                val paths=rows.mapNotNull{it.optString("avatar_path").takeIf{p->p.isNotBlank()&&p!="null"}}.distinct()
                val signed=signedFeedAvatars(token,paths)
                Triple(rows,signed,raw!=null)
            }
            val likes = async(Dispatchers.IO){request(token,"post_likes?select=post_id&post_id=in.($idsForLikes)").first}
            val saves = async(Dispatchers.IO){request(token,"post_saves?select=post_id&post_id=in.($idsForLikes)").first}
            val media = async(Dispatchers.IO){request(token,"post_images?select=id,post_id,path&post_id=in.($ids)&order=sort_order.asc").first}
            val states = async(Dispatchers.IO){val raw=spaceCall(token,"sera_repost_states",JSONObject().put("p_ids",JSONArray(stateIds))).first;raw?.let{spaceRows(it).associateBy{row->row.optString("id")}}}
            heads.await().forEach{headlines[it.optString("id")]=it.optString("headline").takeUnless{v->v=="null"}.orEmpty()}
            val (rows,signed,profilesResolved)=people.await()
            rows.forEach{row->
                val id=row.optString("id");val name=row.optString("full_name")
                if(id.isNotBlank()&&name.isNotBlank()&&name!="null")names[id]=name
                signed[row.optString("avatar_path")]?.let{avatars[id]=it}
            }
            val likeResponse=likes.await()
            likeResponse?.let{json->val r=JSONArray(json);for(i in 0 until r.length())likedIds.add(r.getJSONObject(i).optString("post_id"))}
            val saveResponse=saves.await()
            saveResponse?.let{json->val r=JSONArray(json);for(i in 0 until r.length())savedIds.add(r.getJSONObject(i).optString("post_id"))}
            media.await()?.let{json->val r=JSONArray(json);for(i in 0 until r.length()){val row=r.getJSONObject(i);val id=row.optString("post_id");val path=row.optString("path");if(path.isNotBlank()&&!images.containsKey(id)){images[id]=authenticatedPostMedia(path);val mediaId=row.optString("id");if(SeraMessageAlerts.validId(mediaId))previews[id]="https://sera.hisabtech.com/api/post-media/"+mediaId}}}
            val stateRows=states.await()
            Triple(badges.await(),stateRows.orEmpty(),profilesResolved to (likeResponse!=null&&saveResponse!=null&&stateRows!=null))
        }
        val badges=badgesAndStates.first
        val repostStates=badgesAndStates.second
        posts.map { post ->
            post.copy(author = names[post.authorId] ?: if(badgesAndStates.third.first) "Sera member" else "Loading profile…",
                authorResolved=badgesAndStates.third.first,originalAvailable=post.repostOf?.let{if(originalsResolved)sourceRows.containsKey(it) else null},interactionsReady=badgesAndStates.third.second,
                headline = headlines[post.authorId].orEmpty(), imageUrl = images[post.repostOf ?: post.id], imagePreviewUrl=previews[post.repostOf?:post.id], liked = likedIds.contains(post.id), saved=savedIds.contains(post.id),identityVerified=post.authorId in badges,
                avatarUrl = avatars[post.authorId],
                repostAuthor = post.repostOf?.let { id -> sourceAuthors[id]?.let { author -> names[author] ?: if(badgesAndStates.third.first) "Sera member" else "Loading profile…" } }, originalTime=sourceRows[post.repostOf]?.optString("published_at"), originalTitle=sourceRows[post.repostOf]?.optString("title"), originalBody=sourceRows[post.repostOf]?.optString("body"), originalAvatar=avatars[sourceAuthors[post.repostOf]],originalAuthorId=sourceAuthors[post.repostOf],repostCount=repostStates[post.repostOf?:post.id]?.optInt("repost_count")?:0,reposted=repostStates[post.repostOf?:post.id]?.optBoolean("reposted")?:false)
        } to ""
    } catch (e: Exception) { android.util.Log.w("SeraFeed","Optional enrichment failed: "+e.javaClass.simpleName); null to "Unable to enrich the feed." }
}

/** Batch private avatar signing under the caller's own storage policies. */
private fun signedFeedAvatars(token:String,paths:List<String>):Map<String,String>{
    if(paths.isEmpty())return emptyMap()
    var connection:HttpURLConnection?=null
    return try{
        val base=BuildConfig.SUPABASE_URL.trimEnd('/')
        connection=(URL(base+"/storage/v1/object/sign/sera-account-private").openConnection() as HttpURLConnection).apply{
            requestMethod="POST";connectTimeout=10000;readTimeout=10000;doOutput=true
            setRequestProperty("apikey",BuildConfig.SUPABASE_ANON_KEY);setRequestProperty("Authorization","Bearer $token");setRequestProperty("Content-Type","application/json")
        }
        connection.outputStream.use{it.write(JSONObject().put("paths",JSONArray(paths)).put("expiresIn",300).toString().toByteArray())}
        if(connection.responseCode !in 200..299)return emptyMap()
        val rows=JSONArray(connection.inputStream.bufferedReader().use{it.readText()})
        buildMap{for(i in 0 until rows.length()){val row=rows.getJSONObject(i);val path=row.optString("path");val signed=row.optString("signedURL").ifBlank{row.optString("signedUrl")};if(path.isNotBlank()&&signed.isNotBlank()&&signed!="null")put(path,if(signed.startsWith("https://"))signed else base+"/storage/v1/"+signed.trimStart('/'))}}
    }catch(_:Exception){emptyMap()}finally{connection?.disconnect()}
}

internal fun signedPostImage(token: String, path: String, bucket: String = "sera-post-media"): String? {
    if (path.isBlank()) return null
    return try {
        val encodedPath = path.split("/").joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8") }
        val connection = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') + "/storage/v1/object/sign/" + bucket + "/" + encodedPath).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json")
        }
        connection.outputStream.use { it.write("""{"expiresIn":3600}""".toByteArray()) }
        val body = if (connection.responseCode in 200..299) connection.inputStream.bufferedReader().use { it.readText() } else ""
        connection.disconnect()
        val signed = JSONObject(body).optString("signedURL").ifBlank { JSONObject(body).optString("signedUrl") }
        if (signed.isBlank()) null else if (signed.startsWith("https://")) signed else BuildConfig.SUPABASE_URL.trimEnd('/') + "/storage/v1" + signed.let { if (it.startsWith("/")) it else "/$it" }
    } catch (e: Exception) { null }
}

internal fun authenticatedPostMedia(path:String):String=BuildConfig.SUPABASE_URL.trimEnd('/')+"/storage/v1/object/authenticated/sera-post-media/"+path.split('/').joinToString("/"){android.net.Uri.encode(it)}

/** Cache only a server-validated account snapshot for this access token.
 * The server remains authoritative for every protected data operation. */
internal object SeraAccountSnapshot {
    private data class Entry(val access:String,val account:JSONObject,val at:Long)
    private val entry=java.util.concurrent.atomic.AtomicReference<Entry?>(null)
    private val generation=java.util.concurrent.atomic.AtomicLong(0)
    private val readLock=Any()
    fun seed(access:String,account:JSONObject?){
        if(account==null||account.optString("id").isBlank())return
        entry.set(Entry(access,account,android.os.SystemClock.elapsedRealtime()))
    }
    // Sign-out must never wait on an in-flight network call.
    fun clear(){generation.incrementAndGet();entry.set(null)}
    fun read(access:String):Pair<JSONObject?,String> = synchronized(readLock){
        val current=entry.get()
        if(current!=null&&current.access==access&&android.os.SystemClock.elapsedRealtime()-current.at in 0L..120000L)return@synchronized current.account to ""
        val before=generation.get()
        val result=request(access,"user",true)
        val body=result.first?:return@synchronized null to result.second
        val account=runCatching{JSONObject(body)}.getOrNull()
        if(account==null||account.optString("id").isBlank())return@synchronized null to "Unable to read your account."
        if(before==generation.get()){
            val next=Entry(access,account,android.os.SystemClock.elapsedRealtime())
            entry.set(next)
            if(before!=generation.get())entry.compareAndSet(next,null)
        }
        account to ""
    }
}

fun loadSeraIdentity(token: String): Pair<String?, String> {
    val result=SeraAccountSnapshot.read(token)
    val user=result.first?:return null to result.second
    val name=user.optJSONObject("user_metadata")?.optString("full_name")?.takeIf{it.isNotBlank()}?:"Sera member"
    return (name+"\n"+user.optString("email")) to ""
}

fun setSeraLike(token: String, postId: String, liked: Boolean): Pair<Boolean, String> = setSeraPostInteraction(token,postId,liked,"post_likes")
fun setSeraSaved(token:String,postId:String,saved:Boolean):Pair<Boolean,String> = setSeraPostInteraction(token,postId,saved,"post_saves")
private fun setSeraPostInteraction(token:String,postId:String,liked:Boolean,table:String):Pair<Boolean,String> {
    if (!Regex("^[0-9a-fA-F-]{36}$").matches(postId)) return false to "Invalid post."
    return try {
        val userResult = request(token, "user", true)
        val userBody = userResult.first ?: return false to "Please sign in again."
        val userId = JSONObject(userBody).optString("id")
        if (userId.isBlank()) return false to "Please sign in again."
        val path = if (liked) "$table?post_id=eq.$postId&user_id=eq.$userId" else table
        val connection = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') + "/rest/v1/" + path).openConnection() as HttpURLConnection).apply {
            requestMethod = if (liked) "DELETE" else "POST"
            connectTimeout = 15000; readTimeout = 15000
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer $token")
            if (!liked) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "return=minimal")
            }
        }
        if (!liked) connection.outputStream.use {
            it.write(JSONObject().put("post_id", postId).toString().toByteArray())
        }
        val status = connection.responseCode
        val response = if(status !in 200..299) connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty() else ""
        connection.disconnect()
        val duplicate = !liked && status == 409 && runCatching { JSONObject(response).optString("code") == "23505" }.getOrDefault(false)
        (status in 200..299 || duplicate) to if (status in 200..299 || duplicate) "" else "Unable to update reaction (HTTP $status)."
    } catch (e: Exception) { false to "Connection failed. Please retry." }
}

fun loadSeraUserId(token: String): Pair<String?, String> {
    val response=SeraAccountSnapshot.read(token)
    val user=response.first?:return null to response.second
    return user.optString("id").takeIf{it.isNotBlank()} to ""
}

/** Resolve the authenticated member's existing avatar without public storage access. */
fun loadSeraCurrentAvatar(token: String, userId: String): String? {
    if (userId.isBlank() || BuildConfig.SUPABASE_ANON_KEY.isBlank()) return null
    return try {
        val connection = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') +
            "/rest/v1/rpc/member_cards").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 11000
            readTimeout = 13000
            doOutput = true
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use {
                it.write(JSONObject().put("ids", JSONArray().put(userId))
                    .toString().toByteArray(Charsets.UTF_8))
            }
            if (connection.responseCode !in 200..299) return null
            val rows = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            if (rows.length() == 0) return null
            val path = rows.getJSONObject(0).optString("avatar_path")
            if (path.isBlank() || path == "null") null else
                signedPostImage(token, path, "sera-account-private")
        } finally { connection.disconnect() }
    } catch (_: Exception) { null }
}

/** Exact count from the authenticated/RLS-filtered posts endpoint, used only to validate empty feed responses. */
internal fun seraLatestFeedVisibleCount(token:String):Pair<Int?,String>{
    return try{
        val base=BuildConfig.SUPABASE_URL.trimEnd('/')
        val request=Request.Builder()
            .url(base+"/rest/v1/posts?select=id&status=eq.published")
            .header("apikey",BuildConfig.SUPABASE_ANON_KEY)
            .header("Authorization","Bearer $token")
            .header("Accept","application/json")
            .header("Prefer","count=exact")
            .header("Range-Unit","items")
            .header("Range","0-0")
            .head()
            .build()
        seraFeedHttp.newCall(request).execute().use{response->
            if(!response.isSuccessful)return null to "Unable to verify whether published posts are available. Please retry."
            val raw=response.header("Content-Range")?.substringAfter('/',"")?.trim()
            val count=raw?.toIntOrNull()
            if(count!=null)count to "" else null to "Unable to verify whether published posts are available. Please retry."
        }
    }catch(e:Exception){
        null to "Unable to verify whether published posts are available. Please retry."
    }
}

/** Minimal authenticated/RLS-filtered latest-feed probe: no post bodies or media. */
internal data class SeraFeedHead(val id:String,val publishedAt:String)
internal fun seraLatestFeedHead(token:String):Pair<SeraFeedHead?,String>{
    val result=request(token,"posts?select=id,published_at&status=eq.published&order=published_at.desc,id.desc&limit=1")
    val body=result.first?:return null to result.second
    return runCatching{JSONArray(body).optJSONObject(0)?.let{row->row.optString("id").takeIf{it.isNotBlank()}?.let{SeraFeedHead(it,row.optString("published_at"))}} to ""}.getOrElse{null to "Unable to check feed freshness."}
}

internal fun seraFeedHeadIsNewer(remote:SeraFeedHead,baseline:SeraFeedHead):Boolean {
    if(remote.id==baseline.id)return false
    val a=runCatching{java.time.Instant.parse(remote.publishedAt)}.getOrNull()?:return false
    val b=runCatching{java.time.Instant.parse(baseline.publishedAt)}.getOrNull()?:return false
    return a>b||(a==b&&remote.id>baseline.id)
}
