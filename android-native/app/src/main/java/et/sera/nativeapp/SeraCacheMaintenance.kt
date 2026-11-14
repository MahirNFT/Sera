package et.sera.nativeapp
import android.content.Context
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Reconstructable encrypted previews only. No network, no account/session mutation. */
class SeraCacheMaintenance(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        try { SeraAdaptiveRuntime.initialize(applicationContext);SeraLocalCache.get(applicationContext).maintain();Result.success() }
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){Result.retry()}
    }
    companion object{
        fun schedule(context:Context){
            val constraints=Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build()
            val work=PeriodicWorkRequestBuilder<SeraCacheMaintenance>(24,TimeUnit.HOURS).setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("sera-cache-maintenance",ExistingPeriodicWorkPolicy.KEEP,work)
        }
    }
}
