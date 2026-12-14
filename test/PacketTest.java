import id.nyanpo.kaleidovpn.Packet;
import java.util.List;

public class PacketTest {
    static int passed = 0, failed = 0;

    static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("PASS " + name); }
        else { failed++; System.out.println("FAIL " + name); }
    }

    public static void main(String[] args) {
        // checksum RFC 1071 contoh klasik
        byte[] ex = {0x00, 0x01, (byte) 0xf2, 0x03, (byte) 0xf4, (byte) 0xf5,
                (byte) 0xf6, (byte) 0xf7};
        check("checksum RFC1071", Packet.checksum(ex, 0, ex.length) == 0x220d);

        int tun = Packet.ipToInt("10.10.10.10");
        int dns = Packet.ipToInt("10.10.10.2");
        int fake = Packet.ipToInt("10.10.10.101");

        // bangun + parse UDP, verifikasi checksum IP & UDP = 0 saat dihitung ulang
        byte[] payload = "halo".getBytes();
        byte[] udp = Packet.buildUdp(dns, 53, tun, 12345, payload, 0, payload.length);
        Packet.Ip ip = Packet.parseIp(udp, udp.length);
        check("parse IP UDP", ip != null && ip.protocol == 17 && ip.src == dns && ip.dst == tun);
        check("checksum IP valid", Packet.checksum(udp, 0, 20) == 0);
        byte[] pseudo = new byte[12 + udp.length - 20];
        Packet.put32(pseudo, 0, dns & 0xffffffffL);
        Packet.put32(pseudo, 4, tun & 0xffffffffL);
        pseudo[9] = 17;
        Packet.put16(pseudo, 10, udp.length - 20);
        System.arraycopy(udp, 20, pseudo, 12, udp.length - 20);
        check("checksum UDP valid", Packet.checksum(pseudo, 0, pseudo.length) == 0);
        check("port UDP", Packet.u16(udp, 20) == 53 && Packet.u16(udp, 22) == 12345);

        // TCP SYN-ACK: flag, seq, ack, checksum
        byte[] synack = Packet.buildTcp(fake, 80, tun, 40000, 1000, 5001,
                Packet.TCP_SYN | Packet.TCP_ACK, 65535, null, 0, 0);
        Packet.Ip tip = Packet.parseIp(synack, synack.length);
        check("parse IP TCP", tip != null && tip.protocol == 6);
        check("flag SYN-ACK", (synack[33] & 0xff) == (Packet.TCP_SYN | Packet.TCP_ACK));
        check("seq/ack TCP", Packet.u32(synack, 24) == 1000 && Packet.u32(synack, 28) == 5001);
        byte[] tp = new byte[12 + synack.length - 20];
        Packet.put32(tp, 0, fake & 0xffffffffL);
        Packet.put32(tp, 4, tun & 0xffffffffL);
        tp[9] = 6;
        Packet.put16(tp, 10, synack.length - 20);
        System.arraycopy(synack, 20, tp, 12, synack.length - 20);
        check("checksum TCP valid", Packet.checksum(tp, 0, tp.length) == 0);

        // DNS query server.of.yuuyuu.cc A
        byte[] q = buildQuery(0x1234, "server.of.yuuyuu.cc", 1);
        Packet.DnsQuery dq = Packet.parseDnsQuery(q, 0, q.length);
        check("parse DNS query", dq != null && dq.id == 0x1234
                && dq.name.equals("server.of.yuuyuu.cc") && dq.qtype == 1 && dq.rd);

        byte[] resp = Packet.buildDnsResponse(q, 0, dq, Packet.listOf(fake), 60);
        check("DNS respons QR+ancount", (Packet.u16(resp, 2) & 0x8000) != 0
                && Packet.u16(resp, 6) == 1);
        int ansOff = dq.questionEnd;
        check("DNS answer pointer+A", Packet.u16(resp, ansOff) == 0xc00c
                && Packet.u16(resp, ansOff + 2) == 1);
        check("DNS answer IP palsu", (int) Packet.u32(resp, ansOff + 12) == fake);
        check("DNS answer TTL 60", Packet.u32(resp, ansOff + 6) == 60);

        // query AAAA -> NOERROR tanpa answer
        byte[] q6 = buildQuery(0x2222, "sdkapi-of.inutan.com", 28);
        Packet.DnsQuery dq6 = Packet.parseDnsQuery(q6, 0, q6.length);
        byte[] resp6 = Packet.buildDnsResponse(q6, 0, dq6, Packet.listOf(fake), 60);
        check("DNS AAAA kosong", Packet.u16(resp6, 6) == 0
                && (Packet.u16(resp6, 2) & 0x000f) == 0);

        // paket rusak ditolak
        check("parse IP rusak null", Packet.parseIp(new byte[]{1, 2, 3}, 3) == null);
        check("parse DNS rusak null", Packet.parseDnsQuery(new byte[5], 0, 5) == null);

        System.out.println("TOTAL: " + passed + " PASS, " + failed + " FAIL");
        if (failed > 0) System.exit(1);
    }

    static byte[] buildQuery(int id, String name, int qtype) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] head = new byte[12];
        Packet.put16(head, 0, id);
        Packet.put16(head, 2, 0x0100); // RD
        Packet.put16(head, 4, 1);
        out.write(head, 0, 12);
        for (String label : name.split("\\.")) {
            out.write(label.length());
            for (char c : label.toCharArray()) out.write(c);
        }
        out.write(0);
        byte[] tail = new byte[4];
        Packet.put16(tail, 0, qtype);
        Packet.put16(tail, 2, 1);
        out.write(tail, 0, 4);
        return out.toByteArray();
    }
}
