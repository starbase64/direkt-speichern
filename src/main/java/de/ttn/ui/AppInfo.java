package de.ttn.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.Window;
import android.widget.*;
import java.util.Locale;

public final class AppInfo {
    private static int dp(Activity a,int value){return Math.round(value*a.getResources().getDisplayMetrics().density);}
    private static boolean german(Activity a){return "de".equals(a.getResources().getConfiguration().getLocales().get(0).getLanguage());}
    public static Button icon(Activity a,Runnable open){
        Button b=new Button(a);b.setText("ⓘ");b.setTextSize(22);b.setTextColor(0xff57e7c7);
        b.setContentDescription(german(a)?"App-Info":"App info");b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);
        b.setBackgroundColor(0xff101f2c);b.setOnClickListener(v->open.run());return b;
    }
    public static void header(Activity a,LinearLayout column,String url,Runnable update){
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.END);row.setBackgroundColor(0xff101f2c);
        row.addView(icon(a,()->show(a,url,update)),dp(a,48),dp(a,48));column.addView(row,0,new LinearLayout.LayoutParams(-1,-2));
    }
    private static Button action(Activity a,LinearLayout box,String title,Runnable run){
        Button b=new Button(a);b.setAllCaps(false);b.setText(title);b.setTextColor(0xff57e7c7);
        b.setBackgroundTintList(ColorStateList.valueOf(0xff19423f));box.addView(b,-1,-2);b.setOnClickListener(v->run.run());return b;
    }
    public static void show(Activity a,String url,Runnable update){
        Dialog dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);int pad=dp(a,20);box.setPadding(pad,pad,pad,pad);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xff112130);bg.setStroke(dp(a,1),0xff253848);bg.setCornerRadius(dp(a,19));box.setBackground(bg);
        TextView title=new TextView(a);title.setText(a.getApplicationInfo().loadLabel(a.getPackageManager()));title.setTextSize(22);title.setTextColor(0xfff1f7fc);box.addView(title);
        TextView version=new TextView(a);try{version.setText("Version "+a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName);}catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
        version.setTextColor(0xffbbcedf);version.setPadding(0,0,0,pad);box.addView(version);
        action(a,box,german(a)?"Auf Updates prüfen":"Check for updates",()->{dialog.dismiss();update.run();});
        action(a,box,german(a)?"Push für App-Updates":"App update notifications",()->a.startActivity(new Intent(a,de.ttn.update.PushSetup.class)));
        action(a,box,german(a)?"GitHub-Projekt":"GitHub project",()->{
            try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(android.content.ActivityNotFoundException e){Toast.makeText(a,german(a)?"Kein Browser verfügbar":"No browser available",1).show();}
        });
        action(a,box,german(a)?"Schließen":"Close",dialog::dismiss);
        ScrollView scroll=new ScrollView(a);scroll.addView(box);dialog.setContentView(scroll);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));dialog.show();
        dialog.getWindow().setLayout(Math.min(dp(a,440),a.getResources().getDisplayMetrics().widthPixels-dp(a,32)),-2);
    }
}
