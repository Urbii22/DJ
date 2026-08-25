# Handoff — Función de BPM (M10 baseline, en curso)

Estado a 2026-08-25. Sesión interrumpida por límite; este documento es el punto de reanudación.
Leer antes `AGENTS.md`, `docs/architecture.md` §6.2/§12 y el hito M10 de `docs/implementation_tasks.md`.

## Hecho (compila; tests de analysis en verde)

1. **Modelo de dominio** — `core/model/src/main/kotlin/com/diego/dj/model/TempoModels.kt`
   - `Beatgrid` (tempo constante, fase normalizada, en source frames), `BeatgridOrigin`,
     `TempoConfidence` (LOW nunca habilita sync), `TempoAnalysisState`, `TrackTempo`
     (invalidación por `sourceHash + analysisVersion` → OUTDATED sin borrado), `formatBpm()`.
   - Operaciones de edición manual: `withBpm`, `doubled/halved` (×2/÷2), `shiftedBy`,
     `withDownbeatAt` — todas pasan a origin MANUAL con confidence 1.

2. **Contratos de análisis** — `prep/api/.../TempoAnalysisContracts.kt`
   - `MonoPcmSource` (pull-based, suspend, AutoCloseable), `TempoEstimate`, `TempoAnalyzer`
     (con `analysisVersion`).

3. **Detector** — `prep/analysis/`
   - `OnsetEnvelope.kt`: envolvente por flujo espectral (FFT real propia, Hann, compresión log,
     media móvil), buffers acotados, tope 900 s.
   - `TempoEstimator.kt`: autocorrelación + peine de armónicos + peso perceptual + fase por tren
     de pulsos + corrección de media velocidad (`resolveHalfTempo` vía `offbeatRatio`) +
     confianza (prominencia/fase/consistencia entre mitades).
   - `SpectralFluxTempoAnalyzer.kt`: implementación de `TempoAnalyzer`, `ANALYSIS_VERSION = 1`,
     cancelación cooperativa por bloque.
   - `MediaCodecMonoPcmSource.kt`: MediaExtractor/MediaCodec → mono float, downmix, PCM 16/float,
     guarda anti-bucle (`MAX_IDLE_DRAINS`). Recibe FD ya resuelto (nunca URIs→paths).
   - `AnalysisModule`: factorías `createTempoAnalyzer()` y `openPcmSource(fd, offset, length)`.
   - Tests: `prep/analysis/src/test/.../TempoEstimatorTest.kt` — **7/7 en verde** (incluye el
     caso 174 BPM contra el error de media velocidad).
     Precisión medida: 128/92/124/174/75 BPM → error <0.1%; ruido → confidence ~0.21.

4. **Persistencia Room v3** — `core/database/`
   - `TrackAnalysisEntity.kt` (+ mappers, READY sin grid válido degrada a FAILED),
     `TrackAnalysisDao.kt`, `TrackTempoStore.kt` (interfaz de frontera),
     implementación en `RoomTrackStore` (ahora `TrackStore, PreparedStemStore, TrackTempoStore`).
   - `DjDatabase` versión 2→3, `DjDatabaseMigrations.MIGRATION_2_3` (crea `track_analysis`,
     índice por `source_hash`). Schema `3.json` exportado en `core/database/schemas/`.

5. **Coordinador** — `platform/preparation/.../TempoAnalysisCoordinator.kt`
   - `analyzeIfNeeded(scope, track, force)`, `analyze(track)` serializado con Mutex,
     rollback a NOT_ANALYZED en cancelación (NonCancellable), RUNNING huérfano de crash se
     reanaliza, `saveManualGrid()` sube `gridVersion`.

6. Añadido `testImplementation(junit, coroutines)` a `prep/analysis/build.gradle.kts`.

7. `core/model/src/test/.../BeatgridTest.kt` — **12/12 en verde**. Los tests destaparon y ya
   está corregido: `beatIndexAt` tolera medio frame de redondeo para que
   `frameOfBeat(i)` → `beatIndexAt` haga round-trip exacto.

