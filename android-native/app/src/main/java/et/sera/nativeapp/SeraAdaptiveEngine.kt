package et.sera.nativeapp

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.view.Display
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

internal enum class SeraDeviceTier { ESSENTIAL, BALANCED, PERFORMANCE }
internal data class SeraDeviceSignals(
    val lowRam:Boolean=false,val heapMb:Int=192,val totalRamMb:Long=4096,
    val memoryPressure:Boolean=false,val batterySaver:Boolean=false,val thermal:Int=0,
    val lowStorage:Boolean=false,val refreshHz:Int=60,val batteryLow:Boolean=false
)
internal data class SeraAdaptivePreferences(val dataSaver:Boolean=false,val adaptiveMedia:Boolean=true,val reduceMotion:Boolean=false)
internal data class SeraAdaptivePolicy(
    val tier:SeraDeviceTier=SeraDeviceTier.BALANCED,val constrained:Boolean=false,
    val imageMemoryMb:Int=38,val textBudgetMb:Int=30,val imageBudgetMb:Int=100,
    val decodeMaxPx:Int=1200,val prefetchDistance:Int=2,val secondaryMultiplier:Int=1,
    val reduceMotion:Boolean=false,val dataSaver:Boolean=false,val adaptiveMedia:Boolean=true
)
internal fun seraAdaptivePolicy(s:SeraDeviceSignals,p:SeraAdaptivePreferences):SeraAdaptivePolicy {
    val tier=when{
        s.lowRam||s.heapMb<128||s.totalRamMb in 1L..3072L->SeraDeviceTier.ESSENTIAL
        s.heapMb>=256&&s.totalRamMb>=6144->SeraDeviceTier.PERFORMANCE
        else->SeraDeviceTier.BALANCED
    }
    val constrained=s.memoryPressure||s.batterySaver||s.thermal>=3||s.lowStorage||s.batteryLow
    val effective=if(constrained)SeraDeviceTier.ESSENTIAL else tier
    val budget=when(effective){SeraDeviceTier.ESSENTIAL->24;SeraDeviceTier.BALANCED->48;SeraDeviceTier.PERFORMANCE->80}
    return SeraAdaptivePolicy(tier,constrained,minOf(budget,(s.heapMb/5).coerceAtLeast(8)),
        when(effective){SeraDeviceTier.ESSENTIAL->15;SeraDeviceTier.BALANCED->30;SeraDeviceTier.PERFORMANCE->50},
        when(effective){SeraDeviceTier.ESSENTIAL->30;SeraDeviceTier.BALANCED->100;SeraDeviceTier.PERFORMANCE->200},
        if(p.dataSaver)480 else if(p.adaptiveMedia)when(effective){SeraDeviceTier.ESSENTIAL->800;SeraDeviceTier.BALANCED->1200;SeraDeviceTier.PERFORMANCE->1600} else if(constrained)800 else 1600,
        when(effective){SeraDeviceTier.ESSENTIAL->0;SeraDeviceTier.BALANCED->2;SeraDeviceTier.PERFORMANCE->3},
        if(constrained||p.dataSaver)2 else 1,
        p.reduceMotion||constrained||tier==SeraDeviceTier.ESSENTIAL,p.dataSaver,p.adaptiveMedia)
}
internal fun seraDecodeBounds(w:Int,h:Int,cap:Int):Pair<Int,Int>{
    val width=w.coerceAtLeast(1);val height=h.coerceAtLeast(1);val factor=minOf(1.0,cap.coerceAtLeast(1).toDouble()/maxOf(width,height))
    return (width*factor).toInt().coerceAtLeast(1) to (height*factor).toInt().coerceAtLeast(1)
}
/** No identifying device data. Android estimates are scheduling hints, not benchmarks. */
internal fun seraReadDeviceSignals(context:Context):SeraDeviceSignals{
    val am=context.getSystemService(ActivityManager::class.java)
    val pm=context.getSystemService(PowerManager::class.java)
    val info=ActivityManager.MemoryInfo().also{am.getMemoryInfo(it)}
    val battery=runCatching{context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}.getOrDefault(-1)
    val hz=runCatching{context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.toInt()?:60}.getOrDefault(60)
    return SeraDeviceSignals(am.isLowRamDevice,am.memoryClass,info.totalMem/1048576L,info.lowMemory,
        pm.isPowerSaveMode,if(Build.VERSION.SDK_INT>=29)pm.currentThermalStatus else 0,
        runCatching{StatFs(context.filesDir.absolutePath).availableBytes<256L*1048576L}.getOrDefault(false),hz,battery in 0..15)
}
internal object SeraAdaptiveRuntime{
    private val signals=MutableStateFlow(SeraDeviceSignals())
    val preferences=MutableStateFlow(SeraAdaptivePreferences())
    val policy=MutableStateFlow(SeraAdaptivePolicy())
    @Volatile private var initialized=false
    @Synchronized fun initialize(context:Context){
        if(initialized)return
        val prefs=context.getSharedPreferences("sera_adaptive_preferences",Context.MODE_PRIVATE)
        preferences.value=SeraAdaptivePreferences(prefs.getBoolean("data_saver",false),prefs.getBoolean("adaptive_media",true),prefs.getBoolean("reduce_motion",false))
        signals.value=runCatching{seraReadDeviceSignals(context)}.getOrDefault(SeraDeviceSignals())
        policy.value=seraAdaptivePolicy(signals.value,preferences.value)
        initialized=true
    }
    @Synchronized fun sample(value:SeraDeviceSignals){
        signals.value=value;policy.value=seraAdaptivePolicy(value,preferences.value)
    }
    @Synchronized fun pressure(){sample(signals.value.copy(memoryPressure=true))}
    @Synchronized fun update(context:Context,value:SeraAdaptivePreferences){
        initialize(context)
        preferences.value=value;policy.value=seraAdaptivePolicy(signals.value,value)
        context.getSharedPreferences("sera_adaptive_preferences",Context.MODE_PRIVATE).edit()
            .putBoolean("data_saver",value.dataSaver).putBoolean("adaptive_media",value.adaptiveMedia).putBoolean("reduce_motion",value.reduceMotion).apply()
    }
}
internal val LocalSeraAdaptive=staticCompositionLocalOf{SeraAdaptivePolicy()}
@Composable internal fun rememberSeraAdaptive(context:Context):SeraAdaptivePolicy{
    val app=context.applicationContext
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val policy by SeraAdaptiveRuntime.policy.collectAsState()
    LaunchedEffect(app,lifecycle){
        withContext(Dispatchers.IO){SeraAdaptiveRuntime.initialize(app);runCatching{SeraCacheMaintenance.schedule(app)}}
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            while(true){
                val sample=withContext(Dispatchers.IO){runCatching{seraReadDeviceSignals(app)}.getOrNull()}
                if(sample!=null)SeraAdaptiveRuntime.sample(sample)
                delay(30000L)
            }
        }
    }
    return policy
}
