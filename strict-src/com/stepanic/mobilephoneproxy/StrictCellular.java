package com.stepanic.mobilephoneproxy;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.io.IOException;
import java.net.*;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Outbound DNS and sockets always use a requested, non-VPN cellular Network.
 * No default-network resolution, process-wide binding, or unbound connect exists.
 */
public final class StrictCellular {
    private static final Object LOCK = new Object();
    private static final Map<Socket, Network> SOCKETS = new ConcurrentHashMap<>();
    private static volatile ConnectivityManager manager;
    private static Network current;
    private static boolean enabled;
    private static String lastFailure;
    private static long lastFailureAt;

    public static void initialize(ConnectivityManager cm) {
        stop();
        synchronized (LOCK) {
            manager = cm;
            enabled = true;
            lastFailure = null;
        }
        log("STRICT CELLULAR 1.3: DNS und ausgehende Verbindungen nur ueber Mobilfunk; keine Standardroute.");
    }

    public static void available(Network network) {
        synchronized (LOCK) {
            if (!enabled) return;
            current = network;
            LOCK.notifyAll();
        }
        log("Mobilfunknetz erkannt: " + network + ". VPN-Sperren werden nicht umgangen.");
    }

    public static void lost(Network network) {
        synchronized (LOCK) {
            if (network.equals(current)) current = null;
            LOCK.notifyAll();
        }
        for (Map.Entry<Socket, Network> entry : SOCKETS.entrySet()) {
            if (network.equals(entry.getValue())) close(entry.getKey());
        }
        log("Mobilfunknetz verloren: " + network + ". Warte auf Mobilfunk; kein WLAN-Fallback.");
    }

    public static void stop() {
        synchronized (LOCK) {
            enabled = false;
            current = null;
            LOCK.notifyAll();
        }
        for (Socket socket : SOCKETS.keySet()) close(socket);
    }

    private static Network awaitNetwork() throws IOException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        synchronized (LOCK) {
            while (enabled && current == null) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) break;
                try { LOCK.wait(Math.max(1L, remaining / 1_000_000L)); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Warten auf Mobilfunk abgebrochen", e);
                }
            }
            if (!enabled) throw new IOException("Proxy gestoppt; keine Standardroute erlaubt");
            if (current == null) throw new IOException("Kein Mobilfunknetz verfuegbar. Mobile Daten/VPN pruefen; kein WLAN-Fallback");
            return current;
        }
    }

    private static Socket boundSocket(Network network) throws IOException {
        TrackedSocket socket = new TrackedSocket();
        try {
            // Fail before resolving or connecting if a VPN forbids this binding.
            network.bindSocket(socket);
            synchronized (LOCK) {
                if (!enabled || !network.equals(current))
                    throw new IOException("Mobilfunknetz hat gewechselt; Anfrage erneut versuchen");
                SOCKETS.put(socket, network);
            }
            return socket;
        } catch (IOException | RuntimeException e) {
            close(socket);
            throw e;
        }
    }

    public static Socket open(String host, int port) throws IOException {
        if (port < 1 || port > 65535) throw new IOException("Ungueltiger Zielport");
        Network network = awaitNetwork();
        NetworkCapabilities caps = manager.getNetworkCapabilities(network);
        if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED))
            throw new IOException("Kein geeignetes direktes Mobilfunk-Internetnetz; kein WLAN-Fallback");
        Socket socket = boundSocket(network);
        boolean handedOff = false;
        try {
            InetAddress[] addresses = network.getAllByName(host);
            if (addresses == null || addresses.length == 0) throw new UnknownHostException(host);
            long deadline = System.nanoTime() + 15_000_000_000L;
            IOException last = null;
            for (int i = 0; i < addresses.length; i++) {
                long remaining = (deadline - System.nanoTime()) / 1_000_000L;
                if (remaining <= 0) break;
                if (i > 0) socket = boundSocket(network);
                try {
                    // InetAddress constructor avoids any default-network DNS.
                    socket.connect(new InetSocketAddress(addresses[i], port),
                            (int) Math.min(4_000L, Math.max(1L, remaining)));
                    socket.setTcpNoDelay(true);
                    socket.setKeepAlive(true);
                    handedOff = true;
                    return socket;
                } catch (IOException e) {
                    last = e;
                    close(socket);
                }
            }
            throw new IOException("Ziel ueber Mobilfunk nicht erreichbar (" + host + ":" + port + ")", last);
        } finally {
            if (!handedOff) close(socket);
        }
    }

    public static void failure(String host, int port, Throwable error) {
        String detail = error.getMessage();
        boolean denied = error instanceof SecurityException || (detail != null &&
                (detail.contains("EPERM") || detail.contains("Operation not permitted")));
        String message = denied
                ? "MOBILFUNK BLOCKIERT: Android verweigert die Netzbindung. Mobile Phone Proxy in AdGuard vom Routing ausnehmen; VPN-Sperre pruefen. Kein Fallback."
                : "MOBILFUNK-FEHLER: " + error.getClass().getSimpleName() + ": " + detail + ". Keine Standardroute verwendet.";
        // Clear reason in the on-screen/exported log without flooding it per request.
        synchronized (LOCK) {
            long now = System.nanoTime();
            if (!message.equals(lastFailure) || now - lastFailureAt > 10_000_000_000L) {
                lastFailure = message;
                lastFailureAt = now;
                log(message + " Ziel: " + host + ":" + port);
            }
        }
    }

    private static void log(String message) { ProxyState.INSTANCE.log(message); }
    private static void close(Socket socket) { try { socket.close(); } catch (IOException ignored) {} }
    private static final class TrackedSocket extends Socket {
        TrackedSocket() { super(Proxy.NO_PROXY); }
        @Override public synchronized void close() throws IOException {
            SOCKETS.remove(this);
            super.close();
        }
    }
}
