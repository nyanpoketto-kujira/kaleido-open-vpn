package id.nyanpo.kaleidovpn;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Logika paket murni (tanpa Android API) supaya bisa di-unit-test di JVM. */
public final class Packet {
    private Packet() {}

    public static int u16(byte[] b, int o) {
        return ((b[o] & 0xff) << 8) | (b[o + 1] & 0xff);
    }

    public static long u32(byte[] b, int o) {
        return ((long) (b[o] & 0xff) << 24) | ((b[o + 1] & 0xff) << 16)
                | ((b[o + 2] & 0xff) << 8) | (b[o + 3] & 0xff);
    }

    public static void put16(byte[] b, int o, int v) {
        b[o] = (byte) (v >> 8);
        b[o + 1] = (byte) v;
    }

    public static void put32(byte[] b, int o, long v) {
        b[o] = (byte) (v >> 24);
        b[o + 1] = (byte) (v >> 16);
        b[o + 2] = (byte) (v >> 8);
        b[o + 3] = (byte) v;
    }

    public static int ipToInt(String ip) {
        String[] p = ip.split("\\.");
        int v = 0;
        for (String s : p) v = (v << 8) | Integer.parseInt(s);
        return v;
    }

    /** Checksum internet (RFC 1071) atas b[off..off+len). */
    public static int checksum(byte[] b, int off, int len) {
        long sum = 0;
        int i = off;
        int end = off + len;
        while (i + 1 < end) {
            sum += u16(b, i);
            i += 2;
        }
        if (i < end) sum += (b[i] & 0xff) << 8;
        while ((sum >> 16) != 0) sum = (sum & 0xffff) + (sum >> 16);
        return (int) (~sum & 0xffff);
    }

    public static final class Ip {
        public int src, dst, protocol, headerLen, totalLen;
        public byte[] data;
        public int payloadOff, payloadLen;
    }

    public static Ip parseIp(byte[] b, int len) {
        if (len < 20 || (b[0] >> 4) != 4) return null;
        Ip ip = new Ip();
        ip.headerLen = (b[0] & 0x0f) * 4;
        if (ip.headerLen < 20 || len < ip.headerLen) return null;
        ip.totalLen = Math.min(u16(b, 2), len);
        ip.protocol = b[9] & 0xff;
        ip.src = (int) u32(b, 12);
        ip.dst = (int) u32(b, 16);
        ip.data = b;
        ip.payloadOff = ip.headerLen;
        ip.payloadLen = ip.totalLen - ip.headerLen;
        return ip;
    }

    private static byte[] ipHeader(int src, int dst, int protocol, int payloadLen) {
        byte[] h = new byte[20];
        h[0] = 0x45;
        put16(h, 2, 20 + payloadLen);
        put16(h, 4, 0);            // identification
        put16(h, 6, 0x4000);       // DF
        h[8] = 64;                 // TTL
        h[9] = (byte) protocol;
        put32(h, 12, src & 0xffffffffL);
        put32(h, 16, dst & 0xffffffffL);
        put16(h, 10, checksum(h, 0, 20));
        return h;
    }

    /** Bangun paket IPv4+UDP. */
    public static byte[] buildUdp(int srcIp, int srcPort, int dstIp, int dstPort,
                                  byte[] payload, int off, int len) {
        byte[] pkt = new byte[20 + 8 + len];
        System.arraycopy(ipHeader(srcIp, dstIp, 17, 8 + len), 0, pkt, 0, 20);
        put16(pkt, 20, srcPort);
        put16(pkt, 22, dstPort);
        put16(pkt, 24, 8 + len);
        System.arraycopy(payload, off, pkt, 28, len);
        // UDP checksum (pseudo-header + header + payload)
        byte[] pseudo = new byte[12 + 8 + len];
        put32(pseudo, 0, srcIp & 0xffffffffL);
        put32(pseudo, 4, dstIp & 0xffffffffL);
        pseudo[9] = 17;
        put16(pseudo, 10, 8 + len);
        System.arraycopy(pkt, 20, pseudo, 12, 8 + len);
        int cs = checksum(pseudo, 0, pseudo.length);
        put16(pkt, 26, cs == 0 ? 0xffff : cs);
        return pkt;
    }

