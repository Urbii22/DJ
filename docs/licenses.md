# Dependency and SBOM inventory

This inventory is intentionally small for the offline MVP. Versions are
defined only in `gradle/libs.versions.toml`; this document records the reason
and license gate for each runtime dependency.

| Dependency family | Purpose | License | Distribution note |
|---|---|---|---|
| Kotlin/JVM and Kotlin Android plugins | Strict Kotlin compilation | Apache-2.0 | Build tooling only |
| Android Gradle Plugin | Android packaging/lint | Apache-2.0 | Build tooling only |
| AndroidX Core/Activity/Lifecycle | Android lifecycle and Compose host | Apache-2.0 | Required by Android shell |
| Jetpack Compose/Material 3 and Material Icons Extended | Accessible, icon-led DJ UI | Apache-2.0 | UI only; no audio ownership; version-controlled through the Compose BOM |
| Kotlin Coroutines | Structured state and async contracts | Apache-2.0 | No `GlobalScope` |
| Room runtime | Reserved database boundary | Apache-2.0 | No entities exposed in M01 |
| Google Oboe | Native audio boundary/probe | Apache-2.0 | No product stream is opened in M01 |
| JUnit / AndroidX Test / Espresso | JVM and instrumented tests | EPL-1.0 / Apache-2.0 | Test scope only |

The MVP does not ship model weights, commercial audio, codecs, or a time
stretch library. Native Oboe usage is limited to the compile-time probe until
P01 and the realtime gates are validated on physical devices.

The `licenseInventory` and `sbom` Gradle tasks are the reproducible gates for
this inventory. A release must replace this MVP inventory with generated
notices and a complete SPDX SBOM before distribution.
