# Архитектура DualHop 2.0

## 1. Маршрутизация `Hop 1 → Hop 2`

`SingBoxConfigGenerator` формирует конфигурацию `sing-box` 1.14 без устаревшего Comss Smart DNS:

```mermaid
flowchart LR
    App["Android-приложения"] --> In["mixed-in (127.0.0.1:10808) / tproxy-in (:12345)"]
    In --> Sniff["sniff + hijack-dns + reject :853"]
    Sniff --> Private{"ip_is_private"}
    Private -->|yes| Direct["direct"]
    Private -->|no| Ru{"bypassRuDomains (.ru/.рф)?"}
    Ru -->|yes| RuOut["dns-direct (77.88.8.8) + direct"]
    Ru -->|no| Bridge{"Второй мост (Hop 2)?"}

    Bridge -->|"ALL_TRAFFIC"| AiOut["dns-ai + ai-proxy (detour: proxy)"]
    Bridge -->|"SELECTED_PRESETS (совпадение)"| AiOut
    Bridge -->|"выкл / остальные домены"| MainOut["dns-remote + proxy (Hop 1)"]
    AiOut --> MainOut
```

- **Пресеты доменов (`RoutingRepository`):**
  - `AI_GOOGLE`: `gemini.google.com`, `bard.google.com`, `aistudio.google.com`, `notebooklm.google.com`, `labs.google`, `google.com`, `googleapis.com`, `gstatic.com`, `clients6.google.com`, `antigravity.google`, `chatgpt.com`, `openai.com`, `oaistatic.com`, `oaiusercontent.com`, `claude.ai`, `anthropic.com`, `grok.com`, `x.ai`, `perplexity.ai`, `copilot.microsoft.com`, `cursor.com`, `cursor.sh`, `lmstudio.*`, `anythingllm.com`, `useanything.com`.
  - `MEDIA_SOCIAL`: `youtube.com`, `youtu.be`, `googlevideo.com`, `ytimg.com`, `ggpht.com`, `instagram.com`, `cdninstagram.com`, `facebook.com`, `fbcdn.net`, `x.com`, `twitter.com`, `twimg.com`, `discord.*`, `spotify.com`, `scdn.co`, `tiktok.com`.
  - `RU_DIRECT_SUFFIXES`: `ru`, `rf`, `xn--p1ai`, `su` — при `bypassRuDomains = true` направляются в `dns-direct` и `direct`.
- **DNS:**
  - `dns-direct` (`udp`, `77.88.8.8`, без `"detour": "direct"` — требование `sing-box` 1.14).
  - `dns-remote` (`https`, `1.1.1.1/dns-query`, `detour: "proxy"`).
  - `dns-ai` (`https`, `1.1.1.1/dns-query`, `detour: "ai-proxy"`).
- **Стратегия:** `dns.strategy = "ipv4_only"`.

## 2. Исключения приложений

1. **`RoutingRepository.resolveExcludedPackages(context, settings)`** объединяет:
   - вручную отмеченные пакеты (`excludedAppPackages`);
   - при `bypassRuApps = true` — установленные приложения с launcher-активностью, подходящие под `isRussianApp()` (префикс `ru.` или список известных не-`ru.` банков/сервисов, исключая сам `com.comssincy.app`).
2. **APatch `TPROXY` (`RootTProxyManager`):** UID исключённых приложений добавляются к UID DualHop и пропускаются через `-m owner --uid-owner <uid> -j RETURN` в `COMSS_INCY_FLT` и `COMSS_INCY_OUT`.
3. **`VpnService` (`HybridVpnService`):** пакеты передаются через `EXTRA_EXCLUDED_PACKAGES` и добавляются в `Builder.addDisallowedApplication(pkg)`.

## 3. APatch `TPROXY` и `fwmark`

- Android `netd` использует биты `0..19` (`0x000fffff`). DualHop использует старшие биты с масками:
  - `TPROXY_MARK = 0x1000000` (`--set-xmark 0x1000000/0x1000000`);
  - `ROUTING_MARK = 0x2000000` (`route.default_mark`, только в `APATCH_TPROXY`).
- Цепочки `COMSS_INCY_PRE`, `COMSS_INCY_OUT`, `COMSS_INCY_FLT` сохраняют имена v1.x для чистого отката при обновлении поверх активной сессии.
- Порядок правил:
  1. `COMSS_INCY_PRE`: `RETURN` для пакетов без `TPROXY_MARK` и с `BYPASS_MARK` → `--dport 53` **до** `bypassCidrs` → `bypassCidrs` → `TPROXY` на порт `12345`.
  2. `COMSS_INCY_OUT`: `BYPASS_MARK` и исключённые UID → `--dport 53` **до** `bypassCidrs` → `bypassCidrs` → `MARK --set-xmark`.
- При остановке не вызываются `ip route flush` и `ip rule del pref`; завершение процесса проверяется по `readlink /proc/$pid/exe`.

## 4. Подписки, пинг и диагностика

- **`ProfileParser.importDetailed` / `mergeProfiles`:**
  - Читает `subscription-userinfo` и `profile-title` (включая префикс `base64:`).
  - При повторном обновлении подписки удаляет устаревшие узлы этого `subscriptionUrl`, сохраняет существующие `id` совпадающих профилей (в том числе мигрирует записи v1.2.0 с `subscriptionUrl == null`), не теряя выбранные `Hop 1` / `Hop 2`.
  - `User-Agent: DualHop/2.0`, HWID выключен по умолчанию и передаётся только на исходный HTTPS-origin.
- **`ProfilePinger`:** поддерживает обычный TCP-connect и SOCKS5-проксированный (`127.0.0.1:10808`) режим для измерения пинга кандидатов на `Hop 2` изнутри активного `Hop 1`.
- **`RoutingRepository.runFullDiagnostics`:** проверяет `gstatic.com/generate_204`, `policies.google.com/terms?hl=en` (обновлённый regex для `Country version:</a> ...`), `generativelanguage.googleapis.com/v1beta/models`, `gemini.google.com/app` и `chatgpt.com/cdn-cgi/trace`.
- **`DualHopTileService`:** подписан на `ConnectionController.state`, запускает или останавливает туннель из шторки Android и при необходимости открывает `MainActivity` с `EXTRA_REQUEST_CONNECT` для запроса VPN-разрешения.
