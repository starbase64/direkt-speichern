package de.ttn.direktspeichern;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.webkit.URLUtil;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.regex.*;

public class Save extends Activity {
    private static class SaveException extends IOException {
        SaveException(String message) { super(message); }
    }
    private TextView status;
    private Button close;
    private boolean running;
    public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(1);
        int pad = (int)(24 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        status = new TextView(this);
        panel.addView(status);
        close = new Button(this);
        close.setText(getString(R.string.close));
        close.setOnClickListener(v -> finish());
        panel.addView(close);
        setContentView(panel);
        if (Intent.ACTION_MAIN.equals(getIntent().getAction())) {
            status.setText(getString(R.string.instructions));
            return;
        }
        if (state != null) {
            status.setText(state.getString("result",getString(R.string.interrupted)));
            return;
        }
        running = true;
        close.setEnabled(false);
        status.setText(getString(R.string.saving));
        new Thread(() -> {
            String message;
            try { message = getString(R.string.saved, save()); }
            catch (Exception e) { message = getString(R.string.failed, e instanceof SaveException ? e.getMessage() : getString(R.string.retry)); }
            final String result = message;
            runOnUiThread(() -> { running=false; status.setText(result); close.setEnabled(true); });
        }).start();
    }
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (!running) state.putString("result",status.getText().toString());
    }
    private String name(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(c!=null && c.moveToFirst()) return c.getString(0);
        }
        return null;
    }
    private String save() throws Exception {
        Intent i=getIntent();
        Uri uri=i.getData();
        if(Intent.ACTION_SEND.equals(i.getAction())) {
            uri=i.getParcelableExtra(Intent.EXTRA_STREAM);
            if(uri==null && i.getClipData()!=null && i.getClipData().getItemCount()>0) uri=i.getClipData().getItemAt(0).getUri();
            if(uri==null) {
                Matcher match=Pattern.compile("https?://[^\\s<>]+",Pattern.CASE_INSENSITIVE).matcher(String.valueOf(i.getCharSequenceExtra(Intent.EXTRA_TEXT)));
                if(match.find()) uri=Uri.parse(match.group());
            }
        }
        if(uri==null) throw new SaveException(getString(R.string.missing));
        if("content".equals(uri.getScheme())) {
            try(InputStream in=getContentResolver().openInputStream(uri)) {
                return write(in,name(uri),getContentResolver().getType(uri),-1);
            }
        }
        URL url=new URL(uri.toString());
        for(int hops=0;hops<10;hops++) {
            if(!url.getProtocol().matches("https?")) throw new SaveException(getString(R.string.invalid_link));
            HttpURLConnection conn=(HttpURLConnection)url.openConnection();
            try {
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(60000);
                conn.setRequestProperty("Accept-Encoding","identity");
                int code=conn.getResponseCode();
                if(code==301 || code==302 || code==303 || code==307 || code==308) {
                    url=new URL(url,conn.getHeaderField("Location")); continue;
                }
                if(code!=200) throw new SaveException(getString(R.string.http_error, code));
                String type=conn.getContentType();
                if(type!=null) type=type.split(";")[0].trim();
                String disposition=conn.getHeaderField("Content-Disposition");
                if("text/html".equalsIgnoreCase(type) && (disposition==null || !disposition.toLowerCase(java.util.Locale.ROOT).startsWith("attachment")))
                    throw new SaveException(getString(R.string.webpage));
                String filename=URLUtil.guessFileName(url.toString(),disposition,type);
                try(InputStream in=conn.getInputStream()) {
                    return write(in,filename,type,conn.getContentLengthLong());
                }
            } finally { conn.disconnect(); }
        }
        throw new SaveException(getString(R.string.redirects));
    }
    private String write(InputStream in,String filename,String type,long expected) throws IOException {
        if(in==null) throw new SaveException(getString(R.string.read_failed));
        if(filename==null || filename.trim().isEmpty()) filename="Download";
        filename=filename.replaceAll("[/\\\\:\\p{Cntrl}]","_");
        ContentValues meta=new ContentValues();
        meta.put("_display_name",filename);
        meta.put("mime_type",type==null?"application/octet-stream":type);
        meta.put("relative_path",Environment.DIRECTORY_DOWNLOADS+"/");
        meta.put("is_pending",1);
        ContentResolver resolver=getContentResolver();
        Uri dest=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,meta);
        if(dest==null) throw new SaveException(getString(R.string.unavailable));
        boolean done=false;
        try {
            long count=0;
            try(OutputStream out=resolver.openOutputStream(dest)) {
                if(out==null) throw new SaveException(getString(R.string.write_failed));
                byte[] buf=new byte[65536]; int n;
                while((n=in.read(buf))!=-1) {out.write(buf,0,n); count+=n;}
            }
            if(expected>=0 && expected!=count) throw new SaveException(getString(R.string.incomplete));
            String actual=name(dest);
            meta.clear(); meta.put("is_pending",0);
            if(resolver.update(dest,meta,null,null)!=1) throw new SaveException(getString(R.string.publish_failed));
            done=true;
            return actual==null?filename:actual;
        } finally {if(!done) resolver.delete(dest,null,null);}
    }
}
