package et.sera.nativeapp

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.UUID

/** Generic private alert; actual event is revalidated through recipient RLS. */
internal object SeraRecruitmentPush{
    fun receive(context:Context,data:Map<String,String>){
        val owner=data["recipient_id"]?:return
        val event=data["message_id"]?:return
        if(!SeraMessageAlerts.validId(owner)||!SeraMessageAlerts.validId(event)||SeraPush.owner(context)!=owner||!SeraMessageAlerts.enabled(context,owner))return
        val access=runCatching{SessionStore(context).actionAccess(owner)}.getOrNull()?:return
        val row=runCatching{marketRequest(access,"professional_notifications?select=id,kind,read_at&recipient_id=eq."+UUID.fromString(owner)+"&id=eq."+UUID.fromString(event)+"&limit=1").optJSONObject(0)}.getOrNull()?:return
        if(row.optString("kind") !in recruitmentNotificationKinds||!row.isNull("read_at")||SeraPush.owner(context)!=owner)return
        SeraUnreadRefresh.changed()
        if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        val prefs=context.getSharedPreferences("sera_recruitment_push",Context.MODE_PRIVATE)
        val key="seen:"+owner+":"+event
        if(prefs.getBoolean(key,false))return
        SeraPush.channel(context)
        val intent=Intent(context,MainActivity::class.java).setData(Uri.parse("sera://recruitment/"+owner+"/"+event))
            .putExtra("sera_kind","recruitment").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi=PendingIntent.getActivity(context,event.hashCode(),intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val language=SeraLocalePreferences.current(context).substringBefore('-')
        val body=when(language){"am"->"አዲስ የሥራ መረጃ አለዎት። Sera ይክፈቱ።";"om"->"Odeeffannoo hojii haaraa qabda. Sera bani.";else->"You have a new career update. Open Sera to view it."}
        val n=NotificationCompat.Builder(context,SeraPush.CHANNEL).setSmallIcon(R.drawable.ic_sera_notification)
            .setContentTitle("Sera").setContentText(body).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true).setOnlyAlertOnce(true).setContentIntent(pi).build()
        if(SeraPush.owner(context)!=owner)return
        context.getSystemService(NotificationManager::class.java).notify("sera-recruitment:"+owner+":"+event,1,n)
        val editor=prefs.edit()
        if(prefs.all.size>=256)editor.clear()
        editor.putBoolean(key,true).apply()
    }
}
