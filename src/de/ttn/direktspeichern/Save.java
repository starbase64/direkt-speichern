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
    private Button close, open;
    private Uri savedUri;
    private boolean running;
    public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(1);
        panel.setBackgroundColor(0xff08121c);
        int pad = (int)(24 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        status = new TextView(this);
        status.setTextColor(0xfff1f7fc);
        panel.addView(status);
        close = new Button(this);
        close.setText(getString(R.string.close));
        close.setOnClickListener(v -> finish());
        LinearLayout actions = new LinearLayout(this);
        panel.addView(actions);
        actions.addView(close);
        open = new Button(this);
        open.setText(R.string.open);
        open.setVisibility(android.view.View.GONE);
        actions.addView(open);
        open.setOnClickListener(v -> openSaved());
        de.ttn.ui.AppInfo.header(this,panel,"https://github.com/starbase64/direkt-speichern",()->de.ttn.update.UpdateCatalog.check(this,"direkt-speichern","Direkt-speichern-",false));
        setContentView(panel);
        if (Intent.ACTION_MAIN.equals(getIntent().getAction())) {
            status.setText(getString(R.string.instructions));
            return;
        }
        if (state != null) {
            savedUri = state.getParcelable("savedUri");
            if (savedUri != null) open.setVisibility(android.view.View.VISIBLE);
            status.setText(state.getString("result",getString(R.string.interrupted)));
            return;
        }
        running = true;
        close.setEnabled(false);
        status.setText(getString(R.string.saving));
        new Thread(() -> {
            String message;
            android.util.Pair<Uri,String> dest = null;
            try {
                dest = save();
                message = getString(R.string.saved, dest.second);
            }
            catch (Exception e) { message = getString(R.string.failed, e instanceof SaveException ? e.getMessage() : getString(R.string.retry)); }
            final String result = message;
            final Uri completed = dest == null ? null : dest.first;
            runOnUiThread(() -> { savedUri=completed; if (completed!=null) open.setVisibility(android.view.View.VISIBLE); running=false; status.setText(result); close.setEnabled(true); });
        }).start();
    }
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putParcelable("savedUri",savedUri);
        if (!running) state.putString("result",status.getText().toString());
    }
    private void openSaved() {
        Intent view = new Intent(Intent.ACTION_VIEW);
        String type = getContentResolver().getType(savedUri);
        view.setDataAndType(savedUri, type == null ? "application/octet-stream" : type);
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        Intent chooser = Intent.createChooser(view, getString(R.string.open));
        chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, new ComponentName[]{
            getComponentName(), new ComponentName("de.ttn.direktspeichern", Save.class.getName())
        });
        try { startActivity(chooser); }
        catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.open_failed, Toast.LENGTH_LONG).show();
        }
    }
    private String name(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(c!=null && c.moveToFirst()) return c.getString(0);
        }
        return null;
    }
    private android.util.Pair<Uri,String> save() throws Exception {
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
    private android.util.Pair<Uri,String> write(InputStream in,String filename,String type,long expected) throws IOException {
        if(in==null) throw new SaveException(getString(R.string.read_failed));
        if(filename==null || filename.trim().isEmpty()) filename="Download";
        filename=filename.replaceAll("[/\\\\:\\p{Cntrl}]","_");
        ContentValues meta=new ContentValues();
        meta.put("_display_name",filename);
        if(type==null || "application/octet-stream".equalsIgnoreCase(type)) {
            int dot=filename.lastIndexOf('.');
            if(dot>=0) type=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                    filename.substring(dot+1).toLowerCase(java.util.Locale.ROOT));
        }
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
            return android.util.Pair.create(dest,actual==null?filename:actual);
        } finally {if(!done) resolver.delete(dest,null,null);}
    }
}
