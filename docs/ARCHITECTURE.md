# Архитектура DualHop

## 1. Маршрутизация и 2-хоповая цепочка

`SingBoxConfigGenerator` формирует конфигурацию `sing-box` 1.14 с разделёнными маршрутами для обычного трафика и AI/Google-доменов:

```mermaid
flowchart LR
    App["Android-приложения"] --> In["mixed-in (127.0.0.1:10808) / tproxy-in (:12345)"]
    In --> Sniff["sniff + hijack-dns + reject :853"]
    Sniff --> Private{"ip_is_private"}
    Private -->|yes| Direct["direct"]
    Private -->|no| Rule{"Домен AI / Google?"}

    Rule -->|"useAiChain = true"| AiDns["dns-ai (DoH 1.1.1.1 via ai-proxy)"]
    Rule -->|"useAiChain = true"| AiOut["ai-proxy (detour: proxy)"]
    AiOut --> Proxy["proxy (основной узел / LTE-обход)"]

    Rule -->|"useDirectComssDns = true"| ComssDns["dns-comss (UDP nodes.json)"]
    ComssDns --> ComssDirect["direct (SNI-прокси Comss)"]

    Rule -->|"остальной трафик"| MainDns["dns-remote (DoH 1.1.1.1 via proxy)"]
    MainDns --> Proxy
```

- **Наборы доменов (`ComssRepository`):**
  - `CORE_AI_SUFFIXES` — зоны, которые обслуживаются DNS-серверами Comss (`85.137.94.105` / `80.74.27.193`) без `DNS REFUSED` (`chatgpt.com`, `openai.com`, `oaistatic.com`, `oaiusercontent.com`, `cursor.com`, `cursor.sh`, `lmstudio.*`, `anythingllm.com`, `useanything.com`), плюс динамические `nrpt`/`nrpt2` из `nodes.json` и пользовательские домены.
  - `GEMINI_AND_AI_PROXY_SUFFIXES` — расширенный список для 2-хоповой цепочки: добавляет `gemini.google.com`, `bard.google.com`, `aistudio.google.com`, `notebooklm.google.com`, `labs.google`, `google.com`, `googleapis.com`, `gstatic.com`, `clients6.google.com`, `antigravity.google`, `claude.ai`, `anthropic.com`, `grok.com`, `x.ai`, `perplexity.ai`, `copilot.microsoft.com`, чтобы приложение Gemini видело единый регион во всех запросах.
- **Очистка и порядок правил:** `ai-proxy` всегда подключается с `"detour": "proxy"`, только если задан валидный профиль, отличный от основного `proxy` и не являющийся заглушкой `0.0.0.0:1`.

## 2. APatch `TPROXY` и совместимость с Android `netd`

Реализация в `RootTProxyManager` спроектирована так, чтобы не конфликтовать со служебными метками Android `netd`.

### Метки `fwmark` и policy routing

Android `netd` использует младшие биты `0..19` (`0x000fffff`). Применение низких меток (например, `255`) приводит к `ENETUNREACH` из-за правила `32000: from all unreachable`.

DualHop использует старшие биты с масками:
- `TPROXY_MARK = 0x1000000` (`16777216`) — пакеты, направляемые в `tproxy-in` через `--set-xmark 0x1000000/0x1000000` (младшие биты `netd` не перезаписываются).
- `ROUTING_MARK = 0x2000000` (`33554432`) — `route.default_mark` для исходящих соединений самого `sing-box`, чтобы избежать петли маршрутизации.

Таблица маршрутизации:
```sh
ip rule add fwmark 0x1000000/0x1000000 table 100 pref 100
ip route add local 0.0.0.0/0 dev lo table 100
```

### Цепочки `iptables` и инварианты порядка правил

1. **`COMSS_INCY_FLT` (`filter / OUTPUT`):**
   - пропуск `BYPASS_MARK` и исключённых UID (UID самого DualHop + UID внешнего `llc.itdev.incy`, определяемый через `<queries>` в `AndroidManifest.xml`);
   - `REJECT` для TCP/UDP `--dport 853` (принудительный откат DoT к обычному DNS:53 для перехвата);
   - опциональный `DROP` для UDP `--dport 443` к IP-адресам SNI-прокси Comss при `blockQuicForAi = true`.
