package de.ttn.drucken;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.*;
import android.print.*;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.webkit.*;
import android.widget.*;
import androidx.print.PrintHelper;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;

public class PrintFile extends Activity {
    private WebView preview;
    private LinearLayout panel;
    private String label;
    private String tr(String de,String en) {
        return "de".equals(getResources().getConfiguration().getLocales().get(0).getLanguage()) ? de : en;
    }
    public void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle(getString(R.string.app_name)+" · "+BuildConfig.VERSION_NAME);
        panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(32,32,32,32);
        setContentView(panel);
        panel.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(32+insets.getSystemWindowInsetLeft(),32+insets.getSystemWindowInsetTop(),
                32+insets.getSystemWindowInsetRight(),32+insets.getSystemWindowInsetBottom());
            return insets;
        });
        Uri uri=getIntent().getData();
        if(uri!=null && "content".equals(uri.getScheme())) prepare(uri);
        else pickerScreen(tr("Datei zum Drucken auswählen.","Choose a file to print."));
    }
    void pickerScreen(String message){
        panel.removeAllViews();
        TextView info=new TextView(this);
        info.setText(message);
        panel.addView(info);
        Button pick=new Button(this);
        pick.setText(tr("Datei auswählen","Choose file"));
        panel.addView(pick);
        Button services=new Button(this);
        services.setText(tr("Druckdienste verwalten","Manage print services"));
        panel.addView(services);
        Button updates=new Button(this);
        updates.setText(tr("Auf Updates prüfen","Check for updates"));
        panel.addView(updates);
        Button queue=new Button(this);
        queue.setText(tr("TTN-Aufträge abbrechen","Cancel TTN jobs"));
        panel.addView(queue);
        Button spooler=new Button(this);
        spooler.setText(tr("System-Spooler zurücksetzen …","Reset system print spooler …"));
        panel.addView(spooler);
        spooler.setOnClickListener(v->{
            try{
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:com.android.printspooler")));
            }catch(ActivityNotFoundException e){
                Toast.makeText(this,tr("Unter Apps den Druck-Spooler auswählen.","Select Print Spooler under Apps."),Toast.LENGTH_LONG).show();
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_SETTINGS));
            }
        });
        queue.setOnClickListener(v->manageQueue());
        updates.setOnClickListener(v->checkUpdates(updates));
        services.setOnClickListener(v->startActivity(new Intent(android.provider.Settings.ACTION_PRINT_SETTINGS)));
        pick.setOnClickListener(v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1));
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==1 && result==RESULT_OK && data!=null && data.getData()!=null) prepare(data.getData());
    }
    private void manageQueue(){
        java.util.Map<PrintJobId,Runnable> pending=new java.util.LinkedHashMap<>();
        PrintManager manager=getSystemService(PrintManager.class);
        if(manager!=null)for(android.print.PrintJob job:manager.getPrintJobs()){
            if(job.isQueued()||job.isStarted()||job.isBlocked()||job.isFailed())
                pending.put(job.getId(),job::cancel);
        }
        WifiPrintService.collectPending(pending);
        AlertDialog.Builder dialog=new AlertDialog.Builder(this)
            .setTitle(tr("Druck-Spooler leeren","Clear print queue"))
            .setMessage(tr("Erreichbare TTN-Aufträge: ","Accessible TTN jobs: ")+pending.size()
              +tr("\nWeitere Aufträge findest du in der Android-Druckverwaltung.","\nFind other jobs in Android print settings."))
            .setNeutralButton(tr("Android-Druckverwaltung öffnen","Open Android print settings"),(d,n)->
                startActivity(new Intent(android.provider.Settings.ACTION_PRINT_SETTINGS)))
            .setNegativeButton(tr("Schließen","Close"),null);
        if(!pending.isEmpty())dialog.setPositiveButton(tr("Aufträge abbrechen","Cancel jobs"),(d,n)->{
            int requested=0;
            for(Runnable cancel:pending.values()){
                try{cancel.run();requested++;}catch(RuntimeException e){android.util.Log.w("TTNPrint","Cancel request failed",e);}
            }
            Toast.makeText(this,tr("Abbruch angefordert: ","Cancellation requested: ")+requested,Toast.LENGTH_LONG).show();
        });
        dialog.show();
    }
    private void checkUpdates(Button button){
        button.setEnabled(false);
        new Thread(()->{
            java.net.HttpURLConnection c=null;
            try{
                c=(java.net.HttpURLConnection)new java.net.URL("https://raw.githubusercontent.com/starbase64/direkt-speichern/ttn-drucken/update.json").openConnection();
                c.setConnectTimeout(7000);c.setReadTimeout(7000);c.setUseCaches(false);
                if(c.getResponseCode()!=200)throw new IOException();
                String raw;
                try(java.util.Scanner sc=new java.util.Scanner(c.getInputStream(),"UTF-8")){raw=sc.useDelimiter("\\\\A").next();}
                org.json.JSONObject data=new org.json.JSONObject(raw);
                int code=data.getInt("versionCode");String ver=data.getString("version");
                if(!ver.matches("[0-9]+([.][0-9]+){1,2}"))throw new IOException();
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    button.setEnabled(true);
                    AlertDialog.Builder dialog=new AlertDialog.Builder(this);
                    if(code>BuildConfig.VERSION_CODE){
                        dialog.setMessage(tr("Neue Version: ","New version: ")+ver)
                            .setPositiveButton(tr("Herunterladen","Download"),(d,n)->{
                                Uri apk=Uri.parse("https://github.com/starbase64/direkt-speichern/releases/download/drucken-v"+ver+"/TTN-Drucken-"+ver+".apk");
                                startActivity(new Intent(Intent.ACTION_VIEW,apk));
                            });
                    }else dialog.setMessage(tr("Du verwendest die aktuelle Version.","You are using the latest version."));
                    dialog.setNegativeButton(android.R.string.cancel,null).show();
                });
            }catch(Exception e){runOnUiThread(()->{button.setEnabled(true);Toast.makeText(this,tr("GitHub nicht erreichbar.","Cannot reach GitHub."),Toast.LENGTH_LONG).show();});}
            finally{if(c!=null)c.disconnect();}
        }).start();
    }
    private void prepare(Uri uri){
        panel.removeAllViews();
        panel.addView(new ProgressBar(this));
        new Thread(()->{
            try{
                String name=null;
                try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(c!=null && c.moveToFirst())name=c.getString(0);
                }
                label=name==null?tr("Dokument","Document"):name;
                String ext=label.substring(label.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
                String mime=getContentResolver().getType(uri);
                if(mime==null || mime.equals("application/octet-stream"))
                    mime=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if(ext.equals("kml") || "application/vnd.google-earth.kml+xml".equalsIgnoreCase(mime)
                        || "application/vnd.google-earth.kml+xml".equalsIgnoreCase(getIntent().getType())){
                    try(InputStream in=input(uri)){
                        Bitmap page=drawRoute(KmlRoute.read(in));
                        runOnUiThread(()->routePreview(page));
                    }
                }else if("application/pdf".equals(mime)||ext.equals("pdf")){
                    File copy=File.createTempFile("print-", ".pdf",getCacheDir());
                    try{
                        try(InputStream in=input(uri); OutputStream out=new FileOutputStream(copy)){transfer(in,out,null);}
                        int pages;
                        try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(copy,ParcelFileDescriptor.MODE_READ_ONLY);
                            PdfRenderer pdf=new PdfRenderer(fd)){pages=pdf.getPageCount();}
                        runOnUiThread(()->{
                            if(isFinishing()||isDestroyed()){copy.delete();return;}
                            print(new PdfAdapter(copy,pages));
                        });
                    }catch(Exception e){copy.delete();throw e;}
                }else if(mime!=null && mime.startsWith("image/")){
                    BitmapFactory.Options options=new BitmapFactory.Options();
                    options.inJustDecodeBounds=true;
                    try(InputStream in=input(uri)){BitmapFactory.decodeStream(in,null,options);}
                    if(options.outWidth<=0)throw new IOException();
                    runOnUiThread(()->{
                        try{
                            PrintHelper helper=new PrintHelper(this);
                            helper.setScaleMode(PrintHelper.SCALE_MODE_FIT);
                            helper.printBitmap(label,uri,()->finish());
                        }catch(Exception e){failure();}
                    });
                }else if((mime!=null && mime.startsWith("text/"))||Arrays.asList("txt","log","csv","json","xml","md","yaml","yml").contains(ext)){
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                    try(InputStream in=input(uri)){
                        byte[] buf=new byte[8192]; int n;
                        while((n=in.read(buf))!=-1){
                            if(bytes.size()+n>4*1024*1024)throw new IOException();
                            bytes.write(buf,0,n);
                        }
                    }
                    String content=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
                    runOnUiThread(()->showText(content));
                }else runOnUiThread(()->pickerScreen(tr("Für dieses Format bitte in der Ursprungs-App eine PDF exportieren und diese öffnen.","Export a PDF from the original app, then open it here.")));
            }catch(Exception e){runOnUiThread(this::failure);}
        }).start();
    }
    private Bitmap drawRoute(KmlRoute route){
        Bitmap page=Bitmap.createBitmap(1500,1300,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(page);
        canvas.drawColor(Color.WHITE);
        Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        ink.setColor(Color.BLACK);
        ink.setTextSize(40);
        canvas.drawText(android.text.TextUtils.ellipsize(label,new android.text.TextPaint(ink),1400,android.text.TextUtils.TruncateAt.END).toString(),50,72,ink);
        double west=180,east=-180,south=90,north=-90;
        for(List<double[]> part:route.segments)for(double[] p:part){
            west=Math.min(west,p[0]);east=Math.max(east,p[0]);
            south=Math.min(south,p[1]);north=Math.max(north,p[1]);
        }
        double aspect=Math.max(.001,Math.cos(Math.toRadians((north+south)/2)));
        double scale=Math.min(1380/Math.max(.000001,(east-west)*aspect),1080/Math.max(.000001,north-south));
        ink.setColor(0xff12637e);ink.setStrokeWidth(5);ink.setStrokeJoin(Paint.Join.ROUND);
        for(List<double[]> part:route.segments){
            Path path=new Path();
            for(int i=0;i<part.size();i++){
                double[] p=part.get(i);
                float x=(float)(750+(p[0]-(east+west)/2)*aspect*scale);
                float y=(float)(695-(p[1]-(north+south)/2)*scale);
                if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                if(part.size()==1){ink.setStyle(Paint.Style.FILL);canvas.drawCircle(x,y,7,ink);}
            }
            ink.setStyle(Paint.Style.STROKE);canvas.drawPath(path,ink);
        }
        return page;
    }
    private void routePreview(Bitmap page){
        if(isDestroyed()||isFinishing())return;
        panel.removeAllViews();
        Button button=new Button(this);
        button.setText(tr("Strecke drucken","Print route"));
        panel.addView(button);
        ImageView image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImageBitmap(page);
        panel.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        button.setOnClickListener(v->{
            PrintHelper helper=new PrintHelper(this);
            helper.setScaleMode(PrintHelper.SCALE_MODE_FIT);
            helper.printBitmap(label,page);
        });
        button.performClick();
    }
    InputStream input(Uri uri)throws IOException{
        InputStream in=getContentResolver().openInputStream(uri);
        if(in==null)throw new IOException();
        return in;
    }
    void failure(){pickerScreen(tr("Die Datei konnte nicht zum Drucken aufbereitet werden.","The file could not be prepared for printing."));}
    void showText(String content){
        preview=new WebView(this);
        panel.removeAllViews();
        panel.addView(preview);
        preview.setWebViewClient(new WebViewClient(){
            public void onPageFinished(WebView view,String url){
                view.setWebViewClient(new WebViewClient());
                print(view.createPrintDocumentAdapter(label));
            }
        });
        preview.loadDataWithBaseURL(null,"<meta charset=utf-8><style>pre{white-space:pre-wrap;overflow-wrap:anywhere}</style><pre>"+TextUtils.htmlEncode(content)+"</pre>","text/html","UTF-8",null);
    }
    void print(PrintDocumentAdapter adapter){
        PrintManager manager=getSystemService(PrintManager.class);
        if(manager==null){failure();return;}
        manager.print(label,adapter,null);
    }
    static void transfer(InputStream in,OutputStream out,CancellationSignal cancel)throws IOException{
        byte[] buffer=new byte[65536]; int n;
        while((n=in.read(buffer))!=-1){
            if(cancel!=null)cancel.throwIfCanceled();
            out.write(buffer,0,n);
        }
    }
    class PdfAdapter extends PrintDocumentAdapter{
        final File file;
        final int count;
        PdfAdapter(File file,int count){this.file=file;this.count=count;}
        public void onLayout(PrintAttributes old,PrintAttributes current,CancellationSignal signal,LayoutResultCallback cb,Bundle extras){
            if(signal.isCanceled()){cb.onLayoutCancelled();return;}
            cb.onLayoutFinished(new PrintDocumentInfo.Builder(label).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(count).build(),false);
        }
        public void onWrite(PageRange[] ranges,ParcelFileDescriptor dest,CancellationSignal signal,WriteResultCallback cb){
            new Thread(()->{
                try(InputStream in=new FileInputStream(file);OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(dest)){
                    transfer(in,out,signal);
                }catch(OperationCanceledException e){cb.onWriteCancelled();return;}
                catch(IOException e){cb.onWriteFailed(e.getLocalizedMessage());return;}
                cb.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
            }).start();
        }
        public void onFinish(){file.delete();finish();}
    }
}