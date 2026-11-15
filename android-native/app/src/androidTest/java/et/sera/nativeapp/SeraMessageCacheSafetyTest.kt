package et.sera.nativeapp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONArray
import org.json.JSONObject
class SeraMessageCacheSafetyTest {
 private val owner="00000000-0000-4000-8000-000000000031"
 private val thread="00000000-0000-4000-8000-000000000032"
 @Test fun clearedCacheRejectsLateNetworkWrite(){
  val cache=SeraMessageHistoryCache(InstrumentationRegistry.getInstrumentation().targetContext)
  try{
   val generation=cache.generation(owner)
   cache.clear(owner)
   cache.write(owner,thread,JSONArray().put(JSONObject().put("body","late")).toString(),generation)
   assertNull(cache.read(owner,thread))
  }finally{cache.clear(owner)}
 }
 @Test fun deltaKeepsRecentHistoryAndSanitizesUnsentRows(){
  val cache=SeraMessageHistoryCache(InstrumentationRegistry.getInstrumentation().targetContext)
  val first="00000000-0000-4000-8000-000000000041"
  val second="00000000-0000-4000-8000-000000000042"
  fun row(id:String,body:String,at:String)=JSONObject().put("id",id).put("body",body).put("created_at",at).put("unsent_at",JSONObject.NULL)
  try{
   cache.clear(owner)
   val generation=cache.generation(owner)
   cache.write(owner,thread,JSONArray().put(row(first,"first","2026-11-15T06:00:00Z")).toString(),generation)
   cache.writeDelta(owner,thread,JSONArray().put(row(second,"second","2026-11-15T06:01:00Z")).toString(),generation)
   val rows=JSONArray(cache.read(owner,thread))
   assertEquals(2,rows.length());assertEquals(second,rows.getJSONObject(0).getString("id"));assertEquals(first,rows.getJSONObject(1).getString("id"))
   cache.writeDelta(owner,thread,JSONArray().put(row(first,"secret","2026-11-15T06:00:00Z").put("unsent_at","2026-11-15T06:02:00Z").put("professional_message_reactions",JSONArray().put("private"))).toString(),generation)
   val unsent=JSONArray(cache.read(owner,thread)).getJSONObject(1)
   assertEquals("Message unsent",unsent.getString("body"));assertFalse(unsent.has("professional_message_reactions"))
   cache.clear(owner)
   cache.writeDelta(owner,thread,JSONArray().put(row(second,"late","2026-11-15T06:01:00Z")).toString(),generation)
   assertNull(cache.read(owner,thread))
  }finally{cache.clear(owner)}
 }
 @Test fun unsentContentIsRemovedFromCache(){
  val cache=SeraMessageHistoryCache(InstrumentationRegistry.getInstrumentation().targetContext)
  try{
   cache.write(owner,thread,JSONArray().put(JSONObject().put("body","removed").put("unsent_at","2026-11-14").put("professional_message_attachments",JSONArray().put("private"))).toString())
   val row=JSONArray(cache.read(owner,thread)).getJSONObject(0)
   assertEquals("Message unsent",row.getString("body"));assertFalse(row.has("professional_message_attachments"))
  }finally{cache.clear(owner)}
 }
}
