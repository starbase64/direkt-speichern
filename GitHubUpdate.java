package com.stepanic.mobilephoneproxy;
import android.app.*;
import android.content.*;
import android.net.*;
import java.net.*;
import java.io.*;
import java.util.*;
import org.json.JSONObject;

public final class GitHubUpdate {
    private static final String BASE="https://github.com/starbase64/direkt-speichern/releases/download/";
    public static void check(Activity activity) {
        final SharedPreferences prefs=activity.getSharedPreferences("github-updates",0);
        long age=System.currentTimeMillis()-prefs.getLong("checked",0);
        if(age>=0 && age<6*3600000L)return;
        new Thread(()->{
            HttpURLConnection conn=null;
            try {
                URL url=new URL("https://raw.githubusercontent.com/starbase64/direkt-speichern/mobilfunk-proxy/update.json");
                // Use cellular for the check even while connected to a printer hotspot.
                ConnectivityManager cm=(ConnectivityManager)activity.getSystemService(Context.CONNECTIVITY_SERVICE);
                for(Network net:cm.getAllNetworks()){
                    NetworkCapabilities caps=cm.getNetworkCapabilities(net);
                    if(caps!=null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)){
                        conn=(HttpURLConnection)net.openConnection(url);
                        break;
                    }
                }
                if(conn==null)return;
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setInstanceFollowRedirects(false);
                if(conn.getResponseCode()!=200)return;
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                try(InputStream in=conn.getInputStream()){
                    byte[] buf=new byte[1024]; int n;
                    while((n=in.read(buf))!=-1){if(data.size()+n>8192)return;data.write(buf,0,n);}
                }
                JSONObject release=new JSONObject(data.toString("UTF-8"));
                int code=release.getInt("versionCode");
                String version=release.getString("version");
                if(!version.matches("[0-9]+([.][0-9]+){1,2}"))return;
                if(code<=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0).getLongVersionCode()){
                    prefs.edit().putLong("checked",System.currentTimeMillis()).apply();return;
                }
                activity.runOnUiThread(()->{
                    if(activity.isDestroyed()||activity.isFinishing())return;
                    boolean de="de".equals(Locale.getDefault().getLanguage());
                    new AlertDialog.Builder(activity).setTitle(de?"Update verfügbar":"Update available")
                        .setMessage("Mobile Phone Proxy "+version)
                        .setNegativeButton(de?"Später":"Later",null)
                        .setPositiveButton(de?"Herunterladen":"Download",(dialog,which)->{
                            try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(BASE+"proxy-v"+version+"/Mobile-Phone-Proxy-"+version+".apk")));}
                            catch(ActivityNotFoundException e){android.widget.Toast.makeText(activity,de?"Kein Browser verfügbar":"No browser available",1).show();}
                        }).show();
                    prefs.edit().putLong("checked",System.currentTimeMillis()).apply();
                });
            }catch(Exception ignored){/* A failed update lookup must not interrupt the proxy. */}
            finally{if(conn!=null)conn.disconnect();}
        },"proxy-update-check").start();
    }
}
