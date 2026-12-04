# Rele

[GitHub releases](https://github.com/wemkk1/rele-xray/releases) include signed release APKs
and debug APKs for arm64-v8a, armeabi-v7a, and universal devices.

Modern Android VPN client powered by **Xray-core** (`libXray`) and a custom **Rust TUN bridge** (`netstack-smoltcp` + `tun2`) with a **Material 3 Expressive** UI.

## Features

- **Protocols:** VLESS (XTLS / Reality / XHTTP / Fragment), Hysteria2, JSON subscriptions, and routing balancers (`leastPing`, `leastLoad`, `roundRobin`, `random`).
- **Rust TUN Bridge:** Safe TCP/UDP packet forwarding over local SOCKS5 without root access (`VpnService` + `veyro_core`).
- **Routing & DNS:**
  - Selectable DNS providers: **Cloudflare** (`1.1.1.1`), **Google** (`8.8.8.8`), **Yandex DNS** (`77.88.8.8`).
  - Direct bypass rules for `.ru`/`.su`/`.рф` and `.cn` traffic.
  - Per-app split tunneling (bypass or proxy selected apps).
- **Quick Access & Analytics:**
  - Android **Quick Settings Tile** for one-tap connect/disconnect.
  - Home screen widget.
  - Built-in **SpeedTest** with measurement history and traffic statistics.
  - Import configs via `veyro://` deep links, clipboard, file, or QR code.
- **Security:**
  - SSRF and DNS-rebinding protection for subscription fetching.
  - Cleartext HTTP disabled (`network_security_config.xml`), device HWID headers sent strictly over HTTPS.
  - Local inbound ports strictly bound to `127.0.0.1`.

## Tech Stack

- **Android / UI:** Kotlin, Jetpack Compose (Material 3 Expressive), Room, DataStore, Glance Widget.
- **Native Core (Rust):** `rust-core` (`jni`, `tokio`, `reqwest`, `netstack-smoltcp`, `tun2`, `serde_json`).
- **Proxy Core:** `libXray` (`Xray-core`).

## Building

### Prerequisites
- **JDK 17**
- **Android SDK** (`compileSdk 35`)
- **Rust** + `cargo-ndk` with `aarch64-linux-android` and `armv7-linux-androideabi` targets

### Commands

```bash
# Run Rust core tests
cd rust-core && cargo test

# Build Release APK
./gradlew assembleRelease
```

Release APKs are output to `app/build/outputs/apk/release/`.
