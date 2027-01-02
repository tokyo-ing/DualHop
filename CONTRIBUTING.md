# Contributing to DualHop

Reports and pull requests in English or Russian are welcome.

## Reproduce first

Search existing issues. Include the app version, Android version, ABI, connection mode, network type, steps, expected result and observed result. Use example.org and invented credentials. For sensitive reports follow [SECURITY.md](SECURITY.md).

## Submit a change

1. Branch from main. Keep each change focused and include a regression test when fixing a bug.
2. Follow the [build guide](README.md#build-and-test). Run the two checks below from the root after fetching the AAR.
3. Describe what changed, which checks ran and which device scenarios remain untested. Include redacted screenshots for interface changes.

```bash
python3 -B -m unittest discover -s scripts
bash gradlew :app:testDebugUnitTest
```

CI validates the wrapper, tests the ELF checker, verifies the downloaded AAR and runs JVM tests. It does not sign releases or exercise Android services on a device.

## Device checks before a release

- Build with both native components. Confirm install, connection, disconnect and reconnection on ARM64.
- Check Android VPN with permission granted and denied. On a dedicated APatch device, verify routing cleanup after a failed connection and a normal stop.
- Test IPv4 and dual-stack networks separately. Record any traffic outside the intended route.
- Import a mixed subscription, refresh it twice and verify both selected profiles. Check small screens, large text, landscape and reduced motion.
- Verify update signing continuity and review [third-party notices](THIRD_PARTY_NOTICES.md).

По-русски можно писать и в Issues, и в PR. Укажи версию Android, режим подключения, способ воспроизведения и результаты тестов. Замени реальные адреса и ключи вымышленными.
