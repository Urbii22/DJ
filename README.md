# DJ MVP offline

Aplicación DJ Android nativa, landscape-first y offline, construida con Kotlin,
Compose, Room, C++ y Oboe siguiendo las fronteras de Clean Architecture descritas
en `docs/architecture.md`.

El estado actual incluye transporte de una fuente original mediante NDK Media y
Oboe, waveform derivada del audio con cursor fijo y seek táctil, controles de
mixer compactos y biblioteca SAF persistente con deduplicación por hash y estados
`AVAILABLE`, `MISSING` y `OUTDATED`.

El proyecto sigue siendo un MVP en desarrollo. La separación real de stems,
PFL/USB multisalida, análisis BPM/key y los gates finales de rendimiento todavía
dependen de sus hitos correspondientes. Los fallbacks mantienen reproducción del
original y salida master única.

## Verification

```text
gradlew.bat test
gradlew.bat lint
gradlew.bat assembleDebug
```

The Gradle wrapper and version catalog are part of the repository so these
commands can be reproduced from a clean checkout. Las pruebas instrumentadas y
de audio requieren un dispositivo Android físico conectado. APKs, canciones,
fixtures locales y configuración del SDK no se versionan.
