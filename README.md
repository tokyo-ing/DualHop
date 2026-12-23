# DualHop

Android-клиент (Kotlin + Jetpack Compose + `sing-box` 1.14.10) с выборочной **2-хоповой цепочкой для AI/Gemini поверх LTE-обхода**, гибридным движком **APatch Root `TPROXY` / `VpnService`** и встроенным **Comss AI Smart DNS**.

> **Примечание по совместимости:** `applicationId` и Kotlin-пакет оставлены `com.comssincy.app`, чтобы обновления APK не сбрасывали выданные права APatch и сохранённые профили.

## Проблема и решение

В ограниченных мобильных сетях (LTE с белыми списками) прямые подключения к зарубежным AI-узлам часто блокируются, а сами узлы LTE-обхода нередко определяются Google как `GL=RU` — из-за этого Gemini, AI Studio и сопутствующие API выдают региональную ошибку даже при рабочем соединении.

**DualHop** решает это на уровне `sing-box`:
- основной трафик идёт через рабочий первый узел (`proxy`, например узел LTE-обхода);
- домены AI и Google (`gemini.google.com`, `google.com`, `googleapis.com`, `gstatic.com`, `clients6.google.com`, `chatgpt.com`, `claude.ai`, `nrpt`/`nrpt2` из `ai.comss.one/nodes.json` и пользовательский список) выборочно уходят во **второй мост** (`ai-proxy` с `"detour": "proxy"`) и резолвятся через изолированный DoH `dns-ai`;
- на устройствах с APatch работает `TPROXY` через `iptables` и policy routing, оставляя системный слот `VpnService` свободным (при необходимости можно запускать только Comss AI поверх внешнего VPN-клиента).

## Возможности

- **Протоколы:** `VLESS` (Reality / TLS / `ws` / `grpc` / `httpupgrade`), `VMess`, `Trojan`, `Shadowsocks`, `Hysteria2`.
- **Импорт профилей:** отдельные URI, HTTPS/Base64-подписки (с опциональными честными заголовками `User-Agent: ComssIncyAndroid/1.0`, `x-hwid`, `x-device-os`, `x-ver-os`, `x-device-model` из реального `ANDROID_ID`), нативный `sing-box` JSON и Xray JSON (автоконвертация с извлечением `remarks`, дедупликацией имён и фильтрацией заглушек `0.0.0.0:1`).
- **2-хоповая цепочка в 1 тап:** во вкладке «Профили» выбирается основной узел (`proxy`), а чипом **`ИИ`** на нужной карточке назначается второй мост (`ai-proxy`).
- **Comss AI Smart DNS:** загрузка `https://ai.comss.one/nodes.json`, объединение с базовыми зонами и пользовательскими доменами, опциональная блокировка QUIC (UDP/443) для AI-доменов.
- **Пинг и реальная диагностика:** параллельный TCP-пинг профилей (до 12 потоков) + проверка туннеля: HTTP 204 RTT (`gstatic.com`), страна в `policies.google.com/terms?hl=en`, доступность `generativelanguage.googleapis.com/v1beta/models` и `gemini.google.com/app`, а также `chatgpt.com/cdn-cgi/trace`.
- **Наблюдаемость:** предпросмотр сгенерированного JSON-конфига `sing-box` и живой лог внутри приложения.

## Режимы работы

| Режим | Требования | Как работает | Слот `VpnService` |
| --- | --- | --- | --- |
| `APatch Full TPROXY` | Root (APatch / `su`) | Весь трафик и DNS идут через `sing-box` `tproxy-in` (порт `12345`) | Свободен |
| `APatch Split` | Root (APatch / `su`) | При отключённом встроенном профиле обрабатывает только DNS / Comss AI, исключая UID внешнего `llc.itdev.incy` | Свободен для внешнего VPN |
| `VpnService` | Без root | `tun0` через `hev-socks5-tunnel` → локальный `mixed-in` (`127.0.0.1:10808`) | Занят DualHop |

По умолчанию включён режим `AUTO` (`APATCH_TPROXY` при наличии root с автоматическим переходом на `VpnService`).

## Быстрый старт

1. Установите APK (`app-debug.apk` или свою release-сборку) на устройство Android 10+ (`arm64-v8a`).
2. Если используете APatch — выдайте приложению root-доступ в менеджере APatch (без root автоматически сработает `VpnService`).
3. Откройте вкладку **Профили** → вставьте URI, ссылку подписки или JSON (при необходимости включите отправку HWID) → нажмите импорт.
4. Выберите рабочий основной узел (например, LTE-обход), при необходимости отметьте второй узел чипом **`ИИ`**, нажмите **Подключить** на главной и проверьте доступность Gemini/ChatGPT кнопкой диагностики.