Build y tests verificados en verde: `:core:model:test :prep:analysis:testDebugUnitTest :platform:preparation:assembleDebug :core:database:assembleDebug`.
JDK: usar `JAVA_HOME="C:\Program Files\Java\jdk-21"` (el 23 por defecto no vale para Gradle/Kotlin aquí).

## Pendiente (en orden sugerido)

1. **Test de migración 2→3**: seguir el patrón de
   `core/database/src/androidTest/.../Migration1To2InstrumentedTest.kt` (usa los schemas de
   `core/database/schemas`). Añadir también DAO test tipo `TrackDaoInstrumentedTest`.
2. **Wiring en `:app`** (`MainActivity.kt`, clase `AppContainer`):
   - `app/build.gradle.kts`: añadir `implementation(project(":platform:preparation"))`.
   - En `AppContainer`: exponer `val tempoStore = trackStore as? TrackTempoStore` y crear
     `TempoAnalysisCoordinator(tempoStore, mediaResolver)` — ojo: `mediaResolver` hoy es local
     al bloque del engine; extraerlo a propiedad. Nota: el resolver hace staging en `cacheDir`
     para fuentes no seekables; vale reutilizar el mismo.
   - Disparar `coordinator.analyzeIfNeeded(...)` tras `loadToDeck`/`loadTrackToDeck` con éxito
     y quizá en la importación de biblioteca. Usar `lifecycleScope`/scope de aplicación, no Main.
3. **UI Mixer** (`feature/mixer/MixerScreen.kt` + `MixerViewModel`):
   - Hoy `bpm = if (loadedTrack == null) design.bpm else "—"` (líneas ~318 y ~605, también
     `CompactStemsScreen.kt:131` y `StemsScreen.kt:112` con literales de mockup).
   - Pasar el `TrackTempo` observado (map trackId→tempo, análogo a `metadataByTrackId`) y mostrar
     `formatBpm(tempo?.displayBpm)`. Marcar confianza LOW visualmente (regla M10: la UI distingue
     confianza baja; SYNC sigue deshabilitado hasta M11).
4. **UI Library** (`feature/library/CompactLibraryScreen.kt` → `toCompactLibraryTrack`, y
   `LibraryScreen.kt`): sustituir `bpm = "—"` por el tempo persistido (pasar mapa de tempos
   desde `MainActivity` vía `container.tempoStore.observeAllTempos()`).
5. **Edición manual / tap BPM (M10)**: UI pendiente por completo. El dominio ya lo soporta
   (`Beatgrid.withBpm/shiftedBy/withDownbeatAt/doubled/halved` + `coordinator.saveManualGrid`).
   Para tap BPM: mediana de intervalos entre taps → `withBpm` + `withDownbeatAt`.
6. **Beats/bars sobre waveform**: usar `Beatgrid.beatFramesUntil(frameCount)` (acotado a 4096)
   proyectado igual que el cursor actual del snapshot. No asignar por frame (regla §8).
7. **Dataset P10 / aceptación M10**: error BPM en dataset real, corrección manual de rechazados,
   documentar en `docs/validation/` (dispositivo, métricas) como en `m06-library-2026-08-23.md`.

## Decisiones tomadas (por si Codex quiere revisarlas)

- Detector propio en Kotlin (sin dependencias nuevas): AGENTS.md prohíbe añadir dependencia sin
  licencia/tamaño/motivo registrados; si se prefiere aubio/QM-DSP, requiere ese registro + ADR.
- Análisis en Kotlin/`prep:analysis` (no C++): está fuera del path realtime; C++ solo posee el
  transporte activo. Si el coste en dispositivo resulta alto, mover a nativo exigiría ADR.
- Rango 60–200 BPM interno del detector; `Beatgrid` acepta 40–250 para edición manual.
- `firstBeatFrame` normalizado a `[0, framesPerBeat)`: la fase es lo persistido, no el primer
  onset audible.
- Falta ADR formal del backend de BPM (arquitectura §"Backend de BPM/beatgrid" lo lista como
  decisión pendiente): escribirlo en `docs/adr/` al cerrar la validación con dataset.