    public static final int TCP_FIN = 0x01, TCP_SYN = 0x02, TCP_RST = 0x04,
            TCP_PSH = 0x08, TCP_ACK = 0x10;

    /** Bangun paket IPv4+TCP (tanpa opsi). */
    public static byte[] buildTcp(int srcIp, int srcPort, int dstIp, int dstPort,
                                  long seq, long ack, int flags, int window,
                                  byte[] payload, int off, int len) {
        byte[] pkt = new byte[20 + 20 + len];
        System.arraycopy(ipHeader(srcIp, dstIp, 6, 20 + len), 0, pkt, 0, 20);
        put16(pkt, 20, srcPort);
        put16(pkt, 22, dstPort);
        put32(pkt, 24, seq);
        put32(pkt, 28, ack);
        pkt[32] = 0x50; // data offset 5
        pkt[33] = (byte) flags;
        put16(pkt, 34, window);
        if (len > 0) System.arraycopy(payload, off, pkt, 40, len);
        byte[] pseudo = new byte[12 + 20 + len];
        put32(pseudo, 0, srcIp & 0xffffffffL);
        put32(pseudo, 4, dstIp & 0xffffffffL);
        pseudo[9] = 6;
        put16(pseudo, 10, 20 + len);
        System.arraycopy(pkt, 20, pseudo, 12, 20 + len);
        put16(pkt, 36, checksum(pseudo, 0, pseudo.length));
        return pkt;
    }

    // ------------------------------------------------------------- DNS ----

    public static final class DnsQuery {
        public int id, qtype, qclass, questionEnd;
        public String name;
        public boolean rd;
    }

    public static DnsQuery parseDnsQuery(byte[] b, int off, int len) {
        if (len < 12) return null;
        DnsQuery q = new DnsQuery();
        q.id = u16(b, off);
        int flags = u16(b, off + 2);
        if ((flags & 0x8000) != 0) return null; // ini respons, bukan query
        q.rd = (flags & 0x0100) != 0;
        if (u16(b, off + 4) < 1) return null;
        StringBuilder name = new StringBuilder();
        int pos = off + 12;
        int end = off + len;
        while (pos < end) {
            int lab = b[pos] & 0xff;
            if (lab == 0) { pos++; break; }
            if ((lab & 0xc0) != 0 || pos + 1 + lab > end) return null;
            if (name.length() > 0) name.append('.');
            for (int i = 0; i < lab; i++) name.append((char) (b[pos + 1 + i] & 0xff));
            pos += 1 + lab;
        }
        if (pos + 4 > end) return null;
        q.name = name.toString().toLowerCase();
        q.qtype = u16(b, pos);
        q.qclass = u16(b, pos + 2);
        q.questionEnd = pos + 4 - off;
        return q;
    }

    /** Respons DNS: salin question, tambahkan A record untuk tiap IP. */
    public static byte[] buildDnsResponse(byte[] query, int off, DnsQuery q,
                                          List<Integer> ips, int ttl) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(query, off, q.questionEnd); // header + question (ditimpa di bawah)
        byte[] head = out.toByteArray();
        int flags = 0x8000 | 0x0080 | (q.rd ? 0x0100 : 0); // QR + RA (+RD)
        put16(head, 2, flags);
        put16(head, 4, 1);
        put16(head, 6, q.qtype == 1 ? ips.size() : 0);
        put16(head, 8, 0);
        put16(head, 10, 0);
        out.reset();
        out.write(head, 0, head.length);
        if (q.qtype == 1) {
            for (int ip : ips) {
                byte[] ans = new byte[16];
                put16(ans, 0, 0xc00c); // pointer ke nama question
                put16(ans, 2, 1);      // A
                put16(ans, 4, 1);      // IN
                put32(ans, 6, ttl);
                put16(ans, 10, 4);
                put32(ans, 12, ip & 0xffffffffL);
                out.write(ans, 0, ans.length);
            }
        }
        return out.toByteArray();
    }

    public static List<Integer> listOf(int... ips) {
        List<Integer> l = new ArrayList<>();
        for (int ip : ips) l.add(ip);
        return l;
    }
}