## Сборка из исходников

**Требования:** JDK 17, Android SDK (`platforms;android-34`, `build-tools;34.0.0+`), архитектура `arm64-v8a`.

1. Подготовьте Git, Python 3, Go 1.26.12 и Android NDK 26.1.10909125 в Android SDK (`ANDROID_HOME`) либо укажите путь через `ANDROID_NDK_HOME`. Скрипт собирает sing-box из фиксированной ревизии для ARM64, проверяет выравнивание сегментов ELF на 16 КБ и сверяет SHA-256 готового AAR hev. Бинарные файлы в Git не хранятся.

   **Windows (PowerShell):**
   ```powershell
   .\scripts\fetch-deps.ps1
   ```

   **Linux / macOS:**
   ```bash
   ./scripts/fetch-deps.sh
   ```

2. Запустите тесты и соберите debug APK:

   **Windows (PowerShell):**
   ```powershell
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```

   **Linux / macOS:**
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```

   Готовый файл: `app/build/outputs/apk/debug/app-debug.apk`

   Установка по ADB:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## Обновление и поддержка

В «Настройки → О приложении» проверка выполняется по нажатию. Нужен публично доступный стабильный релиз в `tokyo-ing/DualHop` с тегом `vX.Y.Z`, файлом `DualHop-vX.Y.Z-arm64-debug.apk` и SHA-256 в метаданных GitHub. Увеличивайте `versionCode` и `versionName`, сохраняйте идентификатор пакета и прежний ключ подписи. Не добавляйте ключ подписи в репозиторий.

Android запросит разрешение на установку из DualHop и подтверждение обновления. Профили хранятся локально. Не удаляйте приложение при ошибке подписи. Перед сменой устройства сохраните исходные ключи отдельно.

Кнопка «Угостить кофе» открывает [страницу разовой поддержки на Boosty](https://boosty.to/tokyoing/donate) напрямую, без запроса к GitHub.

## Структура проекта

```text
app/src/main/java/com/comssincy/app/
├── MainActivity.kt               # Состояние UI, автопереподключение при смене настроек/цепочки
├── core/
│   ├── ConnectionController.kt   # Оркестрация режимов AUTO / APatch TPROXY / VpnService
│   ├── HybridVpnService.kt       # Non-root fallback: TUN + hev-socks5-tunnel
│   ├── ProfilePinger.kt          # Конкурентный TCP-пинг профилей
│   ├── RootTProxyManager.kt      # APatch su, iptables, ip rule и tail лога sing-box
│   └── SingBoxConfigGenerator.kt # Генерация конфига sing-box 1.14 (включая ai-proxy detour)
├── data/
│   ├── ComssRepository.kt        # Загрузка nodes.json, правила доменов и диагностика
│   ├── ProfileParser.kt          # Парсер URI/подписок/sing-box/Xray JSON + HWID-заголовки
│   └── SettingsStore.kt          # Хранение настроек и профилей в SharedPreferences
├── model/Models.kt               # Модели данных и конфигурации
└── ui/
    ├── AppScreen.kt              # Jetpack Compose UI (Главная / Профили / Настройки)
    └── Theme.kt                  # Тёмная тема Material 3
scripts/
├── fetch-deps.ps1                # Загрузка и проверка sing-box / hev-socks5-tunnel (Windows)
└── fetch-deps.sh                 # То же для Linux / macOS
docs/
└── ARCHITECTURE.md               # Подробное описание маршрутизации, fwmark и ограничений
```

Подробности устройства туннеля, правил `iptables` и DNS — в [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Ограничения и лицензии

- Поддерживается только `arm64-v8a`, `minSdk = 29` (Android 10+), `targetSdk = 34`.
- Стратегия DNS зафиксирована на `ipv4_only` для предсказуемой маршрутизации в мобильных сетях.
- Исходный код **DualHop** распространяется под лицензией **MIT** — см. [LICENSE](LICENSE).
- Сторонние бинарные зависимости, загружаемые скриптами `scripts/fetch-deps.*` во время сборки, имеют собственные лицензии (при распространении готовых APK необходимо их соблюдать):
  - `sing-box` `v1.14.10` (`SagerNet/sing-box`) — **GPL-3.0-or-later**
  - `hev-socks5-tunnel` `2.21.0` (`heiher/hev-socks5-tunnel`) — **MIT**
