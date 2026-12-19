package de.ttn.update;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.Scanner;
import org.json.JSONArray;
import org.json.JSONObject;

/** Find the newest numbered APK in an app-specific GitHub catalog. */
public final class UpdateCatalog {
    private static int compare(String a,String b) {
        String[] x=a.split("\\."),y=b.split("\\.");
        for(int i=0;i<Math.max(x.length,y.length);i++){
            int diff=Integer.compare(i<x.length?Integer.parseInt(x[i]):0,i<y.length?Integer.parseInt(y[i]):0);
            if(diff!=0)return diff;
        }
        return 0;
    }
    public static void check(Activity activity, String repo, String prefix, boolean directory) {
        boolean german="de".equals(Locale.getDefault().getLanguage());
        new Thread(()->{
            HttpURLConnection conn=null;
            try {
                String endpoint="https://api.github.com/repos/starbase64/"+repo+(directory?"/contents/downloads":"/releases?per_page=100");
                conn=(HttpURLConnection)new URL(endpoint).openConnection();
                conn.setConnectTimeout(8000);conn.setReadTimeout(8000);
                String installed=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0).versionName;
                String best=installed,url=null; boolean found=false;
                try(Scanner input=new Scanner(conn.getInputStream(),"UTF-8").useDelimiter("\\A")){
                    JSONArray entries=new JSONArray(input.next());
                    for(int i=0;i<entries.length();i++){
                        JSONObject entry=entries.getJSONObject(i);
                        if(entry.optBoolean("draft")||entry.optBoolean("prerelease"))continue;
                        JSONArray files=directory?new JSONArray().put(entry):entry.getJSONArray("assets");
                        for(int j=0;j<files.length();j++){
                            JSONObject file=files.getJSONObject(j);
                            String name=file.getString("name");
                            if(!name.startsWith(prefix)||!name.endsWith(".apk"))continue;
                            String v=name.substring(prefix.length(),name.length()-4);
                            if(!v.matches("[0-9]{1,6}(\\.[0-9]{1,6}){1,2}"))continue;
                            found=true;
                            if(compare(v,best)>0){
                                best=v;url=directory?"https://github.com/starbase64/"+repo+"/raw/refs/heads/main/downloads/"+name:file.getString("browser_download_url");
                            }
                        }
                    }
                }
                if(!found)throw new java.io.IOException();
                final String target=url, version=best;
                activity.runOnUiThread(()->{
                    if(activity.isFinishing()||activity.isDestroyed())return;
                    if(target==null)Toast.makeText(activity,german?"Version ist aktuell.":"Version is up to date.",0).show();
                    else new AlertDialog.Builder(activity).setTitle(german?"Update verfügbar":"Update available")
                        .setMessage(installed+" → "+version).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(german?"Herunterladen":"Download",(dialog,which)->UpdateInstall.open(activity,target,version,0)).show();
                });
            }catch(Exception e){activity.runOnUiThread(()->{if(!activity.isDestroyed())Toast.makeText(activity,german?"Updateprüfung fehlgeschlagen.":"Update check failed.",1).show();});}
            finally{if(conn!=null)conn.disconnect();}
        },"ttn-update-catalog").start();
    }
}