2. **`COMSS_INCY_PRE` (`mangle / PREROUTING`)** и **`COMSS_INCY_OUT` (`mangle / OUTPUT`):**
   - **сначала** `RETURN` для `BYPASS_MARK` (и исключённых UID в `OUTPUT`);
   - **затем** перехват TCP/UDP `--dport 53` **ДО** проверки `bypassCidrs` — это критично для перехвата DNS локального Wi-Fi-роутера (например, `192.168.1.1:53`);
   - **далее** `RETURN` для частных/служебных подсетей (`0.0.0.0/8`, `10.0.0.0/8`, `127.0.0.0/8`, `169.254.0.0/16`, `172.16.0.0/12`, `192.168.0.0/16`, `224.0.0.0/4`, `240.0.0.0/4`);
   - в `splitMode` перехватываются только IP из `resolveAllProxyIps(nodes)` (если `interceptProxyIps = true`), иначе — весь оставшийся TCP/UDP трафик.

### Жизненный цикл и откат

- Перед стартом выполняется `libsingbox.so check -c <config>`.
- Команды запуска в `su -c` разделены переводами строк, а вывод `execRoot` читается в отдельном daemon-потоке во избежание блокировки pipe.
- После старта проверяется живой PID в `singbox.pid`; при любой ошибке на любом шаге выполняется `stop()` с полной очисткой цепочек `COMSS_INCY_*`, правила `pref 100`, таблицы `100` и процесса `libsingbox.so`.

## 3. Конфигурация `sing-box` 1.14

Ключевые особенности `SingBoxConfigGenerator`:
- **DNS-серверы:**
  - `dns-direct` (`udp`, `77.88.8.8`) — используется как `default_domain_resolver`, остаётся доступным в ограниченных LTE-сетях. Поле `"detour": "direct"` намеренно **не задаётся**, так как `sing-box` 1.14 отклоняет `detour` на пустой `direct` outbound.
  - `dns-comss` (`udp`, первый IP из `nodes.json` / fallback `85.137.94.105`) — подключается только в прямом режиме без прокси-цепочки, чтобы избежать 10-секундных таймаутов UDP-DNS через прокси `detour`.
  - `dns-remote` (`https`, `1.1.1.1/dns-query`, `detour: "proxy"`) — общий DNS при активном `proxy`.
  - `dns-ai` (`https`, `1.1.1.1/dns-query`, `detour: "ai-proxy"`) — изолированный DNS для `GEMINI_AND_AI_PROXY_SUFFIXES` в режиме 2-хоповой цепочки.
- **Общие правила маршрутизации:** `action: "sniff"`, `protocol: "dns"` → `hijack-dns`, `port: 853` → `reject`, `ip_is_private: true` → `direct`, при `blockQuicForAi` — `reject` для UDP/443 по активному списку AI-доменов.
- **Стратегия:** `dns.strategy = "ipv4_only"`.

## 4. Fallback без root (`HybridVpnService`)

Когда root недоступен или выбран режим `VPN_SERVICE`:
1. Запускается процесс `libsingbox.so run -c <config>` с локальным `mixed-in` на `127.0.0.1:10808`.
2. Создаётся интерфейс `tun0` (`198.18.0.1/30`, MTU `8500`, `addDisallowedApplication(packageName)`).
3. Поднимается `hev.htproxy.TProxyService` (`hev-socks5-tunnel`), пробрасывающий IPv4/UDP-трафик между `tun0` и `127.0.0.1:10808`.

## 5. Парсер профилей, HWID и диагностика

- **`ProfileParser`:**
  - Перед передачей строки в `java.net.URI` отдельно отрезает `#fragment`, чтобы пробелы и эмодзи в именах узлов не ломали парсинг.
  - Поддерживает `vless://`, `vmess://`, `trojan://`, `ss://`, `hy2://`, Base64- и HTTPS-подписки, нативный `sing-box` JSON и Xray JSON (с извлечением `remarks` и уточнением имён по `tag`/SNI при нескольких outbound).
  - Фильтрует профили-заглушки (`0.0.0.0:1`, пустой сервер или `port <= 1`).
  - При включённом `sendHwid` отправляет честный `User-Agent: ComssIncyAndroid/1.0` и заголовки `x-hwid`, `x-device-os`, `x-ver-os`, `x-device-model`, сформированные из настоящего `Settings.Secure.ANDROID_ID` и системных свойств устройства (без подмены чужого `User-Agent` или идентификаторов).
- **`ComssRepository.runFullDiagnostics(useLocalProxy)`:**
  - При активном подключении ходит через `127.0.0.1:10808` и проверяет:
    1. HTTP 204 RTT (`https://www.gstatic.com/generate_204`);
    2. регион Google (`https://policies.google.com/terms?hl=en`, парсинг `Country version:`);
    3. отсутствие регионального блока на `https://generativelanguage.googleapis.com/v1beta/models` (коды `400/403` без ключа API считаются допустимыми, если нет `User location is not supported`);
    4. загрузку `https://gemini.google.com/app` без редиректов на `/unsupported` или `/faq`;
    5. `https://chatgpt.com/cdn-cgi/trace` (`loc`, `ip`, `colo`).
