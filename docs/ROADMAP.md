# План обновления DualHop v2.2.0

По итогам живого тестирования **DualHop v2.1.0** на реальном устройстве (**OnePlus 15, Android 17 / API 37, APatch Root `TPROXY`**) по Wi-Fi и мобильной сети (IPv4-only LTE с белыми списками).

## Задачи

### 1. `[P0][bug]` Обработка неподдерживаемого транспорта `xhttp` / `splithttp`
- **Файлы:** `app/src/main/java/com/comssincy/app/data/ProfileParser.kt` (`addUriTransport`, `applyXrayStreamToSingBox`), `app/src/main/java/com/comssincy/app/ui/AppScreen.kt`, `app/src/test/java/com/comssincy/app/ProfileParserTest.kt`.
- **Проблема:** `sing-box 1.14.10` не поддерживает Xray-транспорт `xhttp` (`mode=packet-up`). Сейчас парсер игнорирует неизвестный `type` и молча превращает профиль в обычный TCP+TLS, что даёт `TLS connect error: WRONG_VERSION_NUMBER` / `tls: first record does not look like a TLS handshake` и таймаут диагностики.
- **Решение:** Явно распознавать неподдерживаемые транспорты (`xhttp`, `splithttp`, `kcp`, `mkcp`), не превращать их молча в TCP, помечать/пропускать с понятным сообщением пользователю при импорте и подключении. Покрыть unit-тестами.

### 2. `[P1][enhancement]` Защита от утечек и обхода IPv6 в `APatch TPROXY`
- **Файлы:** `app/src/main/java/com/comssincy/app/core/RootTProxyManager.kt` (`buildIptablesStartScript`, `stop`), `app/src/test/java/com/comssincy/app/ReliabilityTest.kt`.
- **Проблема:** Сейчас настраивается только IPv4 (`iptables`), но не `ip6tables`. В сетях с глобальным IPv6 трафик и DNS по IPv6 пойдут мимо `TPROXY`.
- **Решение:** Добавить правила `ip6tables` (минимально — `REJECT`/`DROP` глобального исходящего IPv6 с теми же исключениями UID и `BYPASS_MARK` для чистого fallback на IPv4, либо полноценный `ip6tables TPROXY` + `ip -6 rule` на порт `tproxy-in`). Гарантировать полную очистку правил в `stop()` и покрыть unit-тестами.

### 3. `[P1][ui]` Исправление обрезки блока «Диагностика» на Главной при 2-хоповом мосте
- **Файлы:** `app/src/main/java/com/comssincy/app/ui/AppScreen.kt` (`HomeTab`).
- **Проблема:** На экране `1272×2772` при активном 2-хоповом мосте карточка «Маршрут» опускает кнопку «Проверить Gemini и ChatGPT» / «Повторить проверку» и первую строку результата к краю нижней панели навигации — без прокрутки они частично обрезаются.
- **Решение:** Уплотнить вертикальные отступы верхнего блока и карточки «Маршрут», добавить автопрокрутку к блоку результата после запуска диагностики.

### 4. `[P2][maintenance]` Убрать deprecated-опцию `strategy` в DNS-правилах (`sing-box 1.14+`)
- **Файлы:** `app/src/main/java/com/comssincy/app/core/SingBoxConfigGenerator.kt`, `app/src/test/java/com/comssincy/app/SingBoxConfigGeneratorTest.kt`.
- **Проблема:** `sing-box 1.14.10` логирует предупреждение: `Legacy strategy DNS rule action option is deprecated in sing-box 1.14.0 and will be removed in sing-box 1.16.0`.
- **Решение:** Удалить `strategy` из объектов `dns.rules` (перейти на схему, совместимую с `sing-box 1.14–1.16`), проверить конфиг через `libsingbox.so check` и обновить unit-тесты.

## Чек-лист QA перед релизом `v2.2.0`
- [ ] Сравнить стабильность `Reality` и `WS` на мобильной сети с белыми списками (на `WS` наблюдались периодические таймауты 10–15 с на `ai-proxy` для Google/Gemini).
- [ ] Проверить режим `VpnService` (non-root) на реальном устройстве.
- [ ] Проверить работу и отсутствие утечек в сети с активным глобальным IPv6.
- [ ] Проверить встроенную диагностику и вёрстку экрана Главной с активным 2-хоповым мостом без обрезки элементов.