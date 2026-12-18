package de.ttn.drucken;

import android.net.*;
import android.os.*;
import android.print.*;
import android.printservice.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public final class WifiPrintService extends PrintService {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private final Map<PrintJobId,Future<?>> tasks=new HashMap<>();
    private static java.lang.ref.WeakReference<WifiPrintService> connected=new java.lang.ref.WeakReference<>(null);
    @Override protected void onConnected(){super.onConnected();connected=new java.lang.ref.WeakReference<>(this);}
    @Override protected void onDisconnected(){connected.clear();super.onDisconnected();}
    static void collectPending(Map<PrintJobId,Runnable> pending){
        WifiPrintService svc=connected.get();
        if(svc==null)return;
        for(android.printservice.PrintJob job:svc.getActivePrintJobs()){
            if(job.isQueued()||job.isStarted()||job.isBlocked())pending.putIfAbsent(job.getId(),()->svc.onRequestCancelPrintJob(job));
        }
    }
    private volatile Network requestedWifi;
    private ConnectivityManager.NetworkCallback wifiCallback;
    private String detail = "";
    @Override public void onCreate(){
        super.onCreate();
        ConnectivityManager manager=getSystemService(ConnectivityManager.class);
        wifiCallback=new ConnectivityManager.NetworkCallback(){
            public void onAvailable(Network network){requestedWifi=network;}
            public void onLost(Network network){if(network.equals(requestedWifi))requestedWifi=null;}
        };
        try{
            manager.requestNetwork(new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),wifiCallback);
        }catch(RuntimeException e){wifiCallback=null;android.util.Log.w("TTNPrint","Wi-Fi request failed",e);}
    }
    private boolean de(){return "de".equals(getResources().getConfiguration().getLocales().get(0).getLanguage());}
    private IOException error(String german,String english){return new IOException(de()?german:english);}
    private static final class Target {
        final Ipp.Connect connection;
        final boolean pdf;
        Target(Ipp.Connect connection,boolean pdf){this.connection=connection;this.pdf=pdf;}
    }
    private Target findPrinter()throws IOException{
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);
        IOException reason=error("Drucker-WLAN verbinden und HP einschalten.","Connect to the printer Wi-Fi and turn on the HP.");
        LinkedHashSet<Network> networks=new LinkedHashSet<>();
        Network selected=requestedWifi;
        if(selected!=null)networks.add(selected);
        Collections.addAll(networks,cm.getAllNetworks());
        for(Network net:networks){
            NetworkCapabilities caps=cm.getNetworkCapabilities(net);
            if(caps==null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))continue;
            Ipp.Connect connection=()->(HttpURLConnection)net.openConnection(Ipp.endpoint,java.net.Proxy.NO_PROXY);
            java.util.List<Ipp.Connect> routes=new java.util.ArrayList<>();
            routes.add(connection);
            Network active=cm.getActiveNetwork();
            NetworkCapabilities activeCaps=cm.getNetworkCapabilities(active);
            if(net.equals(active) || (activeCaps!=null && activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))){
                routes.add(()->(HttpURLConnection)Ipp.endpoint.openConnection(java.net.Proxy.NO_PROXY));
            }
            for(Ipp.Connect route:routes)try{
                Map<String,List<String>> attrs=Ipp.request(route,11,null,null,1,null);
                String model=attrs.getOrDefault("printer-make-and-model",Collections.emptyList()).toString().toLowerCase(Locale.ROOT);
                if(!model.contains("officejet")||!model.contains("912")){
                    reason=new IOException("IPP: "+model);continue;
                }
                List<String> formats=attrs.getOrDefault("document-format-supported",Collections.emptyList());
                if(formats.contains("application/pdf"))return new Target(route,true);
                if(formats.contains("image/pwg-raster"))return new Target(route,false);
                reason=error("Der HP meldet weder PDF noch PWG Raster.","The HP advertises neither PDF nor PWG Raster.");
            }catch(IOException e){
                if(String.valueOf(e.getMessage()).contains("EPERM"))
                    reason=error("Android blockiert WLAN-Bindung. VPN-App-Ausnahme für TTN Drucken prüfen.","Android blocked Wi-Fi binding. Check VPN app exclusion for TTN Print.");
                else reason=e;
                android.util.Log.w("TTNPrint","IPP connection: "+e);
            }
        }
        throw reason;
    }
    private PrinterInfo printer(boolean ready){
        PrinterId id=generatePrinterId(Ipp.HOST);
        PrinterInfo.Builder b=new PrinterInfo.Builder(id,"HP OfficeJet Pro 9120e · TTN WLAN",
            ready?PrinterInfo.STATUS_IDLE:PrinterInfo.STATUS_UNAVAILABLE);
        b.setDescription(ready || detail.isEmpty()?Ipp.HOST:Ipp.HOST+" · "+detail);
        if(ready)b.setCapabilities(new PrinterCapabilitiesInfo.Builder(id)
            .addMediaSize(PrintAttributes.MediaSize.ISO_A4,true)
            .addResolution(new PrintAttributes.Resolution("300","300 dpi",300,300),true)
            .setColorModes(PrintAttributes.COLOR_MODE_MONOCHROME,PrintAttributes.COLOR_MODE_MONOCHROME)
            .setMinMargins(new PrintAttributes.Margins(250,250,250,250)).build());
        return b.build();
    }
    protected PrinterDiscoverySession onCreatePrinterDiscoverySession(){
        return new PrinterDiscoverySession(){
            final ScheduledExecutorService probes=Executors.newSingleThreadScheduledExecutor();
            ScheduledFuture<?> timer;
            boolean closed;
            void probe(){
                boolean available=false;
                String message="";
                try{findPrinter();available=true;}catch(Exception e){
                    message=e.toString();android.util.Log.w("TTNPrint","Wi-Fi IPP probe: "+message);
                }
                final String status=message;
                final boolean ready=available;
                main.post(()->{if(!closed && timer!=null){detail=status;addPrinters(Collections.singletonList(printer(ready)));}});
            }
            public void onStartPrinterDiscovery(List<PrinterId> ids){
                if(timer==null)timer=probes.scheduleWithFixedDelay(this::probe,0,10,TimeUnit.SECONDS);
            }
            public void onStopPrinterDiscovery(){if(timer!=null)timer.cancel(true);timer=null;}
            public void onValidatePrinters(List<PrinterId> ids){if(timer!=null)probes.execute(this::probe);}
            public void onStartPrinterStateTracking(PrinterId id){if(timer!=null)probes.execute(this::probe);}
            public void onStopPrinterStateTracking(PrinterId id){}
            public void onDestroy(){closed=true;onStopPrinterDiscovery();probes.shutdownNow();}
        };
    }
    protected void onPrintJobQueued(android.printservice.PrintJob job){
        if(!job.start())return;
        final PrintJobId id=job.getId();
        final String name=job.getInfo().getLabel();
        final int copies=job.getInfo().getCopies();
        final ParcelFileDescriptor fd=job.getDocument().getData();
        if(fd==null){job.fail(de()?"Druckdaten fehlen":"Missing print data");return;}
        tasks.put(id,work.submit(()->{
            File pdf=null,raster=null;
            try(InputStream input=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
                Target hp=findPrinter();
                pdf=File.createTempFile("wifi-print-", ".pdf",getCacheDir());
                try(OutputStream output=new FileOutputStream(pdf)){Ipp.copy(input,output);}
                File data=pdf;
                if(!hp.pdf){
                    raster=File.createTempFile("wifi-print-", ".pwg",getCacheDir());
                    Raster.convert(pdf,raster);data=raster;
                }
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                Ipp.request(hp.connection,2,hp.pdf?"application/pdf":"image/pwg-raster",name,copies,data);
                main.post(()->{if(tasks.remove(id)!=null)job.complete();});
            }catch(Exception e){
                main.post(()->{if(tasks.remove(id)!=null)job.fail(e.getLocalizedMessage());});
            }finally{
                if(pdf!=null)pdf.delete();if(raster!=null)raster.delete();
            }
        }));
    }
    protected void onRequestCancelPrintJob(android.printservice.PrintJob job){
        Future<?> task=tasks.remove(job.getId());if(task!=null)task.cancel(true);job.cancel();
    }
    public void onDestroy(){
        if(wifiCallback!=null)getSystemService(ConnectivityManager.class).unregisterNetworkCallback(wifiCallback);
        work.shutdownNow();super.onDestroy();
    }
}
