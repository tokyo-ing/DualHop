# Third-party components

Scope of review on 2027-01-01: declared application dependencies, the JVM test framework and the two native inputs. Versions are taken from [app/build.gradle.kts](app/build.gradle.kts), [the build script](scripts/build-singbox.py) and [the downloader](scripts/fetch-deps.sh).

| Component | Version | License and provenance |
| --- | --- | --- |
| sing-box | 1.14.10 · [pinned source](https://github.com/SagerNet/sing-box/tree/b6687472371b340a3eb800beeba34d899c5df659) | [GPL-3.0-or-later](licenses/GPL-3.0.txt). See the [upstream notice](licenses/sing-box.txt) including the name and association condition. |
| hev-socks5-tunnel AAR | [2.21.0](https://github.com/heiher/hev-socks5-tunnel/tree/2.21.0) | [MIT, copyright 2022 hev](licenses/hev-socks5-tunnel.txt) |
| AndroidX Core, Activity Compose, Lifecycle | 1.13.1, 1.9.3, 2.8.7 | [AndroidX Apache-2.0](https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt) |
| Compose UI, Graphics, Tooling Preview, Material 3, Material Icons Extended | BOM 2024.10.01 | AndroidX Apache-2.0. BOM coordinates versions, not a runtime library. |
| Kotlin stdlib | [2.0.21](https://central.sonatype.com/artifact/org.jetbrains.kotlin/kotlin-stdlib/2.0.21) | Apache-2.0 |
| kotlinx.serialization JSON | [1.7.3](https://github.com/Kotlin/kotlinx.serialization/blob/v1.7.3/LICENSE.txt) | Apache-2.0 |
| kotlinx.coroutines Android | [1.9.0](https://github.com/Kotlin/kotlinx.coroutines/blob/1.9.0/LICENSE.txt) | [Apache-2.0](licenses/Apache-2.0.txt) |
| OkHttp | [4.12.0](https://central.sonatype.com/artifact/com.squareup.okhttp3/okhttp/4.12.0) | Apache-2.0 |
| JUnit, JVM tests only | [4.13.2](https://central.sonatype.com/artifact/junit/junit/4.13.2) | EPL-1.0 |

## Before distributing an APK

The repository MIT license covers original DualHop work. Keep native notices and license texts with the distribution. Provide matching corresponding source for the shipped GPL component, including build scripts, flags and any changes. Verify access from the release page. A tag pointing at this client alone does not establish that the exact source for a shipped binary is available.

Review the resolved Gradle runtime graph, Go modules and third-party code inside the AAR for the actual release. Retain applicable copyright and NOTICE files. This inventory does not certify the contents of prior APKs or the licensing of the combined distribution.

```bash
bash gradlew :app:dependencies --configuration releaseRuntimeClasspath
go version -m app/src/main/jniLibs/arm64-v8a/libsingbox.so
```
