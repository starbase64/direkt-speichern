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
        setTitle(getString(R.string.app_name));
        panel=new LinearLayout(this);
        panel.setBackgroundColor(0xff08121c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(32,32,32,32);
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(1);
        LinearLayout header=new LinearLayout(this);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(0xff101f2c);
        int gap=Math.round(12*getResources().getDisplayMetrics().density);
        header.setPadding(gap,0,gap,0);
        TextView title=new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(0xfff1f7fc);
        title.setTextSize(21);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button info=de.ttn.ui.AppInfo.icon(this,()->de.ttn.ui.AppInfo.show(this,"https://github.com/starbase64/direkt-speichern/tree/ttn-drucken",this::checkUpdates));
        info.setText(tr("ⓘ  App-Info","ⓘ  App info"));
        info.setAllCaps(false);
        info.setTextSize(16);
        info.setPadding(gap,0,gap,0);
        header.addView(info,-2,Math.round(48*getResources().getDisplayMetrics().density));
        shell.addView(header,-1,-2);
        shell.addView(panel,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(shell);
        shell.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        de.ttn.ui.SystemFrame.install(this);
        Uri uri=getIntent().getData();
        if(Intent.ACTION_SEND.equals(getIntent().getAction())){
            uri=getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
            if(uri==null && getIntent().getClipData()!=null && getIntent().getClipData().getItemCount()>0)uri=getIntent().getClipData().getItemAt(0).getUri();
        }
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
    private void checkUpdates(){

        new Thread(()->{
            java.net.HttpURLConnection c=null;
            try{
                c=(java.net.HttpURLConnection)new java.net.URL("https://raw.githubusercontent.com/starbase64/direkt-speichern/ttn-drucken/update.json").openConnection();
                c.setConnectTimeout(7000);c.setReadTimeout(7000);c.setUseCaches(false);
                if(c.getResponseCode()!=200)throw new IOException();
                String raw;
                try(java.util.Scanner sc=new java.util.Scanner(c.getInputStream(),"UTF-8")){raw=sc.useDelimiter("\\A").next();}
                org.json.JSONObject data=new org.json.JSONObject(raw);
                int code=data.getInt("versionCode");String ver=data.getString("version");
                if(!ver.matches("[0-9]+([.][0-9]+){1,2}"))throw new IOException();
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    
                    AlertDialog.Builder dialog=new AlertDialog.Builder(this);
                    if(code>BuildConfig.VERSION_CODE){
                        dialog.setMessage(tr("Neue Version: ","New version: ")+ver)
                            .setPositiveButton(tr("Herunterladen","Download"),(d,n)->{
                                Uri apk=Uri.parse("https://github.com/starbase64/direkt-speichern/releases/download/drucken-v"+ver+"/TTN-Drucken-"+ver+".apk");
                                de.ttn.update.UpdateInstall.open(this,apk.toString(),ver,code);
                            });
                    }else dialog.setMessage(tr("Du verwendest die aktuelle Version.","You are using the latest version."));
                    dialog.setNegativeButton(android.R.string.cancel,null).show();
                });
            }catch(Exception e){runOnUiThread(()->{Toast.makeText(this,tr("GitHub nicht erreichbar.","Cannot reach GitHub."),Toast.LENGTH_LONG).show();});}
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
                if(ext.equals("gpx") || "application/gpx+xml".equals(mime) || ext.equals("kml") || "application/vnd.google-earth.kml+xml".equalsIgnoreCase(mime)
                        || "application/vnd.google-earth.kml+xml".equalsIgnoreCase(getIntent().getType())){
                    try(InputStream in=input(uri)){
                        KmlRoute route=KmlRoute.read(in);
                        Bitmap page=drawRoute(route);
                        runOnUiThread(()->routePreview(page,route));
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
                            pdfPreview(copy,pages);
                        });
                    }catch(Exception e){copy.delete();throw e;}
                }else if(mime!=null && mime.startsWith("image/")){
                    BitmapFactory.Options options=new BitmapFactory.Options();
                    options.inJustDecodeBounds=true;
                    try(InputStream in=input(uri)){BitmapFactory.decodeStream(in,null,options);}
                    if(options.outWidth<=0)throw new IOException();
                    int sample=1;
                    while(Math.max(options.outWidth,options.outHeight)/sample>1600)sample*=2;
                    options.inJustDecodeBounds=false;options.inSampleSize=sample;
                    Bitmap bitmap;
                    try(InputStream in=input(uri)){bitmap=BitmapFactory.decodeStream(in,null,options);}
                    if(bitmap==null)throw new IOException();
                    runOnUiThread(()->imagePreview(bitmap,uri));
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
    private Button printButton;
    private void controls(String[] names,boolean[] choices,Runnable refresh,Runnable send){
        panel.removeAllViews();
        LinearLayout row=new LinearLayout(this);
        panel.addView(row);
        printButton=new Button(this);
        printButton.setText(tr("Datei drucken","Print file"));
        row.addView(printButton,new LinearLayout.LayoutParams(0,-2,1));
        printButton.setOnClickListener(v->send.run());
        Button more=new Button(this);more.setText(tr("Erweitert","Advanced"));
        row.addView(more,new LinearLayout.LayoutParams(0,-2,1));
        more.setOnClickListener(v->{
            boolean[] edited=choices.clone();
            new AlertDialog.Builder(this).setTitle(tr("Erweitert","Advanced"))
                .setMultiChoiceItems(names,edited,(dialog,i,on)->edited[i]=on)
                .setPositiveButton(android.R.string.ok,(dialog,n)->{System.arraycopy(edited,0,choices,0,choices.length);refresh.run();})
                .setNegativeButton(android.R.string.cancel,null).show();
        });
    }
    private ImageView imageView(){
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        panel.addView(image,new LinearLayout.LayoutParams(-1,0,1));return image;
    }
    private void routePreview(Bitmap base,KmlRoute route){
        List<String> rows=new ArrayList<>();double km=0;double[] start=null,end=null;
        for(List<double[]> part:route.segments){
            if(part.size()<2)continue;
            if(start==null)start=part.get(0);end=part.get(part.size()-1);
            for(int i=1;i<part.size();i++){
                double[] a=part.get(i-1),b=part.get(i);float[] distance=new float[1];
                android.location.Location.distanceBetween(a[1],a[0],b[1],b[0],distance);km+=distance[0]/1000d;
            }
        }
        if(start!=null){
            rows.add(String.format(Locale.getDefault(),tr("Strecke: %.2f km","Distance: %.2f km"),km));
            rows.add(String.format(Locale.ROOT,"Start: %.5f, %.5f",start[1],start[0]));
            rows.add(String.format(Locale.ROOT,tr("Ziel: %.5f, %.5f","End: %.5f, %.5f"),end[1],end[0]));
        }
        if(route.latest>route.earliest){
            long seconds=(route.latest-route.earliest)/1000;
            rows.add(String.format(Locale.ROOT,tr("Aufzeichnungsdauer: %d:%02d:%02d","Recording duration: %d:%02d:%02d"),seconds/3600,seconds/60%60,seconds%60));
        }
        int count=0;for(List<double[]> part:route.segments)count+=part.size();
        rows.add(tr("Koordinatenpunkte: ","Coordinate points: ")+count);
        boolean[] chosen=new boolean[rows.size()];Bitmap[] page={base};ImageView[] image=new ImageView[1];
        Runnable refresh=()->{
            int n=0;for(boolean on:chosen)if(on)n++;
            Bitmap output=base;
            if(n>0){
                output=Bitmap.createBitmap(base.getWidth(),base.getHeight()+60*n+30,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(output);c.drawColor(Color.WHITE);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setTextSize(34);
                c.drawBitmap(base,null,new Rect(0,0,base.getWidth(),base.getHeight()),null);
                int y=base.getHeight()+47;
                for(int i=0;i<chosen.length;i++)if(chosen[i]){c.drawText(rows.get(i),50,y,paint);y+=60;}
            }
            page[0]=output;image[0].setImageBitmap(output);
        };
        controls(rows.toArray(new String[0]),chosen,refresh,()->{PrintHelper helper=new PrintHelper(this);helper.setScaleMode(PrintHelper.SCALE_MODE_FIT);helper.printBitmap(label,page[0]);});
        image[0]=imageView();refresh.run();
    }
    private void imagePreview(Bitmap bitmap,Uri uri){
        boolean[] mono={false};ImageView[] image=new ImageView[1];
        Runnable refresh=()->{ColorMatrix cm=new ColorMatrix();cm.setSaturation(mono[0]?0:1);image[0].setColorFilter(new ColorMatrixColorFilter(cm));};
        controls(new String[]{tr("Schwarzweiß","Black and white")},mono,refresh,()->{
            try{PrintHelper helper=new PrintHelper(this);helper.setScaleMode(PrintHelper.SCALE_MODE_FIT);
                helper.setColorMode(mono[0]?PrintHelper.COLOR_MODE_MONOCHROME:PrintHelper.COLOR_MODE_COLOR);helper.printBitmap(label,uri);}
            catch(IOException e){failure();}
        });image[0]=imageView();image[0].setImageBitmap(bitmap);
    }
    private File previewPdf;
    private void pdfPreview(File file,int pages){
        previewPdf=file;boolean[] info={false,false};int[] index={0};
        controls(new String[]{tr("Infoseite: Seitenzahl","Info page: page count"),tr("Infoseite: Wortzahl (Textschicht)","Info page: word count (text layer)")},info,()->{},()->{
            if(!info[0]&&!info[1]){print(new PdfAdapter(file,pages));return;}
            printButton.setEnabled(false);boolean[] selected=info.clone();
            new Thread(()->{
                try{
                    File result=PdfInfo.append(this,file,pages,selected,tr("Dokumentinformationen","Document information"),tr("Seiten","Pages"),tr("Wörter (Textschicht)","Words (text layer)"));
                    runOnUiThread(()->{printButton.setEnabled(true);print(new PdfAdapter(result,pages+1));});
                }catch(Exception e){runOnUiThread(()->{printButton.setEnabled(true);Toast.makeText(this,tr("Infoseite konnte nicht erstellt werden.","Could not create information page."),1).show();});}
            }).start();
        });
        LinearLayout nav=new LinearLayout(this);panel.addView(nav);
        Button prev=new Button(this),next=new Button(this);TextView number=new TextView(this);
        prev.setText("‹");next.setText("›");nav.addView(prev);nav.addView(number);nav.addView(next);
        ImageView view=imageView();
        Runnable render=()->{
            try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer doc=new PdfRenderer(fd);PdfRenderer.Page page=doc.openPage(index[0])){
                float scale=1400f/Math.max(page.getWidth(),page.getHeight());
                Bitmap bitmap=Bitmap.createBitmap(Math.max(1,Math.round(scale*page.getWidth())),Math.max(1,Math.round(scale*page.getHeight())),Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);view.setImageBitmap(bitmap);
                number.setText((index[0]+1)+" / "+pages);prev.setEnabled(index[0]>0);next.setEnabled(index[0]+1<pages);
            }catch(IOException e){failure();}
        };
        prev.setOnClickListener(v->{index[0]--;render.run();});next.setOnClickListener(v->{index[0]++;render.run();});render.run();
    }
    InputStream input(Uri uri)throws IOException{
        InputStream in=getContentResolver().openInputStream(uri);
        if(in==null)throw new IOException();
        return in;
    }
    void failure(){pickerScreen(tr("Die Datei konnte nicht zum Drucken aufbereitet werden.","The file could not be prepared for printing."));}
    void showText(String content){
        preview=new WebView(this);
        boolean[] selected={false,false};
        String[] names={tr("Dateiname","Filename"),tr("Wortzahl","Word count")};
        Runnable refresh=()->{
            printButton.setEnabled(false);
            String head=selected[0]?"<h3>"+TextUtils.htmlEncode(label)+"</h3>":"";
            if(selected[1])head+="<p>"+names[1]+": "+PdfInfo.words(content)+"</p>";
            preview.loadDataWithBaseURL(null,"<meta charset=utf-8><style>pre{white-space:pre-wrap;overflow-wrap:anywhere}</style>"+head+"<pre>"+TextUtils.htmlEncode(content)+"</pre>","text/html","UTF-8",null);
        };
        controls(names,selected,refresh,()->print(preview.createPrintDocumentAdapter(label)));
        preview.setWebViewClient(new WebViewClient(){public void onPageFinished(WebView v,String url){printButton.setEnabled(true);}});
        panel.addView(preview);refresh.run();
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
    protected void onDestroy(){super.onDestroy();if(previewPdf!=null)previewPdf.delete();}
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
        public void onFinish(){if(!file.equals(previewPdf))file.delete();}
    }
}