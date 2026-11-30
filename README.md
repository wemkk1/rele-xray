# Veyro

Современный Android VPN-клиент на базе **Xray-core** (`libXray`) и собственного **Rust TUN-моста** (`netstack-smoltcp` + `tun2`) с интерфейсом **Material 3 Expressive**.

## Возможности

- **Протоколы:** VLESS (XTLS / Reality / XHTTP / Fragment), Hysteria2, а также JSON-подписки и балансировщики (`leastPing`, `leastLoad`, `roundRobin`, `random`).
- **TUN-мост на Rust:** безопасная маршрутизация TCP/UDP-трафика через локальный SOCKS5 без root-доступа (`VpnService` + `veyro_core`).
- **Маршрутизация и DNS:**
  - Выбор DNS-сервера: **Cloudflare** (`1.1.1.1`), **Google** (`8.8.8.8`), **Yandex DNS** (`77.88.8.8`).
  - Прямой обход (Direct) для трафика РФ (`.ru`, `.su`, `.рф`) и Китая (`.cn`).
  - Per-app проксирование (исключение или выбор конкретных приложений).
- **Быстрый доступ и аналитика:**
  - Плитка в шторке Android (**Quick Settings Tile**).
  - Виджет на главный экран.
  - Встроенный **SpeedTest** с историей замеров и статистикой трафика.
  - Импорт подписок через ссылки `veyro://`, буфер обмена, файл или QR-код.
- **Безопасность:**
  - Защита от SSRF и DNS-rebinding при загрузке подписок.
  - Запрет cleartext HTTP (`network_security_config.xml`) и отправка HWID только по HTTPS.
  - Изоляция локальных inbound-портов строго на `127.0.0.1`.

## Стек

- **Android / UI:** Kotlin, Jetpack Compose (Material 3 Expressive), Room, DataStore, Glance Widget.
- **Native Core (Rust):** `rust-core` (`jni`, `tokio`, `reqwest`, `netstack-smoltcp`, `tun2`, `serde_json`).
- **Proxy Core:** `libXray` (`Xray-core`).

## Сборка

### Требования
- **JDK 17**
- **Android SDK** (compileSdk 35)
- **Rust** + `cargo-ndk` с таргетами `aarch64-linux-android` и `armv7-linux-androideabi`

### Команды

```bash
# Прогон тестов Rust-ядра
cd rust-core && cargo test

# Сборка Release APK
./gradlew assembleRelease
```

Готовые APK находятся в `app/build/outputs/apk/release/`.
