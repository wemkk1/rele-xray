# Rele

[GitHub releases](https://github.com/wemkk1/rele-xray/releases) include signed release APKs
and debug APKs for arm64-v8a, armeabi-v7a, and universal devices.

Modern Android VPN client powered by **Xray-core** (`libXray`) and a custom **Rust TUN bridge** (`netstack-smoltcp` + `tun2`) with a **Material 3 Expressive** UI.

## What's new in 0.16.3

- Fixed in-app update downloads to recognize the current release and debug APK names. Legacy universal filenames remain supported; package, version, checksum (when supplied by GitHub), and signing-certificate checks remain enforced.
- The connected wave travels to the right. Subscription cards are more compact, and settings use grouped sections with animated press feedback.
- SpeedTest and the allowlist check now have their own bottom navigation tabs. Compact screens show all six tabs as icons in a single bar.

## What's new in 0.15.2

- The home screen groups the greeting, network details, current server and connection button at the bottom. The IP, connection time and ping have individual visibility switches.
- Appearance settings offer System, Light, Dark and AMOLED modes. Previous Terminal and Terminal OLED choices migrate to Dark and AMOLED.
- About puts the compact settings transfer section at the bottom. Encrypted server backups open on their own settings page.

## What's new in 0.15.0

- The Servers screen opens with the provider list collapsed and the selected provider visible. Its card shows the last update, expiry, traffic usage and quota when the subscription supplies them. The card also offers one-tap refresh and opens the full provider list.
- Local debug and signed release builds are available for both ARM architectures and as a universal APK.

> Android Keystore and Room migration, VPN connections, and subscription refresh still need verification on a device for this build.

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
- **Appearance:** System, light, dark, and AMOLED themes; accent colors, fonts, panel blur and alternative colored R icons. The home screen can hide IP, connection time and ping.
- **Network diagnostics:** TCP, ICMP, GET and HEAD latency checks; a mobile-network allowlist check comparing Russian and overseas domains. Optional GPS results include an offline approximate region, federal district and nearby populated place. The allowlist result is an inference, not confirmation of an operator policy.
- **Subscriptions and identity:** Configurable refresh, ping and connect-on-open options, plus Happ/INCY-compatible headers and optional HWID transmission.
- **Backup and transfer:** Password-encrypted server backup export and import, legacy JSON import, and portable settings transfer.
- **Security work in progress:** HTTPS-only subscription fetching with address validation and a filtering Rust DNS resolver; Android Keystore-backed AES-GCM protection for selected Room fields and HWID; redacted diagnostic logs. Migration and compatibility require device testing before these changes are released.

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

# Build debug and release APKs
./gradlew assembleDebug assembleRelease --no-daemon
```

APKs are output to `app/build/outputs/apk/debug/` and `app/build/outputs/apk/release/`. Release signing requires the configured signing key.
