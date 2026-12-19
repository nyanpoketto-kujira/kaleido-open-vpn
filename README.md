<p align="center"><img src=".github/assets/banner.svg" alt="Kaleido Open VPN" width="100%"></p>

# Kaleido Open VPN (KOV)

**Bahasa Indonesia** · [English](README.en.md)

APK VPN Android minimal supaya pemain OverField CN (APK asli
`com.Nekootan.kfkj.yuu`) bisa login ke server Kaleido tanpa sing-box/Clash.
App ini tidak memodifikasi APK game sama sekali; ia hanya membelokkan
trafik jaringan dua domain HTTP game lewat VpnService Android.

**Unduh APK siap pakai:** https://kaleido.nyanpo.my.id ·
**Discord komunitas:** https://discord.gg/wHn74QRYVC

## Cara pakai

1. Unduh APK-nya dari https://kaleido.nyanpo.my.id lalu install.
2. Buka Kaleido Open VPN, tekan **Nyalakan**, izinkan permintaan VPN.
3. Buka game OverField, login seperti biasa.
4. Selesai main: buka Kaleido Open VPN lagi, tekan **Matikan**.

## Cara kerja

- TUN hanya menerima trafik dari app game (`addAllowedApplication`),
  dan hanya route `10.10.10.2/32` (DNS), `10.10.10.101/32`,
  `10.10.10.102/32` (IP palsu). Trafik lain langsung, tidak masuk VPN.
- DNS palsu: `server.of.yuuyuu.cc` → `10.10.10.101`,
  `sdkapi-of.inutan.com` → `10.10.10.102`. Domain lain di-resolve
  sungguhan dan dijawab apa adanya (A record, TTL 60).
- TCP port 80 ke IP palsu diteruskan lewat `CONNECT <host>:80` ke proxy
  whitelist Kaleido `144.91.103.6:30037`, yang me-routing `/dispatch/*`
  ke dispatch dan sisanya ke mock QG/QuickSDK.
- Port selain 80 ke IP palsu di-RST. UDP selain DNS diabaikan.

## Batasan

- Hanya dua domain HTTP di atas yang dibelokkan. HTTPS dan trafik lain
  (CDN, callback SDK, koneksi game TCP 11033) berjalan langsung —
  memang begitu desainnya, karena dispatch memberi tahu klien alamat
  gate kita.
- TCP responder minimal: tanpa retransmit timer/SACK. TUN lokal
  praktis andal, tapi koneksi bisa macet bila paket hilang; tutup-buka
  game untuk koneksi baru.
- Data klien yang datang sebelum koneksi proxy siap bisa hilang
  (klien HTTP biasanya mengirim ulang / membuka koneksi baru).

## Build ulang

Butuh Android SDK (build-tools 34.0.0, platform android-34) dan Java 17
di `~/jdk17`. Tanpa gradle:

```sh
./build.sh
```

Hasil: `out/kaleido-vpn-1.1.apk` (versionCode 2, versionName 1.1). Keystore `kaleido-vpn.keystore` dibuat
sekali oleh script; password-nya di `kaleido-vpn.pass` (mode 600) —
jangan dibagikan. Signing key dan password-nya TIDAK ada di repo ini
(dikecualikan lewat `.gitignore`); build dari repo akan membuat keystore
baru, jadi APK hasil build sendiri tidak bisa update di atas instalasi
resmi — uninstall dulu bila perlu. APK berikutnya harus di-sign keystore yang sama
supaya bisa update di atas instalasi lama.

Unit test logika paket (JVM, tanpa Android):

```sh
export PATH=~/jdk17/bin:$PATH
javac -d out/test-classes src/id/nyanpo/kaleidovpn/Packet.java test/PacketTest.java
java -cp out/test-classes PacketTest
```

## Struktur

- `src/id/nyanpo/kaleidovpn/Packet.java` — parser/builder paket IP/UDP/TCP/DNS + checksum (murni, teruji unit test).
- `src/id/nyanpo/kaleidovpn/KaleidoVpnService.java` — VpnService, DNS palsu, TCP responder, pipe ke proxy.
- `src/id/nyanpo/kaleidovpn/MainActivity.java` — UI satu layar gaya pastel
  neubrutalism Kaleido (token panel admin: krem #f6f4ee, kartu putih,
  border hitam 3dp, radius 14dp, hard shadow, chip ikon gaya Lucide).
- `res/` — ikon launcher adaptive (chip lilac + shield) gaya sama.
- `out/preview-1.1.png` — render mock UI 1.1 (bukan screenshot HP).
- `AndroidManifest.xml` — minSdk 29, targetSdk 30.
