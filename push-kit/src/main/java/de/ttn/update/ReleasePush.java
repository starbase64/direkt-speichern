package de.ttn.update;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Locale;

public final class ReleasePush extends FirebaseMessagingService {
    public static final int REQUEST_NOTICES=4812;
    private static final String CHANNEL="ttn_app_updates";
    private static boolean de(){return "de".equals(Locale.getDefault().getLanguage());}
    public static void enable(Activity activity){
        if(Build.VERSION.SDK_INT>=33 && activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED){
            activity.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},REQUEST_NOTICES);
            return;
        }
        if(FirebaseApp.initializeApp(activity)==null){
            feedback(activity,"Push ist für diesen Build noch nicht eingerichtet.","Push is not configured for this build.");
            return;
        }
        FirebaseMessaging messaging=FirebaseMessaging.getInstance();
        messaging.setAutoInitEnabled(true);
        messaging.subscribeToTopic("updates-"+activity.getPackageName()).addOnCompleteListener(result->{
            if(!result.isSuccessful()){feedback(activity,"Anmeldung fehlgeschlagen.","Subscription failed.");return;}
            messaging.getToken().addOnSuccessListener(token->{
                if(activity.isDestroyed()||activity.isFinishing())return;
                new AlertDialog.Builder(activity)
                    .setTitle(de()?"Update-Hinweise aktiviert":"Update notifications enabled")
                    .setMessage(de()?"Für eine Testnachricht an dieses Gerät kannst du den Firebase-Gerätetoken kopieren.":"Copy the Firebase device token to send a test notification to this device.")
                    .setNegativeButton(android.R.string.ok,null)
                    .setPositiveButton(de()?"Test-Token kopieren":"Copy test token",(d,w)->{
                        android.content.ClipboardManager clipboard=activity.getSystemService(android.content.ClipboardManager.class);
                        clipboard.setPrimaryClip(ClipData.newPlainText("FCM",token));
                    }).show();
            }).addOnFailureListener(error->feedback(activity,"Gerätetoken nicht verfügbar.","Device token unavailable."));
        });
    }
    private static void feedback(Activity activity,String german,String english){
        if(!activity.isDestroyed())android.widget.Toast.makeText(activity,de()?german:english,1).show();
    }
    @Override public void onMessageReceived(RemoteMessage message){
        String app=getPackageName();
        if(!("/topics/updates-"+app).equals(message.getFrom()))return;
        try{
            int target=Integer.parseInt(message.getData().get("versionCode"));
            if(target<=getPackageManager().getPackageInfo(app,0).versionCode)return;
            String version=message.getData().get("version");
            if(version==null||!version.matches("[0-9]{1,6}(\\.[0-9]{1,6}){1,2}"))return;
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)return;
            NotificationManager nm=getSystemService(NotificationManager.class);
            if(!nm.areNotificationsEnabled())return;
            if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel(CHANNEL,de()?"App-Updates":"App updates",NotificationManager.IMPORTANCE_DEFAULT));
            Intent open=getPackageManager().getLaunchIntentForPackage(app);
            if(open==null)return;
            
            Notification.Builder note=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
            nm.notify(4812,note.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(getApplicationInfo().loadLabel(getPackageManager())+" "+version)
                .setContentText(de()?"Update verfügbar. App öffnen.":"Update available. Tap to open.")
                .setContentIntent(PendingIntent.getActivity(this,4812,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true).build());
        }catch(NumberFormatException|PackageManager.NameNotFoundException ignored){}
    }
}
