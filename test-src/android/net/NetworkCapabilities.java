package android.net;
public class NetworkCapabilities {
 public static final int TRANSPORT_CELLULAR=0, TRANSPORT_WIFI=1, TRANSPORT_VPN=4;
 public static final int NET_CAPABILITY_INTERNET=12, NET_CAPABILITY_NOT_RESTRICTED=13;
 public boolean cellular=true, vpn=false, internet=true, restricted=false;
 public boolean hasTransport(int t) { return t==0?cellular:t==4?vpn:false; }
 public boolean hasCapability(int c) { return c==12?internet:c==13?!restricted:false; }
}
