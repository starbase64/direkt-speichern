package de.ttn.update;
import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.content.pm.PackageManager;
public final class PushSetup extends Activity {
    public void onCreate(Bundle state) {
        super.onCreate(state);
        boolean german = "de".equals(getResources().getConfiguration().getLocales().get(0).getLanguage());
        setTitle(german ? "Push für App-Updates" : "App update notifications");
        Button close = new Button(this);
        close.setText(german ? "Schließen" : "Close");
        close.setOnClickListener(v -> finish());
        setContentView(close);
        if (state == null) ReleasePush.enable(this);
    }
    public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==ReleasePush.REQUEST_NOTICES && results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) ReleasePush.enable(this);
    }
}
