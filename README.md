# DualHop

Android-клиент (Kotlin + Jetpack Compose + `sing-box` 1.14.10) с **2-хоповым мостом поверх LTE-обхода**, исключениями российских и выбранных приложений, обновлением подписок в 1 тап, плиткой быстрых настроек и гибридным движком **APatch Root `TPROXY` / `VpnService`**.

> **Совместимость:** `applicationId` и Kotlin-пакет оставлены `com.comssincy.app`, а хранилище — `comss_incy_prefs`, чтобы обновление поверх v1.x не сбрасывало права APatch и сохранённые профили.

## Возможности

- **2-хоповый мост (`Hop 1 → Hop 2`):**
  - *Выборочно (по правилам)* — основной трафик идёт через `Hop 1` (`proxy`), выбранные пресеты (`ИИ и Google`, `YouTube и соцсети`) и пользовательские домены идут во второй мост `Hop 2` (`ai-proxy` с `detour: "proxy"`) и резолвятся через изолированный DoH `dns-ai`.
  - *Весь трафик (каскад)* — `Hop 1` пробивает ограничения сети (например, LTE), а весь трафик и DNS уходят через `Hop 2`.
- **Исключения (split tunneling):**
  - Переключатель **«Исключить российские приложения»** (банки, Госуслуги, маркетплейсы, Яндекс, VK и др.).
  - Переключатель **«Пускать домены `.ru` / `.рф` напрямую»** (прямой DNS и выход `direct`).
  - Ручной выбор приложений в обход туннеля (в APatch через `iptables -m owner --uid-owner`, в `VpnService` через `addDisallowedApplication`).
- **Подписки и импорт:** `VLESS` (Reality / TLS / `ws` / `grpc` / `httpupgrade`), `VMess`, `Trojan`, `Shadowsocks`, `Hysteria2`, Base64/HTTPS-подписки, нативный `sing-box` JSON и Xray JSON (с фильтрацией заглушек `0.0.0.0:1`). Сохранённые подписки обновляются в 1 тап **без дубликатов и без сброса выбранных `Hop 1` / `Hop 2`**; поддерживаются заголовки `subscription-userinfo` и `profile-title`. Передача HWID выключена по умолчанию и ограничена исходным HTTPS-origin.
- **Пинг (прямой и через мост) + диагностика:** параллельный отменяемый TCP-пинг профилей с прогрессом (и режимом **«Через мост»** через `127.0.0.1:10808`), а также проверка HTTP 204 RTT, реальной страны Google (`policies.google.com/terms`), доступности Gemini API/Web и `chatgpt.com/cdn-cgi/trace`.
- **Интерфейс Material 3 (`v2.1.0`):** светлая/тёмная/системная темы и Material You (`Android 12+`), edge-to-edge, адаптивная раскладка (`NavigationRail` + 2 колонки на планшете и в ландшафте), перестановка `Hop 1 ↔ Hop 2` в 1 тап, копирование URI, отмена удаления (Snackbar Undo), справка и `Reduce Motion`.
- **Плитка в шторке Android (Quick Settings Tile):** включение/выключение DualHop в 1 тап с отображением активной связки.
- **Обновление из приложения:** проверка стабильных релизов `tokyo-ing/DualHop` на GitHub с проверкой SHA-256 и подписи APK.

## Режимы работы

| Режим | Требования | Как работает | Слот `VpnService` |
| --- | --- | --- | --- |
| `APatch Root (TPROXY)` | Root (APatch / `su`) | Весь трафик (кроме исключённых UID) и DNS идут через `sing-box` `tproxy-in` (порт `12345`) | Свободен |
| `VpnService` | Без root | `tun0` через `hev-socks5-tunnel` → локальный `mixed-in` (`127.0.0.1:10808`) | Занят DualHop |

По умолчанию выбран режим `AUTO` (`APATCH_TPROXY` при наличии root с автоматическим переходом на `VpnService`).

## Сборка из исходников

**Требования:** JDK 17, Android SDK (`platforms;android-34`, `build-tools;34.0.0+`), архитектура `arm64-v8a`.

1. Скачайте нативные зависимости (проверяются по SHA-256, в Git не хранятся):
   - Windows: `.\scripts\fetch-deps.ps1`
   - Linux / macOS: `./scripts/fetch-deps.sh`
2. Запустите тесты и соберите debug APK:
   - Windows: `.\gradlew.bat testDebugUnitTest assembleDebug`
   - Linux / macOS: `./gradlew testDebugUnitTest assembleDebug`
3. Готовый файл: `app/build/outputs/apk/debug/app-debug.apk` (`adb install -r ...`).

## Структура проекта

```text
app/src/main/java/com/comssincy/app/
├── MainActivity.kt               # Состояние UI, подписки, автопереподключение
├── core/
│   ├── ConnectionController.kt   # Оркестрация AUTO / APatch TPROXY / VpnService
│   ├── DualHopTileService.kt     # Quick Settings Tile в шторке Android
│   ├── HybridVpnService.kt       # Non-root fallback: TUN + hev-socks5-tunnel
│   ├── ProfilePinger.kt          # Прямой и SOCKS5-проксированный TCP-пинг
│   ├── RootTProxyManager.kt      # APatch su, iptables, ip rule, FileObserver логов
│   └── SingBoxConfigGenerator.kt # Конфиг sing-box 1.14 (Hop 1/2, пресеты, .ru direct)
├── data/
│   ├── GitHubUpdates.kt          # Проверка и загрузка обновлений с GitHub
│   ├── ProfileParser.kt          # Парсер URI/подписок/JSON, merge без дублей, HWID
│   ├── RoutingRepository.kt      # Пресеты доменов, РУ-приложения, диагностика
│   └── SettingsStore.kt          # Хранилище настроек, профилей и подписок
├── model/Models.kt               # Модели данных и настроек
└── ui/
    ├── About.kt                  # Диалог «О приложении» и обновления
    ├── AppScreen.kt              # Compose UI (Главная / Профили / Настройки)
    └── Theme.kt                  # Тёмная тема Material 3
docs/ARCHITECTURE.md              # Подробное описание маршрутизации и fwmark
```

## Ограничения и лицензии

- Поддерживается `arm64-v8a`, `minSdk = 29` (Android 10+), `targetSdk = 34`.
- Исходный код **DualHop** — **MIT** ([LICENSE](LICENSE)). Сторонние бинарники: `sing-box` (`GPL-3.0-or-later`), `hev-socks5-tunnel` (`MIT`).
