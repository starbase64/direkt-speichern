package com.stepanic.mobilephoneproxy;
import android.net.*;
import java.net.*;
import java.io.*;
import java.util.concurrent.*;

public class StrictCellularTest {
 static int passed;
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static void reset(ConnectivityManager cm, Network n){StrictCellular.initialize(cm);if(n!=null)StrictCellular.available(n);}
 static IOException fails(Network n)throws Exception {
  try{Socket s=StrictCellular.open("must-not-use-default.invalid",12345);s.close();throw new AssertionError("Unexpected default-route success");}
  catch(IOException e){return e;}
 }
 static void pass(String m){passed++;System.out.println("PASS: "+m);}
 public static void main(String[]args)throws Exception {
  ConnectivityManager cm=new ConnectivityManager();
  Network n=new Network();n.deny=true;reset(cm,n);IOException e=fails(n);
  check(e.getMessage().contains("EPERM"),"binding denial lost");
  check(n.dnsCalls==0,"DNS attempted despite denied cellular bind");check(n.bound.size()==1&&n.bound.get(0).isClosed(),"denied socket leaked");
  StrictCellular.failure("test",443,e);pass("EPERM: no DNS or unbound connection; socket closed");

  n=new Network();n.dnsFail=true;reset(cm,n);fails(n);
  check(n.dnsCalls==1&&n.bound.get(0).isClosed(),"cellular DNS failure leak");pass("DNS failure: no global resolver fallback; socket closed");

  for(int mode=0;mode<4;mode++) {
   n=new Network();cm.caps=new NetworkCapabilities();
   if(mode==0)cm.caps.cellular=false;if(mode==1)cm.caps.vpn=true;if(mode==2)cm.caps.internet=false;if(mode==3)cm.caps.restricted=true;
   reset(cm,n);fails(n);check(n.bound.isEmpty()&&n.dnsCalls==0,"unsuitable network used");
  }
  pass("WiFi, VPN, IMS-only and restricted networks rejected");cm.caps=new NetworkCapabilities();

  reset(cm,null);long started=System.nanoTime();fails(null);
  check((System.nanoTime()-started)>4_000_000_000L,"no network not awaited");pass("No cellular: bounded wait then failure, no default route");

  try(ServerSocket server=new ServerSocket(0,5,InetAddress.getByName("127.0.0.1"))) {
   n=new Network();n.addresses=new InetAddress[]{InetAddress.getByName("127.0.0.2"),InetAddress.getByName("127.0.0.1")};
   reset(cm,n);Socket s=StrictCellular.open("cellular-dns.test",server.getLocalPort());Socket peer=server.accept();
   check(n.dnsCalls==1&&n.bound.size()==2,"did not retry returned cellular addresses");check(n.bound.get(0).isClosed(),"failed address socket leaked");
   s.getOutputStream().write(42);check(peer.getInputStream().read()==42,"relay payload failed");
   StrictCellular.lost(n);check(s.isClosed(),"network loss did not close tracked socket");peer.close();pass("Address retry stays network-bound; network loss closes tunnel");
  }

  try(ServerSocket server=new ServerSocket(0,5,InetAddress.getByName("127.0.0.1"))) {
   n=new Network();n.addresses=new InetAddress[]{InetAddress.getByName("127.0.0.1")};reset(cm,n);
   Socket s=StrictCellular.open("cellular-dns.test",server.getLocalPort());Socket peer=server.accept();
   StrictCellular.stop();check(s.isClosed(),"stop leaked tunnel");peer.close();fails(n);pass("Stop closes active tunnels and prevents new outbound connections");
  }

  reset(cm,null);final Network late=new Network();late.addresses=new InetAddress[]{InetAddress.getByName("127.0.0.1")};
  Thread waiter=new Thread(()->{try{Thread.sleep(150);StrictCellular.available(late);}catch(Exception x){throw new RuntimeException(x);}});
  try(ServerSocket server=new ServerSocket(0,5,InetAddress.getByName("127.0.0.1"))) {
   waiter.start();Socket s=StrictCellular.open("late-cellular.test",server.getLocalPort());Socket peer=server.accept();s.close();peer.close();waiter.join();
  }
  StrictCellular.stop();pass("Startup waits for cellular callback instead of failing immediately");
  System.out.println("ALL "+passed+" TEST GROUPS PASSED (JVM with Android API doubles; not an on-device test).");
 }
}
