# Security and privacy

Please report against the latest stable build or a specific commit. Older debug builds have no promised patch schedule.

## Private reporting

If **Security → Report a vulnerability** is available on GitHub, use it for a private report. Otherwise open an issue asking the maintainer to arrange a private channel. Include no technical details of a sensitive problem in that public request. Do not post live credentials or personal data, even in a private report.

Include the version, Android API level, engine, expected behavior, observed impact and a minimal example using invented data. Coordinate disclosure with the maintainer.

## Trust boundaries

- Profiles, subscription URLs, generated JSON, screenshots and logs may reveal tokens, endpoints or device data. Settings are stored in app-private preferences. App-private storage is not a separate encrypted vault.
- Use trusted HTTPS subscriptions. Optional HWID headers are off by default. Network diagnostics contact external services and reveal the outgoing IP to them.
- APatch grants privileged access. Release 2.1.0 only configures IPv4. The proposed IPv6 rejection rule covers 2000::/3 for included apps and needs dual-stack device testing. It does not tunnel IPv6. Do not assume fail-closed routing during a disconnect.
- Install updates from the project releases. Investigate signature mismatches before replacing an installation. Never upload keystores or signing configuration.

## Для русскоязычных пользователей

Если доступна кнопка **Report a vulnerability**, отправь отчёт через неё. Иначе попроси автора в Issues организовать закрытый канал без публикации деталей проблемы. Удали из примеров реальные адреса, ключи, ссылки подписок, HWID и личные данные. Если токен уже попал в открытый доступ, отзови его у поставщика.
