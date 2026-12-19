package de.ttn.update;

import android.app.*;
import android.content.*;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;
import java.io.File;
import java.util.UUID;

/** Foreground handoff from an explicitly selected GitHub release to Android's installer. */
public class UpdateInstall extends Activity {
    private static final int SETTINGS=1, INSTALL=2;
    private String download;
    private SharedPreferences prefs;
    private DownloadManager downloads;
    private TextView status;
    private Button action;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private String version;
    private int code;
    private long id,originalUpdate;
    private boolean foreground,busy,waiting,pausedForUser;

    public static void open(Activity activity,String url,String version,int code){
        activity.startActivity(new Intent(activity,UpdateInstall.class).putExtra("url",url).putExtra("version",version).putExtra("code",code));
    }
    private String tr(String de,String en){return "de".equals(java.util.Locale.getDefault().getLanguage())?de:en;}
    private long installedTime(){
        try{return getPackageManager().getPackageInfo(getPackageName(),0).lastUpdateTime;}
        catch(PackageManager.NameNotFoundException e){return 0;}
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        version=getIntent().getStringExtra("version");code=getIntent().getIntExtra("code",0);download=getIntent().getStringExtra("url");
        if(version==null||!version.matches("[0-9]+(\\.[0-9]+){1,2}")||download==null||!download.startsWith("https://github.com/starbase64/")){finish();return;}
        prefs=getSharedPreferences("update-install",0);
        downloads=getSystemService(DownloadManager.class);
        originalUpdate=state!=null?state.getLong("original"):installedTime();
        if(installedTime()>originalUpdate){openApp();return;}
        if(state!=null){waiting=state.getBoolean("waiting");pausedForUser=state.getBoolean("paused");}
        LinearLayout box=new LinearLayout(this);box.setBackgroundColor(0xff08121c);box.setOrientation(1);box.setGravity(Gravity.CENTER);
        int pad=Math.round(getResources().getDisplayMetrics().density*24);box.setPadding(pad,pad,pad,pad);
        TextView title=new TextView(this);title.setText(getApplicationInfo().loadLabel(getPackageManager())+" "+version);title.setTextColor(0xfff1f7fc);title.setTextSize(24);box.addView(title);
        status=new TextView(this);status.setTextColor(0xff9eb3c6);status.setPadding(0,pad,0,pad);box.addView(status);
        action=new Button(this);action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff19423f));action.setTextColor(0xff57e7c7);box.addView(action);setContentView(box);
        action.setVisibility(android.view.View.GONE);
        if(code==prefs.getInt("code",0)&&version.equals(prefs.getString("version","")))id=prefs.getLong("id",0);
        if(id==0)enqueue();
        else if(pausedForUser)retry(tr("Installation noch offen.","Installation pending."),false);
    }
    private void enqueue(){
        try{
            long old=prefs.getLong("id",0);if(old>0)downloads.remove(old);
            String filename=getPackageName()+"-"+version+".apk";
            String path="updates/"+UUID.randomUUID()+".apk";
            DownloadManager.Request request=new DownloadManager.Request(Uri.parse(download))
                .setTitle(filename).setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(this,null,path);
            id=downloads.enqueue(request);
            prefs.edit().putLong("id",id).putInt("code",code).putString("version",version).putString("path",path).apply();
            pausedForUser=false;action.setVisibility(android.view.View.GONE);
            status.setText(tr("Download gestartet …","Download started …"));
        }catch(RuntimeException e){retry(tr("Download konnte nicht gestartet werden. Prüfe den Android-Downloadmanager.","Download could not start. Check Android Download Manager."),true);}
    }
    private void retry(String message,boolean redownload){
        pausedForUser=true;status.setText(message);
        action.setText(redownload?tr("Erneut herunterladen","Download again"):tr("Installation fortsetzen","Continue installation"));
        action.setVisibility(android.view.View.VISIBLE);
        action.setOnClickListener(v->{pausedForUser=false;action.setVisibility(android.view.View.GONE);if(redownload)enqueue();poll.run();});
    }
    private final Runnable poll=new Runnable(){public void run(){
        if(!foreground||waiting||busy||pausedForUser||id==0)return;
        try(Cursor c=downloads.query(new DownloadManager.Query().setFilterById(id))){
            if(c==null||!c.moveToFirst()){retry(tr("Download fehlt.","Download missing."),true);return;}
            int state=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if(state==DownloadManager.STATUS_FAILED){retry(tr("Download fehlgeschlagen.","Download failed."),true);return;}
            if(state==DownloadManager.STATUS_SUCCESSFUL){install();return;}
            long total=c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
            long done=c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
            status.setText((state==DownloadManager.STATUS_PAUSED?tr("Download pausiert","Download paused"):tr("APK wird geladen","Downloading APK"))+(total>0?" · "+(done*100/total)+" %":" …"));
            timer.postDelayed(this,500);
        }catch(RuntimeException e){retry(tr("Download nicht verfügbar.","Download unavailable."),true);}
    }};
    private void install(){
        if(!getPackageManager().canRequestPackageInstalls()){
            waiting=true;status.setText(tr("Erlaube Android einmalig die Installation von Updates aus dieser App.","Allow Android to install updates from this app."));
            try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())),SETTINGS);}
            catch(ActivityNotFoundException e){waiting=false;retry(tr("Bitte „Unbekannte Apps installieren“ für diese App in den Einstellungen erlauben.","Allow Install unknown apps for this app in Settings."),false);}
            return;
        }
        busy=true;status.setText(tr("APK wird geprüft …","Checking APK …"));
        new Thread(()->{
            boolean matches=false;
            try{
                File apk=new File(getExternalFilesDir(null),prefs.getString("path",""));
                PackageInfo info=getPackageManager().getPackageArchiveInfo(apk.getPath(),0);
                matches=info!=null&&getPackageName().equals(info.packageName)&&info.versionCode>getPackageManager().getPackageInfo(getPackageName(),0).versionCode&&(code==0||info.versionCode==code);
            }catch(Exception ignored){}
            final boolean valid=matches;
            runOnUiThread(()->{
                busy=false;if(!foreground||isFinishing()||isDestroyed())return;
                if(!valid){retry(tr("Die APK passt nicht zur gewählten Version.","APK does not match the selected release."),true);return;}
                Uri uri=downloads.getUriForDownloadedFile(id);
                if(uri==null){retry(tr("APK nicht verfügbar.","APK unavailable."),true);return;}
                Intent installer=new Intent(Intent.ACTION_INSTALL_PACKAGE).setData(uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra(Intent.EXTRA_RETURN_RESULT,true);
                installer.setClipData(ClipData.newRawUri("APK",uri));
                waiting=true;status.setText(tr("Bestätige die Installation im Android-Dialog.","Confirm the installation in Android."));
                prefs.edit().putLong("launchTime",System.currentTimeMillis()).apply();
                try{startActivityForResult(installer,INSTALL);}
                catch(RuntimeException e){waiting=false;prefs.edit().remove("launchTime").apply();retry(tr("Android konnte die Installation nicht öffnen.","Android could not open the installer."),false);}
            });
        },"check-update-apk").start();
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(status==null)return;
        waiting=false;
        if(request==INSTALL){
            if(result==RESULT_OK||installedTime()>originalUpdate){openApp();return;}
            prefs.edit().remove("launchTime").apply();retry(tr("Installation abgebrochen oder von Android abgelehnt.","Installation cancelled or declined by Android."),false);
        }else if(request==SETTINGS&&!getPackageManager().canRequestPackageInstalls())
            retry(tr("Installationsfreigabe fehlt.","Installation permission is missing."),false);
    }
    protected void onResume(){super.onResume();foreground=true;if(status!=null){if(installedTime()>originalUpdate)openApp();else poll.run();}}
    protected void onPause(){foreground=false;timer.removeCallbacks(poll);super.onPause();}
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putLong("original",originalUpdate);b.putBoolean("waiting",waiting);b.putBoolean("paused",pausedForUser);}
    private void openApp(){
        Intent launch=getPackageManager().getLaunchIntentForPackage(getPackageName());
        if(launch!=null)startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
