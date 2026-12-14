package id.nyanpo.kaleidovpn;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * VPN minimal: hanya dua domain HTTP game yang dibelokkan ke proxy kita.
 * DNS palsu memetakan server.of.yuuyuu.cc -> 10.10.10.101 dan
 * sdkapi-of.inutan.com -> 10.10.10.102; TCP port 80 ke IP palsu itu
 * diteruskan lewat CONNECT ke proxy whitelist 144.91.103.6:30037.
 * Semua trafik lain tidak masuk TUN.
 */
public class KaleidoVpnService extends VpnService {
    private static final String TAG = "KaleidoVPN";
    public static final String ACTION_STOP = "id.nyanpo.kaleidovpn.STOP";
    private static final String GAME_PACKAGE = "com.Nekootan.kfkj.yuu";

    private static final int TUN_IP = Packet.ipToInt("10.10.10.10");
    private static final int DNS_IP = Packet.ipToInt("10.10.10.2");
    private static final int FAKE_YUUYUU = Packet.ipToInt("10.10.10.101");
    private static final int FAKE_SDKAPI = Packet.ipToInt("10.10.10.102");
    private static final String PROXY_HOST = "144.91.103.6";
    private static final int PROXY_PORT = 30037;

    public static volatile boolean running = false;

    private ParcelFileDescriptor tun;
    private FileOutputStream tunOut;
    private Thread reader;
    private ExecutorService pool;
    private final Map<Long, TcpConn> conns = new ConcurrentHashMap<>();

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopVpn();
            return START_NOT_STICKY;
        }
        if (running) return START_STICKY;
        try {
            startVpn();
        } catch (Exception e) {
            Log.e(TAG, "start gagal", e);
            stopSelf();
        }
        return START_STICKY;
    }

    private void startVpn() throws Exception {
        Builder b = new Builder()
                .setSession("Kaleido VPN")
                .setMtu(1500)
                .addAddress("10.10.10.10", 32)
                .addDnsServer("10.10.10.2")
                .addRoute("10.10.10.2", 32)
                .addRoute("10.10.10.101", 32)
                .addRoute("10.10.10.102", 32);
        try {
            b.addAllowedApplication(GAME_PACKAGE);
        } catch (Exception e) {
            Log.w(TAG, "game tidak terinstall, VPN untuk semua app", e);
        }
        tun = b.establish();
        if (tun == null) throw new IOException("establish() null");
        tunOut = new FileOutputStream(tun.getFileDescriptor());
        pool = Executors.newCachedThreadPool();
        running = true;
        startForeground(1, buildNotification());
        reader = new Thread(this::readLoop, "tun-reader");
        reader.start();
        Log.i(TAG, "VPN nyala");
    }

    private Notification buildNotification() {
        String channelId = "kaleido_vpn";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(channelId) == null) {
                nm.createNotificationChannel(new NotificationChannel(
                        channelId, "Kaleido VPN", NotificationManager.IMPORTANCE_LOW));
            }
        }
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, channelId)
                : new Notification.Builder(this);
        return nb.setContentTitle("Kaleido VPN aktif")
                .setContentText("Server game diarahkan ke Kaleido. Buka game-nya!")
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .build();
    }

    private synchronized void writeTun(byte[] pkt) {
        if (!running || tunOut == null) return;
        try {
            tunOut.write(pkt);
        } catch (IOException e) {
            Log.w(TAG, "tulis TUN gagal", e);
        }
    }

    private void readLoop() {
        byte[] buf = new byte[32767];
        try (FileInputStream in = new FileInputStream(tun.getFileDescriptor())) {
            int n;
            while (running && (n = in.read(buf)) > 0) {
                Packet.Ip ip = Packet.parseIp(buf, n);
                if (ip == null) continue;
                if (ip.protocol == 17) handleUdp(ip);
                else if (ip.protocol == 6) handleTcp(ip);
            }
        } catch (IOException e) {
            if (running) Log.w(TAG, "baca TUN berhenti", e);
        }
    }

    // --------------------------------------------------------------- UDP --

    private void handleUdp(Packet.Ip ip) {
        if (ip.payloadLen < 8) return;
        int srcPort = Packet.u16(ip.data, ip.payloadOff);
        int dstPort = Packet.u16(ip.data, ip.payloadOff + 2);
        if (ip.dst != DNS_IP || dstPort != 53) return; // UDP lain: abaikan
        int dnsOff = ip.payloadOff + 8;
        int dnsLen = ip.payloadLen - 8;
        Packet.DnsQuery q = Packet.parseDnsQuery(ip.data, dnsOff, dnsLen);
        if (q == null) return;
        byte[] queryCopy = new byte[dnsLen];
        System.arraycopy(ip.data, dnsOff, queryCopy, 0, dnsLen);
        pool.execute(() -> {
            List<Integer> ips;
            if (q.qtype != 1) {
                ips = Packet.listOf();
            } else if (q.name.equals("server.of.yuuyuu.cc")) {
                ips = Packet.listOf(FAKE_YUUYUU);
            } else if (q.name.equals("sdkapi-of.inutan.com")) {
                ips = Packet.listOf(FAKE_SDKAPI);
            } else {
                ips = Packet.listOf();
                try {
                    for (InetAddress a : InetAddress.getAllByName(q.name)) {
                        byte[] raw = a.getAddress();
                        if (raw.length == 4) {
                            ips.add((int) Packet.u32(raw, 0));
                            if (ips.size() >= 4) break;
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "resolve " + q.name + " gagal", e);
                }
            }
            byte[] resp = Packet.buildDnsResponse(queryCopy, 0, q, ips, 60);
            writeTun(Packet.buildUdp(DNS_IP, 53, ip.src, srcPort, resp, 0, resp.length));
        });
    }

    // --------------------------------------------------------------- TCP --

    private static long connKey(int clientIp, int clientPort, int dstIp) {
        return ((long) clientIp << 32) | ((long) clientPort << 16) | (dstIp & 0xffff);
    }

    private void handleTcp(Packet.Ip ip) {
        if (ip.payloadLen < 20) return;
        int o = ip.payloadOff;
        int srcPort = Packet.u16(ip.data, o);
        int dstPort = Packet.u16(ip.data, o + 2);
        long seq = Packet.u32(ip.data, o + 4);
        long ack = Packet.u32(ip.data, o + 8);
        int headerLen = ((ip.data[o + 12] >> 4) & 0x0f) * 4;
        int flags = ip.data[o + 13] & 0xff;
        int dataOff = o + headerLen;
        int dataLen = ip.payloadLen - headerLen;
        if (dataLen < 0) return;

        boolean fake = ip.dst == FAKE_YUUYUU || ip.dst == FAKE_SDKAPI;
        if (!fake) return;
        if (dstPort != 80) {
            writeTun(Packet.buildTcp(ip.dst, dstPort, ip.src, srcPort,
                    ack, seq + dataLen + ((flags & Packet.TCP_SYN) != 0 ? 1 : 0),
                    Packet.TCP_RST | Packet.TCP_ACK, 0, null, 0, 0));
            return;
        }
        long key = connKey(ip.src, srcPort, ip.dst);
        if ((flags & Packet.TCP_SYN) != 0 && (flags & Packet.TCP_ACK) == 0) {
            TcpConn old = conns.remove(key);
            if (old != null) old.closeQuietly();
            TcpConn c = new TcpConn(key, ip.src, srcPort, ip.dst, seq);
            conns.put(key, c);
            c.onSyn();
            return;
        }
        TcpConn c = conns.get(key);
        if (c == null) {
            if ((flags & Packet.TCP_RST) == 0) {
                writeTun(Packet.buildTcp(ip.dst, dstPort, ip.src, srcPort,
                        ack, seq + dataLen, Packet.TCP_RST | Packet.TCP_ACK,
                        0, null, 0, 0));
            }
            return;
        }
        c.onPacket(seq, ack, flags, ip.data, dataOff, dataLen);
    }

    private final class TcpConn {
        final long key;
        final int clientIp, clientPort, dstIp;
        final String host;
        long clientSeq;        // seq berikutnya yang diharapkan dari klien
        long serverSeq;        // seq berikutnya yang kita kirim
        long serverAcked;      // seq kita yang sudah di-ACK klien
        volatile boolean established, clientFin, closed;
        Socket upstream;
        OutputStream upOut;

        TcpConn(long key, int clientIp, int clientPort, int dstIp, long synSeq) {
            this.key = key;
            this.clientIp = clientIp;
            this.clientPort = clientPort;
            this.dstIp = dstIp;
            this.host = dstIp == FAKE_YUUYUU ? "server.of.yuuyuu.cc" : "sdkapi-of.inutan.com";
            this.clientSeq = synSeq + 1;
            this.serverSeq = (System.nanoTime() & 0x7fffffffL) + 1;
            this.serverAcked = serverSeq;
        }

        void onSyn() {
            send(Packet.TCP_SYN | Packet.TCP_ACK, null, 0, 0);
            serverSeq++; // SYN memakan 1 seq
            pool.execute(this::connectUpstream);
        }

        synchronized void send(int flags, byte[] data, int off, int len) {
            writeTun(Packet.buildTcp(dstIp, 80, clientIp, clientPort,
                    serverSeq, clientSeq, flags | Packet.TCP_ACK, 65535,
                    data, off, len));
            serverSeq += len;
        }

        void connectUpstream() {
            try {
                Socket s = new Socket();
                protect(s);
                s.connect(new InetSocketAddress(PROXY_HOST, PROXY_PORT), 10000);
                s.setTcpNoDelay(true);
                OutputStream out = s.getOutputStream();
                String req = "CONNECT " + host + ":80 HTTP/1.1\r\nHost: " + host + ":80\r\n\r\n";
                out.write(req.getBytes("ISO-8859-1"));
                out.flush();
                InputStream in = s.getInputStream();
                StringBuilder head = new StringBuilder();
                int matched = 0;
                while (matched < 4) {
                    int ch = in.read();
                    if (ch < 0) throw new IOException("proxy tutup saat CONNECT");
                    head.append((char) ch);
                    matched = (ch == "\r\n\r\n".charAt(matched)) ? matched + 1
                            : (ch == '\r' ? 1 : 0);
                    if (head.length() > 8192) throw new IOException("header proxy kepanjangan");
                }
                if (!head.toString().contains(" 200")) {
                    throw new IOException("CONNECT ditolak: " + head.toString().trim());
                }
                synchronized (this) {
                    upstream = s;
                    upOut = out;
                    established = true;
                }
                byte[] buf = new byte[1200];
                int n;
                while (!closed && (n = in.read(buf)) > 0) {
                    synchronized (this) {
                        send(Packet.TCP_PSH, buf, 0, n);
                    }
                }
                synchronized (this) {
                    if (!closed) send(Packet.TCP_FIN, null, 0, 0);
                    serverSeq++; // FIN memakan 1 seq
                }
            } catch (Exception e) {
                Log.w(TAG, "upstream " + host + " gagal", e);
                synchronized (this) {
                    if (!closed) send(Packet.TCP_RST, null, 0, 0);
                }
            } finally {
                closeQuietly();
                conns.remove(key, this);
            }
        }

        void onPacket(long seq, long ack, int flags, byte[] data, int off, int len) {
            synchronized (this) {
                if ((flags & Packet.TCP_RST) != 0) {
                    closeQuietly();
                    conns.remove(key, this);
                    return;
                }
                if ((flags & Packet.TCP_ACK) != 0 && ack > serverAcked) {
                    serverAcked = ack;
                }
                if (len > 0) {
                    if (seq == clientSeq) {
                        clientSeq += len;
                        if (upOut != null) {
                            try {
                                upOut.write(data, off, len);
                                upOut.flush();
                            } catch (IOException e) {
                                closeQuietly();
                                return;
                            }
                        }
                        send(0, null, 0, 0); // ACK data klien
                    } else if (seq < clientSeq) {
                        send(0, null, 0, 0); // duplikat: ACK ulang
                    }
                    // seq di depan (lubang): diamkan, klien akan retransmit
                }
                if ((flags & Packet.TCP_FIN) != 0 && !clientFin) {
                    clientFin = true;
                    clientSeq++; // FIN klien memakan 1 seq
                    send(0, null, 0, 0);
                    if (upstream != null) {
                        try { upstream.shutdownOutput(); } catch (IOException ignored) {}
                    }
                }
            }
        }

        void closeQuietly() {
            closed = true;
            if (upstream != null) {
                try { upstream.close(); } catch (IOException ignored) {}
            }
        }
    }

    private void stopVpn() {
        running = false;
        for (TcpConn c : conns.values()) c.closeQuietly();
        conns.clear();
        if (pool != null) pool.shutdownNow();
        try {
            if (tun != null) tun.close();
        } catch (IOException ignored) {}
        tun = null;
        stopForeground(true);
        stopSelf();
        Log.i(TAG, "VPN mati");
    }

    @Override
    public void onDestroy() {
        if (running) stopVpn();
        super.onDestroy();
    }

    @Override
    public void onRevoke() {
        stopVpn();
        super.onRevoke();
    }
}
