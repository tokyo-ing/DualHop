# DualHop

[Русский](README.ru.md) · [Releases](https://github.com/tokyo-ing/DualHop/releases) · [Architecture (RU)](docs/ARCHITECTURE.md) · [Roadmap](docs/ROADMAP.md)

DualHop is an Android client for routing traffic through one or two proxy profiles. Use a single profile for everyday traffic, send selected domains through a second hop, or chain both profiles for all tunnelled traffic. You supply the endpoints. The app does not operate a proxy service.

**Android 10+ · ARM64 only · Kotlin / Jetpack Compose · Russian interface**

## First connection

1. Download the ARM64 APK from [GitHub Releases](https://github.com/tokyo-ing/DualHop/releases/latest). Check the version and digest before installation.
2. Open **Профили** (Profiles). Import a trusted profile or HTTPS subscription. Supported inputs include VLESS, VMess, Trojan, Shadowsocks, Hysteria2, Base64 lists and selected Xray and sing-box JSON configurations. Decoded subscription responses are limited to 8 MiB.
3. Select the first profile. Choose Android VPN in **Настройки** (Settings) for a non-root connection. Connect on the home screen and accept Android's VPN prompt.
4. Optionally select a second profile and a domain preset or custom domains. Check app exclusions and direct domain rules before relying on the route.

| Engine | What changes |
| --- | --- |
| Android VpnService | Uses the system VPN slot and a virtual interface. No root required. |
| APatch TPROXY | Requires privileged access and changes IPv4 routing and firewall rules. Leaves the VPN slot available. |
| Auto | Checks root availability and chooses an engine. Select Android VPN explicitly to avoid the root mode. |

**Limits.** In this branch, APatch requires ip6tables and rejects 2000::/3 for included apps so clients can retry over IPv4. IPv6-only destinations may fail. Released v2.1.0 lacks this guard. An IPv4 DNS preference does not block IPv6 connections. Excluded apps and direct routes intentionally go outside the tunnel. This is not a kill switch. Profiles and generated configs can contain credentials. See [Security](SECURITY.md) before sharing diagnostics.

## Build and test

Install Git, JDK 17, Android SDK 34 with build tools 34.0.0, NDK 26.1.10909125, Python 3 and Go 1.26.x. Set ANDROID_HOME and, if using another NDK location, ANDROID_NDK_HOME. Run from the repository root.

Windows PowerShell

```powershell
.\scripts\fetch-deps.ps1
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Linux / macOS

```bash
bash scripts/fetch-deps.sh
bash gradlew :app:testDebugUnitTest :app:assembleDebug
```

The script verifies the hev AAR by SHA-256 and builds sing-box from a pinned revision, checking ARM64 ELF alignment. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Release builds need a private signing configuration for installation. Never commit signing material.

For JVM tests alone, use `bash scripts/fetch-deps.sh --aar-only` followed by `bash gradlew :app:testDebugUnitTest`. This skips the native executable. Do not distribute an APK built from that setup. See [Contributing](CONTRIBUTING.md) for the device test checklist.

## Licensing

The original DualHop source is [MIT](LICENSE). The APK also includes separately licensed native components, including GPL-3.0-or-later sing-box. See [Third-party notices](THIRD_PARTY_NOTICES.md) before redistribution.
