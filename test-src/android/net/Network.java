package android.net;
import java.net.*;import java.io.*;import java.util.*;
public class Network {
 public final List<Socket> bound=new ArrayList<>();
 public int dnsCalls; public boolean deny, dnsFail;
 public InetAddress[] addresses;
 public void bindSocket(Socket s) throws IOException {
  bound.add(s); if(deny) throw new SocketException("EPERM (Operation not permitted)");
 }
 public InetAddress[] getAllByName(String h) throws UnknownHostException {
  dnsCalls++; if(dnsFail)throw new UnknownHostException(h); return addresses;
 }
}
