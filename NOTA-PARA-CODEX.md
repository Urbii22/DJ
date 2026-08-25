# Nota de traspaso: convergencia de las dos capas de stems

**Fecha:** 2026-08-25 · **Autor:** Claude (sesión de reproducción de stems)
**Contexto:** en este working tree han trabajado DOS sesiones en paralelo sin commitear.
Todo compila y los tests JVM pasan (`:app:assembleDebug` y unit tests verdes; APK debug
instalada en el dispositivo del usuario), pero hay una convergencia pendiente que hay que
resolver antes de consolidar commits.

## Qué hizo cada sesión

### Sesión A — reproducción de stems (esta nota)

Objetivo del usuario: mashups por stems (Married Life + Atlantis + techno), 2 decks × 4 capas.
Los stems se generan en el PC con Demucs (`C:\Users\aloan\stems`, fuera del repo) y se copian
al móvil. NO hay API cloud ni inferencia móvil.

- `audio/api/AudioEngine.kt`: `EngineSource.Stems`, `ContinuousParameter.DECK_{A,B}_STEM_*`
  (ids JNI 10..17), `stemGainParameter()`, `DeckSnapshot.hasStems` + `stemGains`.
- `audio/engine/src/main/cpp/native_audio_engine.cpp`: **ABI JNI v2**. `DeckUnit` con 1 slot
  (original) o 4 (stems), consumo all-or-nothing en el callback, ganancia por stem con
  smoothing, presets resueltos en el engine, `nativePrepareStems`, `DeckSnapshotWire` de
  40 → 64 bytes (`hasStems`, `presetOrdinal`, `stemGains[4]`), waveform = pico de las 4 capas.
- `audio/engine/.../NativeAudioBridge.kt` y `NativeAudioEngine.kt`: espejo Kotlin del ABI v2
  (`ABI_VERSION = 2`, `SNAPSHOT_BYTES = 144`).
- `app/.../StemSetStore.kt` (**nuevo**): almacén filesystem-first. Sets en
  `filesDir/stems/<nombre>/{vocals,drums,bass,other}.<ext>` y `getExternalFilesDir("stems")`
  (para `adb push`). Importación SAF (OpenDocumentTree) con temporales + rename atómico.
  `TrackId` estable por nombre con bit 40 como namespace. Tests en
  `app/src/test/.../StemSetStoreTest.kt`.
- `app/MainActivity.kt`: `AppContainer.{stemSets, refreshStemSets, importStemSets,
  loadStemSetToDeck}`, launcher SAF, wiring a LIBRARY y STEMS; `FakeAudioEngine` demo con
  stems.
- `feature/library/CompactLibraryScreen.kt`: sección "STEMS IMPORTADOS" + botón
  IMPORTAR STEMS.
- `feature/mixer/CompactStemsScreen.kt`: reescrita con estado real (vacío/cargando/sin
  stems/error), toggle y slider de ganancia por stem, presets contra estado confirmado.
  `MixerViewModel.setStemGain/toggleStem`.
- ADR: `docs/adr/ADR-0006-stems-externos-reproduccion-abi-v2.md`.

### Sesión B — persistencia y análisis (trabajo detectado, no es mío)

- `core/model/PreparedStemModels.kt`, `core/database/{PreparedSetDao, PreparedSetEntity,
  PreparedStemStore, DjDatabaseMigrations}.kt`, schema Room v2 + tests de migración
  (`ADR-0005-prepared-stem-set-persistence.md`): prepared sets identificados por
  `sourceHash + pipelineId`, con checksums y estados PENDING/READY/INVALID.
- `prep/analysis/*`: análisis de tempo (SpectralFluxTempoAnalyzer, OnsetEnvelope...).
- `feature/mixer/MixerTrackPicker.kt` + cambios en MixerScreen/MixerControlState.
- Otro `ADR-0004-dj-eq-tres-bandas.md` (por eso el mío es 0006).

## El conflicto a resolver

Hay **dos identidades y dos almacenes de stems** que deben converger en uno:

| | Sesión A (StemSetStore) | Sesión B (PreparedStemStore) |
|---|---|---|
| Fuente de verdad | Filesystem (escaneo por convención de nombres) | Room (`prepared_sets` + assets con checksum) |
| Identidad | Hash del nombre de carpeta, bit 40 de namespace | `sourceHash + pipelineId` |
| Estado | Existe/no existe | PENDING/READY/INVALID validado |
| Lo usa | El engine YA reproduce estos sets | Nadie lo consume aún (capa de datos) |

**Dirección recomendada** (coherente con `docs/architecture.md` §7.2 y AGENTS §6):
1. Mantener `StemSetStore.importFromTree`/escaneo como *import path*, pero al terminar la
   copia registrar el set en `PreparedStemStore` (calcular checksums, sample rate y frame
   count en la validación) y marcar READY solo tras validar los 4 assets.
2. `loadStemSetToDeck` debe pasar a leer de `PreparedStemStore` (re-verificando el
   filesystem antes de cargar) y conservar `EngineSource.Stems` tal cual — el contrato del
   engine no necesita cambios para esto.
3. Identidad: si el usuario también tiene el original importado, ligar el set a su
   `sourceHash`; si solo existen los stems (caso mashup actual), conservar el id por nombre
   como fallback documentado o introducir un `pipelineId = "external-demucs"` con
   `sourceHash` sintético. Decidirlo con ADR corto que actualice ADR-0005/0006.
4. No romper el ABI v2: cualquier cambio de wire requiere bump + ADR.

## Pendientes conocidos (aparte de la convergencia)

- **Bug preexistente** en `DeckDecoder::processOutput`: con el deck en pausa larga y el ring
  lleno, el worker sigue decodificando y descarta frames (salto al reanudar). Hay un chip de
  tarea creado; el arreglo va en el worker (esperar cuando `!playing_` y ring lleno), nunca
  en el callback.
- Validación auditiva en dispositivo real del lockstep de 4+4 decoders (gates de AGENTS §4:
  xrun 0, callback p99 < 50 % deadline) — solo está validado por construcción.
- Iteración 3 del roadmap del usuario: control de tempo/time-stretch para cuadrar el mashup
  (Married Life es rubato; el sync automático no aplica).
- `feature/mixer/StemsScreen.kt` (variante no compacta) sigue siendo maqueta; el shell usa
  `CompactStemsScreen`. Decidir si se actualiza o se elimina.

## Cómo verificar el estado actual

```
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :feature:mixer:testDebugUnitTest :feature:library:testDebugUnitTest :core:model:test :domain:test
```

Flujo de usuario end-to-end: `SEPARAR STEMS.bat` (PC) → `COPIAR AL MOVIL.bat` (adb, o
Descargas + IMPORTAR STEMS con SAF) → LIBRARY → sección STEMS IMPORTADOS → A/B → STEMS.
