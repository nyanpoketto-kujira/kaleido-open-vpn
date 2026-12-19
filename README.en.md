<p align="center"><img src=".github/assets/banner.svg" alt="Kaleido Open VPN" width="100%"></p>

# Kaleido Open VPN (KOV)

[Bahasa Indonesia](README.md) · **English**

A minimal Android VPN app so OverField CN players (original APK
`com.Nekootan.kfkj.yuu`) can log in to the Kaleido server without sing-box/Clash.
This app does not modify the game APK at all; it only redirects the network
traffic of two HTTP game domains through Android's VpnService.

**Download the ready-to-use APK:** https://kaleido.nyanpo.my.id ·
**Community Discord:** https://discord.gg/wHn74QRYVC

## How to use

1. Download the APK from https://kaleido.nyanpo.my.id and install it.
2. Open Kaleido Open VPN, tap **Turn on**, allow the VPN request.
3. Open OverField and log in as usual.
4. When done playing: open Kaleido Open VPN again and tap **Turn off**.

## How it works

- The TUN only receives traffic from the game app (`addAllowedApplication`),
  and only routes `10.10.10.2/32` (DNS), `10.10.10.101/32`, and
  `10.10.10.102/32` (fake IPs). Other traffic goes direct, never into the VPN.
- Fake DNS: `server.of.yuuyuu.cc` → `10.10.10.101`,
  `sdkapi-of.inutan.com` → `10.10.10.102`. Other domains are resolved for real
  and answered as-is (A record, TTL 60).
- TCP port 80 to a fake IP is forwarded via `CONNECT <host>:80` to the Kaleido
  whitelist proxy `144.91.103.6:30037`, which routes `/dispatch/*` to the
  dispatch server and everything else to the QG/QuickSDK mock.
- Non-80 ports to a fake IP are RST'd. Non-DNS UDP is ignored.

## Limitations

- Only the two HTTP domains above are redirected. HTTPS and other traffic
  (CDN, SDK callbacks, the game TCP connection on 11033) go direct — that is
  by design, because the dispatch tells the client our gate address.
- Minimal TCP responder: no retransmit timer/SACK. The local TUN is
  practically reliable, but a connection can stall if packets are lost;
  restart the game for a fresh connection.
- Client data arriving before the proxy connection is ready can be lost
  (HTTP clients usually resend / open a new connection).

## Rebuilding

Requires the Android SDK (build-tools 34.0.0, platform android-34) and Java 17
at `~/jdk17`. No Gradle:

```sh
./build.sh
```

Output: `out/kaleido-vpn-1.1.apk` (versionCode 2, versionName 1.1). The keystore
`kaleido-vpn.keystore` is created once by the script; its password lives in
`kaleido-vpn.pass` (mode 600) — do not share it. The signing key and its
password are NOT in this repo (excluded via `.gitignore`); building from the
repo creates a new keystore, so a self-built APK cannot update over the
official install — uninstall first if needed. Future APKs must be signed with
the same keystore to update over an existing install.

Packet-logic unit test (JVM, no Android):

```sh
export PATH=~/jdk17/bin:$PATH
javac -d out/test-classes src/id/nyanpo/kaleidovpn/Packet.java test/PacketTest.java
java -cp out/test-classes PacketTest
```

## Structure

- `src/id/nyanpo/kaleidovpn/Packet.java` — IP/UDP/TCP/DNS packet parser/builder + checksums (pure, unit-tested).
- `src/id/nyanpo/kaleidovpn/KaleidoVpnService.java` — VpnService, fake DNS, TCP responder, pipe to the proxy.
- `src/id/nyanpo/kaleidovpn/MainActivity.java` — single-screen UI in Kaleido's pastel
  neubrutalism style (admin panel tokens: cream #f6f4ee, white cards,
  3dp black borders, 14dp radius, hard shadows, Lucide-style icon chips).
- `res/` — adaptive launcher icon (lilac chip + shield) in the same style.
- `out/preview-1.1.png` — mock render of the 1.1 UI (not a phone screenshot).
- `AndroidManifest.xml` — minSdk 29, targetSdk 30.
