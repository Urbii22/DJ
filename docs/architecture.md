# Arquitectura técnica de la aplicación DJ

**Estado:** propuesta definitiva previa a implementación
**Fecha de revisión:** 2026-08-23
**Fuentes de producto:** `docs/plan_implementacion_app_dj.md` y los seis mockups de `docs/mockups/`

## 1. Decisión ejecutiva

La aplicación es técnicamente viable como producto Android nativo, pero no es viable tratar todo el alcance descrito como una única V1 ni prometer separación móvil, PFL multisalida o compatibilidad universal de hardware antes de medirlos.

La arquitectura se fija alrededor de cuatro límites estrictos:

1. Kotlin/Compose gestiona producto, estado observable, datos, permisos y lifecycle.
2. C++ gestiona el transporte activo, decodificación, resampling, DSP, mezcla y Oboe.
3. JNI es un plano de control versionado; nunca transporta audio por callback ni se invoca desde el callback de Oboe.
4. PREP es un pipeline offline reiniciable. El mixer admite stems importados aunque la inferencia móvil no supere sus gates.

El primer producto liberable será un **Core Release**: dos decks, biblioteca local, waveform, transporte, mezcla, stems externos sample-locked y presets ALL/INSTRUMENTAL/ACAPELLA/RHYTHM/DRUMS. La generación de stems en el dispositivo es un capability pack condicionado al benchmark, no una dependencia del motor ni una promesa incondicional de la primera entrega.

## 2. Auditoría de viabilidad

### 2.1 Evaluación por subsistema

| Subsistema | Viabilidad | Riesgo dominante | Decisión |
|---|---|---|---|
| Compose landscape-first | Alta | Densidad real en 360-600 dp de alto | Layout adaptativo por tamaño de ventana; mockups como referencia, no medidas literales |
| Un deck Oboe | Alta | Variabilidad OEM y route changes | Oboe low-latency, sample rate nativo, estado explícito de reapertura |
| Dos decks + DSP | Alta | Deadline del callback y starvation | Un solo callback/master graph, buffers preasignados, decoders adelantados |
| Decodificación MP3/AAC/FLAC/WAV | Alta con matriz de dispositivos | Seek exacto, priming/padding y proveedores SAF | NDK Media en workers C++; staging privado si el FD no es seekable |
| Cuatro stems por deck | Alta con stems preparados | Alineación y presión de I/O | Un reloj de fuente por deck, coordinador multi-stem y validación antes de READY |
| BPM/beatgrid/sync | Media-alta en música de tempo estable | Calidad del análisis automático | Corrección manual obligatoria; tempo constante en Core Release |
| Time stretch/key lock | Media | Calidad, CPU y licencia | Puerto intercambiable; escoger tras prototipo auditivo/técnico/legal |
| Separación móvil | Condicionada | RAM, operadores, calor, tiempo y licencia de pesos | Backend detrás de interfaz; fallback permanente a stems importados |
| PFL/USB multicanal | Condicionada al hardware | Android/OEM puede ignorar la ruta solicitada | Capability detection; Split Cue estéreo primero, USB por perfiles validados |
| Bluetooth | Alta como salida | Latencia acústica variable | Compatible con advertencia; no sirve como gate de respuesta táctil |
| Sampler/recorder/MIDI | Alta por fases | Scope y carga del callback | Se añaden después del núcleo de stems; buses previstos desde el inicio |

### 2.2 Modificaciones necesarias al plan maestro

1. **Separar Core Release de producto completo.** La “V1 pública” del plan agrupa mixer, ML, sampler, recorder, MIDI, routing avanzado, hot cues, slip, key shift y varios FX. Es un programa de releases, no un MVP. `implementation_tasks.md` establece gates acumulativos.
2. **No garantizar inferencia móvil todavía.** ONNX Runtime y LiteRT son candidatos, no una decisión. Un modelo solo entra si supera calidad, licencia, memoria, térmica, almacenamiento y tiempo en la matriz mínima. El flujo con stems externos debe seguir siendo de primera clase.
3. **Cambiar la semántica del reloj.** La posición canónica del deck se expresa en frames de la fuente preparada, no en frames del dispositivo de salida. Así un cambio 44.1/48/96 kHz no cambia cues, beatgrid ni posición. El motor deriva frames de salida mediante una relación racional/fixed-point.
4. **Mover la decodificación activa a C++.** Kotlin entrega un FD duplicable, offset y longitud; C++ usa NDK Media fuera del callback. Esto elimina copias PCM repetidas y llamadas JNI por bloque. Kotlin conserva la resolución de `content://`, permisos y staging.
5. **Tratar `mediaProcessing` como ejecución acotada.** En Android moderno dispone de una cuota total en background y exige parar tras timeout. PREP debe guardar checkpoints por chunk, poder reanudarse y no asumir ejecución indefinida.
6. **Landscape-first, no landscape-only universal.** En Android 16/API 36 las restricciones de orientación se ignoran por defecto en pantallas `sw600dp`; en API 37 desaparece el opt-out. El mixer puede solicitar landscape en teléfonos, pero toda la app debe funcionar en ventanas redimensionables y en ambas orientaciones de pantallas grandes.
7. **PFL es capability-gated.** Un stream Oboe se asocia a un endpoint y la ruta pedida no siempre se respeta. No se promete master por altavoz y cue por Bluetooth/auriculares simultáneamente. Split Cue sobre una salida estéreo es el fallback controlable; USB multicanal requiere validación por interfaz.
8. **Reducir micro-modularización Gradle.** No habrá un módulo por algoritmo, pantalla o efecto. El aislamiento interno C++ y las interfaces Kotlin aportan sustituibilidad sin penalizar configuración/build. Solo se extrae un módulo cuando tiene frontera, pruebas y ciclo de cambio propios.
9. **No reproducir literalmente los mockups.** Son imágenes 1536×864 con seis pantallas: dos variantes de MIXER, STEMS, FX, LIBRARY y EQ. No cubren PREP, SAMPLER, RECORD, estados de error ni ventanas compactas; además la barra inferior cambia entre imágenes. Se define un shell de navegación único y variantes Compact/Medium/Expanded.
10. **Convertir criterios subjetivos en métricas.** “Sin glitches”, “fluido” y “buena calidad” se acompañan de xrun count, deadline p99/peak, frame alignment, jank, memoria, temperatura y protocolo de escucha ciega.

## 3. Alcance arquitectónico

### 3.1 Core Release obligatorio

- Biblioteca local MediaStore/SAF y persistencia Room.
- Dos decks con load, play/pause, cue, seek, gain, pitch, waveform y crossfader.
- Oboe con reapertura ante cambio/desconexión de ruta.
- Master limiter y metering mínimo.
- Carga original y carga de cuatro stems externos validados.
- Presets ALL, INSTRUMENTAL, ACAPELLA, RHYTHM y DRUMS.
- BPM/beatgrid de tempo constante, corrección manual, time stretch y sync si el prototipo selecciona un backend aceptable.
- Sesión recuperable sin autoplay.

### 3.2 Capability packs posteriores o condicionados

- `OnDeviceStems`: solo dispositivos/modelos que superen gates.
- `AdvancedPerformance`: hot cues, quantize, slip, loops extendidos, FX avanzados.
- `SamplerRecording`: sampler, captura y grabación master.
- `ProRouting`: Split Cue, USB multicanal y perfiles certificados.
- `Controllers`: MIDI y perfiles de controladores concretos.

Los packs no cambian el contrato principal del motor. Activan nodos y pantallas ya previstos.

## 4. Vista del sistema y propiedad del estado

```text
Compose UI
   │ intents / StateFlow
   ▼
ViewModel + casos de uso (Kotlin)
   ├──────────────► Repositories ─► Room / MediaStore / SAF / prepared store
   │
   ├──────────────► Playback coordinator / service
   │                         │
   │                         ▼
   │                    AudioEngine API
   │                         │ JNI (control only)
   │                         ▼
   │              C++ engine + NDK Media + DSP
   │                         │
   │                         ▼
   │                       Oboe
   │
   └──────────────► Preparation coordinator
                             ├─ analysis
                             ├─ stem inference backend
                             └─ atomic prepared store
```

| Estado | Autoridad | Réplica permitida |
|---|---|---|
| Transporte activo, frames, loops, DSP, meters | C++ `AudioEngine` | Snapshot de solo lectura en Kotlin |
| Sesión deseada y navegación | Kotlin/domain | Comandos pendientes en engine |
| Tracks, análisis, cues, jobs | Room | UI state derivado |
| URI y permisos persistidos | Kotlin/core-media | FD duplicado de vida acotada en C++ |
| Archivos preparados READY | Prepared store + manifiesto validado | Descriptor inmutable en engine |
| Progreso PREP | Preparation coordinator/Room | Flow para UI/notificación |

No habrá dos fuentes de verdad para loop, sync, stems o FX. La UI muestra el snapshot confirmado por el motor, no asume que un toque ya fue aplicado.

## 5. Módulos Gradle definitivos

```text
:app
:domain
:core:model
:core:common
:core:database
:core:media
:core:designsystem
:audio:api
:audio:engine
:prep:api
:prep:analysis
:prep:stems-external
:platform:playback
:platform:preparation
:feature:mixer
:feature:library
:feature:prep
:feature:settings
```

Tras el spike de ML se añade **uno** de `:prep:stems-onnx` o `:prep:stems-litert` a la distribución standalone. Durante el benchmark pueden existir ambos en una app de laboratorio, nunca obligatoriamente en producción.

| Módulo | Tipo | Responsabilidad | Dependencias permitidas principales |
|---|---|---|---|
| `:app` | Android app | Composition root, navegación, manifest, DI, flags | features, platform, implementations |
| `:domain` | Kotlin/JVM | Casos de uso, políticas de sesión, puertos de repositorio | core:model, core:common, audio:api, prep:api |
| `:core:model` | Kotlin/JVM | IDs, value objects, estados persistibles | ninguna Android |
| `:core:common` | Kotlin/JVM | errores tipados, clock, dispatchers, logging abstractions | ninguna Android |
| `:core:database` | Android library | Room entities/DAO/migrations y mappers | core:model, core:common |
| `:core:media` | Android library | MediaStore, SAF, FD/staging, hashes, prepared store | core:model, core:common |
| `:core:designsystem` | Android Compose | tokens, controles DJ accesibles, previews | core:model |
| `:audio:api` | Kotlin/JVM | `AudioEngine`, comandos, snapshots, capabilities | core:model, core:common |
| `:audio:engine` | Android + CMake | JNI, NDK Media, Oboe, C++ engine/DSP | audio:api, core:common; Oboe |
| `:prep:api` | Kotlin/JVM | jobs, stages, inference/analysis contracts | core:model, core:common |
| `:prep:analysis` | Android/native library | waveform, BPM, grid, loudness, key por fases | prep:api, core:model |
| `:prep:stems-external` | Android library | importar/validar stems generados fuera | prep:api, core:media |
| `:platform:playback` | Android library | foreground service, MediaSession, focus, route capabilities | domain, audio:engine, core:media |
| `:platform:preparation` | Android library | WorkManager/FGS, checkpoints, thermal, storage | domain, prep implementations, database, media |
| `:feature:mixer` | Android Compose | MIXER/STEMS/EQ/FX/SAMPLER/RECORD como superficies de una sesión | domain, audio:api, designsystem |
| `:feature:library` | Android Compose | importar, buscar, preview, load A/B | domain, designsystem |
| `:feature:prep` | Android Compose | cola, detalle, progreso, storage y validación | domain, prep:api, designsystem |
| `:feature:settings` | Android Compose | audio, stems, routing, accesibilidad, diagnóstico | domain, designsystem |

### 5.1 Reglas de dependencia

- Features no dependen de Room, Oboe, JNI, ONNX o LiteRT.
- `:audio:api` y `:prep:api` no dependen de Android para poder usar fakes JVM.
- `:audio:engine` no depende de Compose, Room ni WorkManager.
- `:prep:*` nunca llama a `AudioEngine` desde inferencia; el coordinador pausa/cancela PREP al iniciar playback según política.
- `:core:database` no expone entities fuera del módulo.
- Solo `:app` conoce las implementaciones concretas y configura DI.
- Se añade un módulo únicamente mediante ADR cuando reduce acoplamiento real o tiempo de build/test.

## 6. Arquitectura del motor C++

### 6.1 Componentes

```text
Engine
├─ EngineControlThread
├─ StreamSupervisor
│  └─ OboeOutputAdapter
├─ RealtimeGraph
│  ├─ DeckEngine A
│  ├─ DeckEngine B
│  ├─ SamplerBus (desactivado inicialmente)
│  ├─ Crossfader
│  ├─ CueBus
│  ├─ MasterBus / Limiter
│  └─ RecordTap
├─ DeckDecodeCoordinator A/B
│  ├─ NdkMediaDecoder original, o
│  ├─ 4 × NdkMediaDecoder stem
│  ├─ source resamplers
│  └─ aligned ring buffers
├─ RecorderWriter (posterior)
└─ MetricsStore
```

### 6.2 Dominios temporales

- `SourceFrame`: posición canónica en el sample rate del original o del set preparado.
- `BeatTime`: beat/bar calculado contra el beatgrid versionado.
- `EngineFrame`: frame entregado al stream Oboe actual.
- `PresentationTime`: estimación acústica solo para UI/diagnóstico; nunca gobierna sync.

`DeckTimeline` conserva `SourceFrame` en fixed-point para ratios no enteros. Los cuatro stems de un set tienen el mismo sample rate y frame count. El time stretcher consume fuente y produce engine frames; cambiar de salida reconstruye resamplers, no reescribe cues ni beatgrid.

El vertical slice M03/M07 implementa esta semántica para una fuente original: `DeckSnapshot` publica `sourceFrame`, `sourceFrameCount`, `sourceSampleRate`, `loadState` y una waveform acotada. La waveform es una vista derivada fuera del callback; no sustituye al timeline ni se usa como fuente de verdad.

### 6.3 Orden de señal inicial

```text
Original OR sum(Vocals, Drums, Bass, Music)
  → headroom trim
  → time stretch / key lock
  → advanced EQ (bypass en Core)
  → DJ EQ 3 bandas
  → FX rack (bypass en Core)
  → channel gain / meter pre-fader
  → PFL tap
  → channel fader
  → equal-power crossfader
  → sampler bus
  → master gain
  → true-peak-aware protective limiter
  → master meter
  → output + record ring
```

La posición PFL y del recorder se fija en código y documentación; no se duplican ramas DSP innecesarias.

### 6.4 Reglas realtime no negociables

En `onAudioReady` no se permite:

- heap allocation/deallocation;
- JNI, Java/Kotlin, logging o excepciones;
- file/network I/O;
- mutex, condition variable, sleep o espera;
- creación/destrucción de codecs, streams o graphs;
- trabajo con duración dependiente del tamaño de archivos.

Se permite únicamente lectura de memoria preasignada, atomics wait-free probados, SPSC queues, DSP acotado y escritura del buffer de salida. Cada nodo declara coste máximo, memoria, latencia y política de bypass.

### 6.5 Comandos y publicación de estado

- Comandos discretos (`Play`, `Pause`, `Seek`, `CommitLoad`, `SetLoop`, `TriggerCue`) entran en una SPSC/MPSC acotada y preasignada.
- Parámetros continuos (`Gain`, `Crossfader`, `StemGain`, `FxAmount`) se publican en slots atómicos con `sequence`; el motor aplica solo el más reciente y suaviza cambios.
- Cargas y graph rebuild se preparan en control/decode threads y se confirman en un límite de bloque mediante snapshot inmutable.
- Eventos y métricas salen a un buffer acotado; Kotlin los drena a 20-30 Hz. Los meters se muestrean, no generan un evento por frame.

### 6.6 Apertura y recuperación de salida

Estado:

```text
CLOSED → OPENING → PREFILLING → RUNNING
   ↑         ↓          ↓           ↓
   └──── FAILED ← RECONFIGURING ← DISCONNECTED
```

Se solicita low latency y exclusive, pero se aceptan los valores efectivos que devuelva el sistema. No se fija sample rate ni frames por callback antes de abrir. Tras desconexión, un thread no realtime cierra/reabre, reconstruye conversión, hace prefill y aplica fade-in. El test registra device id solicitado/efectivo, API, sharing mode, performance mode, sample rate, burst, buffer y xrun count.

## 7. Fuentes de medios y almacenamiento

### 7.1 Apertura de una pista

1. Kotlin resuelve `content://` con `ContentResolver`.
2. `SeekableSourceResolver` abre `AssetFileDescriptor` y verifica seekability/longitud.
3. Si el proveedor expone pipe, longitud desconocida o seek defectuoso, se copia a un archivo privado temporal/persistente fuera de playback.
4. Kotlin pasa FD, offset, length y metadatos al puente.
5. C++ duplica el FD antes de que Kotlin cierre el descriptor original.
6. `AMediaExtractor`/`AMediaCodec` decodifican en worker threads; el callback solo consume ring buffers.

Nunca se deriva una ruta física desde una URI. Los ficheros importados se consideran no confiables y se validan por MIME real, duración, canales, sample rate, tamaño y decode probe.

### 7.2 Prepared store

```text
files/prepared/{sourceHash}/{pipelineId}/
├─ manifest.json.tmp
├─ vocals.flac.tmp
├─ drums.flac.tmp
├─ bass.flac.tmp
├─ other.flac.tmp
├─ waveform.bin.tmp
└─ beatgrid.bin.tmp
```

Commit:

1. escribir y `fsync` de outputs temporales;
2. volver a abrir/decodificar y validar sample rate, canales, frame count, checksum y alineación;
3. renombrar outputs en el mismo filesystem;
4. escribir/renombrar manifest final;
5. transacción Room a READY.

El manifest contiene `schemaVersion`, `sourceHash`, backend/modelo/pesos/licencias, parámetros, sample rate, frame count, priming/padding, checksums y timestamps. `cacheDir` solo contiene material regenerable. LRU nunca elimina tracks cargados, pinned o usados por un job.

## 8. Contratos Kotlin

Los siguientes contratos son normativos; pueden crecer de forma compatible, pero no deben filtrar detalles JNI a features.

```kotlin
@JvmInline value class TrackId(val value: Long)
enum class DeckId { A, B }
enum class Stem { VOCALS, DRUMS, BASS, OTHER }

sealed interface EngineSource {
    val trackId: TrackId

    data class Original(
        override val trackId: TrackId,
        val mediaToken: MediaToken,
        val sourceSampleRate: Int?,
    ) : EngineSource

    data class PreparedStems(
        override val trackId: TrackId,
        val setId: String,
        val sources: Map<Stem, MediaToken>,
        val sampleRate: Int,
        val frameCount: Long,
        val manifestChecksum: String,
    ) : EngineSource
}

sealed interface AudioCommand {
    val commandId: Long
    data class Play(override val commandId: Long, val deck: DeckId) : AudioCommand
    data class Pause(override val commandId: Long, val deck: DeckId) : AudioCommand
    data class Seek(override val commandId: Long, val deck: DeckId, val sourceFrame: Long) : AudioCommand
    data class SetCue(override val commandId: Long, val deck: DeckId, val sourceFrame: Long) : AudioCommand
    data class ApplyStemPreset(override val commandId: Long, val deck: DeckId, val preset: StemPreset) : AudioCommand
}

interface AudioEngine {
    val snapshots: StateFlow<EngineSnapshot>
    val events: Flow<EngineEvent>
    val capabilities: StateFlow<AudioCapabilities>

    suspend fun prepare(deck: DeckId, source: EngineSource): Result<PreparedLoad>
    fun commit(prepared: PreparedLoad): CommandReceipt
    fun submit(command: AudioCommand): CommandReceipt
    fun setParameter(parameter: ContinuousParameter, value: Float, sequence: Long): Boolean
    suspend fun selectOutput(preference: OutputPreference): Result<Unit>
    suspend fun close()
}
```

`MediaToken` es opaco para features. `:platform:playback` lo resuelve a `NativeMediaDescriptor`; no se persisten integers de FD.

```kotlin
data class NativeMediaDescriptor(
    val fd: ParcelFileDescriptor,
    val offset: Long,
    val length: Long,
    val seekable: Boolean,
)

interface StemInferenceEngine {
    val descriptor: InferenceBackendDescriptor
    suspend fun separate(
        source: PreparedPcmSource,
        request: StemRequest,
        checkpoint: StemCheckpoint?,
        progress: suspend (StemProgress) -> Unit,
    ): StemInferenceResult
    suspend fun cancel(jobId: Long)
}

interface PreparedStore {
    suspend fun begin(spec: PreparedSetSpec): PendingPreparedSet
    suspend fun validate(pending: PendingPreparedSet): ValidationReport
    suspend fun commit(pending: PendingPreparedSet): PreparedSet
    suspend fun abort(pending: PendingPreparedSet)
}
```

Todos los errores cruzan las capas como códigos tipados (`UnsupportedFormat`, `PermissionLost`, `DecoderFailure`, `QueueFull`, `RouteRejected`, `OutOfStorage`, `ThermalPause`, etc.); no se usa texto de excepción como lógica.

## 9. Contrato JNI

### 9.1 Principios

- Un único objeto Kotlin interno, `NativeAudioBridge`, carga `libdj_audio.so`.
- El motor se identifica con un `Long` handle validado en cada entrada.
- No se guarda `JNIEnv*` entre threads ni referencias a Activity/Context en C++.
- No hay callbacks Java desde threads nativos. Kotlin consulta snapshots/eventos con buffers directos.
- Los structs binarios tienen `abiVersion`, `structSize` y endianness conocida.
- Los métodos que aceptan FD duplican el descriptor en C++ antes de retornar éxito.
- Toda función devuelve status/cantidad; el error detallado se obtiene como evento tipado.

### 9.2 Superficie JNI v1

```kotlin
internal object NativeAudioBridge {
    external fun create(config: ByteBuffer): Long
    external fun destroy(handle: Long)

    external fun prepareOriginal(
        handle: Long, requestId: Long, deck: Int,
        fd: Int, offset: Long, length: Long,
        source: ByteBuffer,
    ): Int

    external fun prepareStems(
        handle: Long, requestId: Long, deck: Int,
        fds: IntArray, offsets: LongArray, lengths: LongArray,
        source: ByteBuffer,
    ): Int

    external fun enqueueCommand(handle: Long, command: ByteBuffer): Int
    external fun setParameter(
        handle: Long, parameterId: Int, value: Float, sequence: Long,
    ): Int

    external fun readSnapshot(handle: Long, destination: ByteBuffer): Int
    external fun drainEvents(handle: Long, destination: ByteBuffer, capacity: Int): Int
    external fun requestOutput(handle: Long, deviceId: Int): Int
    external fun getDiagnostics(handle: Long, destination: ByteBuffer): Int
}
```

`prepare*` es asíncrono: el retorno solo confirma validación/encolado. Un evento `LoadPrepared` o `LoadFailed` completa la operación. `commit` genera un comando separado para evitar que la UI active una fuente parcialmente preparada.

La implementación JNI v1 del vertical slice conserva los mismos principios con buffers directos versionados: `SourceWire` (24 bytes), `CommandWire` (40 bytes), snapshot de dos decks (96 bytes) y waveform (24 bytes de cabecera + 1024 niveles). El padding binario forma parte del `structSize`; Kotlin debe consumir cada struct exactamente una vez. La decisión está registrada en `docs/adr/ADR-0002-source-frame-native-transport.md`.

### 9.3 Frecuencias máximas de cruce

| Flujo | Frecuencia objetivo |
|---|---:|
| Comandos discretos | según interacción, queue acotada |
| Sliders/knobs coalescidos | máximo 60 Hz por parámetro |
| Snapshot de transporte/UI | 20-30 Hz |
| Meters | 20-30 Hz, bloque agregado |
| Diagnóstico pesado | 1 Hz o bajo demanda |
| PCM | nunca por JNI |

## 10. API C++ interna

JNI adapta a una API C++ testeable sin Android salvo en adapters:

```cpp
namespace dj {

using EngineHandle = uint64_t;
enum class DeckId : uint8_t { A, B };

struct MediaFd {
  UniqueFd fd;
  int64_t offset;
  int64_t length;
};

struct PreparedSource {
  DeckId deck;
  SourceMetadata metadata;
  std::variant<OriginalDescriptor, StemSetDescriptor> descriptor;
};

class IAudioSink {
 public:
  virtual ~IAudioSink() = default;
  virtual Status open(const OutputRequest&) = 0;
  virtual Status start() = 0;
  virtual Status stop() = 0;
  virtual OutputConfiguration configuration() const = 0;
};

class IDecoder {
 public:
  virtual ~IDecoder() = default;
  virtual DecodeFormat format() const = 0;
  virtual DecodeResult decode(std::span<float> destination) = 0;
  virtual Status seek(SourceFrame frame) = 0;
};

class ITimeStretchProcessor {
 public:
  virtual ~ITimeStretchProcessor() = default;
  virtual void setTempoRatio(float ratio) noexcept = 0;
  virtual void setPitchScale(float scale) noexcept = 0;
  virtual ProcessResult process(AudioBlock input, AudioBlock output) noexcept = 0;
  virtual void reset() noexcept = 0;
  virtual uint32_t latencyFrames() const noexcept = 0;
};

class Engine {
 public:
  Status prepare(PreparedSource&& source, RequestId request);
  bool enqueue(const Command& command) noexcept;
  bool setParameter(ParameterId id, float value, uint64_t sequence) noexcept;
  Snapshot snapshot() const noexcept;
  size_t drainEvents(std::span<EngineEvent> output) noexcept;
  Diagnostics diagnostics() const noexcept;
};

}  // namespace dj
```

`OboeAudioSink` y `NdkMediaDecoder` son adapters Android. El transporte, curvas, EQ, crossfader, limiter, queues y graph se prueban en host con sinks/decoders deterministas.

## 11. PREP, WorkManager y proceso

### 11.1 Máquina de estados

```text
QUEUED → STAGING → DECODING → ANALYZING → SEPARATING
       → WRITING → VALIDATING → COMMITTING → READY

Desde cualquier etapa activa:
→ PAUSED_PLAYBACK | PAUSED_THERMAL | PAUSED_SYSTEM
→ WAITING_STORAGE | CANCELLED | FAILED_RETRYABLE | FAILED_FINAL
```

Cada transición se persiste con `jobVersion` y checkpoint. Cancelar es cooperativo por chunk y deja el store sin manifiesto READY.

### 11.2 Estrategia de ejecución

- WorkManager mantiene intención/cola y reintentos, no el audio realtime.
- Una acción explícita inicia el foreground service `mediaProcessing` para trabajo largo.
- El servicio contabiliza su presupuesto, implementa `onTimeout`, hace checkpoint y se detiene dentro del plazo.
- Solo un job pesado simultáneo; playback gana memoria/CPU y pausa inferencia.
- El spike decide si inferencia se mueve a proceso `:prep`. No se introduce multiproceso sin medir beneficio porque añade Binder, coordinación Room y recuperación extra.

## 12. Datos Room

Tablas iniciales:

- `tracks`
- `track_analysis`
- `prepared_sets`
- `prepared_assets`
- `cue_points`
- `playlists`
- `playlist_tracks`
- `preparation_jobs`
- `session_snapshots`
- `sampler_banks` y `sampler_pads` solo al activar el pack

Decisiones:

- IDs internos estables; URI nunca es primary key.
- `sourceHash + analysisVersion` invalida análisis.
- `sourceHash + pipelineId` identifica prepared set.
- Cues/beatgrid se almacenan en source frames y versión de grid.
- La apertura del schema 1 exportado se prueba con datos fixture. La primera migración real `1→N` se convierte en gate del hito que introduzca el primer cambio legítimo de schema; no se crea una versión vacía para simularla y no se usa destructive migration en producción.
- Room referencia assets, pero la disponibilidad real se verifica en filesystem/ContentResolver.

El vertical slice M06 mantiene `:core:database` detrás de `TrackStore`: la frontera
pública expone únicamente `LibraryTrack` y `Result`/`Flow`, nunca entities ni DAOs.
El schema inicial es la versión 1 y sus mappers traducen estados y tipos a modelos
de `:core:model`. La identidad se calcula fuera de Main con SHA-256 completo y un
fingerprint rápido; la URI permanece como token `content://` y no se convierte en
ruta física. La UI consume snapshots confirmados de Room y del motor, por lo que
un `Load A/B` solo actualiza la pantalla después de que `prepare/commit` haya sido
aceptado.

## 13. UI y lectura de mockups

### 13.1 Shell único

Navegación primaria estable:

```text
MIXER | STEMS | FX | LIBRARY | PREP | EQ | MORE
```

`MORE` contiene SAMPLER, RECORD/recordings, ROUTING y SETTINGS en teléfono. En ancho Expanded puede mostrarse SAMPLER directamente. La selección no depende solo de color; A/B aparece como texto y semántica accesible.

### 13.2 Clases de ventana

- **Compact:** controles esenciales de dos decks; paneles avanzados como destino completo. STEMS muestra un deck y resumen del otro.
- **Medium:** dos decks completos con panel inferior/contextual.
- **Expanded:** dos decks más panel lateral EQ/FX, equivalente al mockup combinado.

Los thresholds se derivan de `WindowSizeClass` y del espacio efectivo tras insets, no de modelo de teléfono ni orientación. Targets esenciales son al menos 48 dp, admiten font scale y tienen alternativa a long press.

### 13.3 Correcciones concretas de los mockups

- Unificar barra inferior: hoy faltan destinos distintos en imágenes distintas.
- Añadir Gain, meters y PFL sin reducir Play/Cue.
- Añadir accesos textuales INSTRUMENTAL/ACAPELLA; los cuatro toggles no cumplen por sí solos el caso principal.
- Separar pitch de waveform y añadir estado master/sync/quantize.
- No presentar “DDJ-FLX4 conectado” como compatibilidad hasta disponer de perfil probado.
- No mostrar EQ lateral en compacto si obliga a faders estrechos.
- Crear diseños faltantes para PREP, SAMPLER, RECORD, ROUTING y estados Loading/Missing/Failed/Reconfiguring.
- Loops tienen una única autoridad en deck; FX solo puede enlazar al mismo estado.

## 14. Routing, MediaSession y lifecycle

- `DJPlaybackService` posee la única instancia de `AudioEngine`.
- La Activity se conecta al servicio y puede recrearse sin destruir audio.
- MediaSession representa la sesión master, no finge dos reproductores Android independientes. Sus acciones públicas son pause/stop globales y metadatos del master/último deck dominante.
- Audio focus se solicita antes de empezar y se maneja con política de fade/pause.
- `preferredOutput` y `activeOutput` son estados distintos.
- La pérdida de ruta no modifica source positions. El motor entra en RECONFIGURING y la UI bloquea solo acciones incompatibles.
- Restaurar sesión nunca reproduce ni reanuda recording automáticamente.

## 15. Prototipos obligatorios y decisiones que desbloquean

| ID | Prototipo time-boxed | Medición/artefacto | Decisión de salida |
|---|---|---|---|
| P01 | Oboe + route matrix | 60 min por ruta, xrun, callback p99/peak, reopen | buffer policy, min device tier, rutas soportadas |
| P02 | NDK Media desde MediaStore/SAF | formatos, seek exacto, priming/padding, proveedores pipe | decoder/staging policy y formatos Core |
| P03 | Time stretch bake-off | ABX/escucha, CPU dos decks, latencia, licencia | backend y rango de pitch/tempo |
| P04 | 2/4-stem desktop benchmark | dataset/versiones, escucha ciega, alineación, licencia | modelo(s) candidato(s) y stems que se prometen |
| P05 | ONNX vs LiteRT móvil | tiempo/minuto, peak RSS, thermal, batería, operadores, APK | backend o decisión “external only” |
| P06 | FLAC 16/24-bit prepared store | round-trip frames, tamaño, decode CPU, suma | formato persistente y cuota por defecto |
| P07 | PFL/Split/USB | device/interface matrix y rutas efectivas | capacidades publicables y perfiles USB |
| P08 | Layout real | 360/411/600 dp, cutouts, font 1.3×, multitouch | shell/thresholds y controles visibles |
| P09 | Proceso PREP separado | peak RSS, supervivencia playback, Binder/recovery | mismo proceso o `:prep` |
| P10 | BPM/beatgrid | dataset con ground truth, error y edición manual | algoritmo inicial y confidence thresholds |

Cada prototipo termina en `docs/adr/ADR-xxxx-*.md` con datos reproducibles. Si no alcanza el gate, se elige el fallback documentado; no se prolonga indefinidamente.

## 16. Gates verificables transversales

### Audio

- Release build, dispositivo mínimo, sesión nominal de 60 min: incremento de xrun atribuible a la app = 0.
- Callback p99 < 50 % del deadline y peak < 80 %; ningún deadline miss medido.
- Seek/loop/preset no produce discontinuidad por encima del umbral definido por fixture y no genera click audible en revisión ciega.
- Cien cargas alternadas y cincuenta reopen de stream sin leak creciente ni crash.

### Stems

- Mismo sample rate/canales/frame count; desalineación máxima tras round-trip: 1 source frame.
- Todos los checksums válidos antes de READY.
- Un test de impulsos conserva alineación tras play, seek, loop, tempo y preset.
- Instrumental A + acapella B funciona 60 min sin drift.

### UI

- Acciones Play, Cue, Sync, stem preset y crossfader tienen target >= 48 dp y semántica TalkBack.
- MIXER, STEMS y LIBRARY accesibles sin depender de long press.
- Escenarios Compact/Medium/Expanded pasan screenshot tests y no recortan controles críticos a font scale 1.3×.
- Macrobenchmark: controles de transporte responden durante scroll, waveform y PREP observable; jank threshold se fija tras baseline.

### Datos/PREP

- Interrupción simulada en cada stage no deja un set parcial marcado READY.
- Permiso SAF perdido, source modificado, poco espacio y timeout generan estados recuperables sin crash.
- Toda migración Room conserva fixtures de la versión anterior.

## 17. Seguridad, privacidad y licencias

- Offline-first y sin cuenta/subida por defecto.
- Permisos mínimos; nunca `MANAGE_EXTERNAL_STORAGE`.
- FDs, URIs, nombres y metadata se redactan en diagnósticos exportables.
- Límites de input y fallos por track protegen decoders nativos.
- Modelo, pesos, runtime, DSP/time stretch y codecs tienen inventario de licencia antes de merge.
- No se incorpora un modelo descargado de terceros sin probar derechos de redistribución de código **y** pesos.
- Release produce SBOM, notices y hash de cada artefacto/modelo.

## 18. Decisiones cerradas y pendientes

### Cerradas por esta arquitectura

- `minSdk 29`, ABI inicial `arm64-v8a`.
- Baseline de publicación `compileSdk/targetSdk 36`; se fija exactamente en el version catalog al crear el proyecto y se revisa por release.
- Compose + UDF, Room, MediaStore/SAF, C++/Oboe, NDK Media y JNI de control.
- Un motor/stream master, dos decks y un reloj source-frame por deck.
- Stems externos como fallback permanente.
- Almacenamiento preparado persistente con commit atómico.
- Layout adaptativo landscape-first.

### Pendientes de prototipo

- Runtime/modelo de stems y si entra en distribución base/dynamic delivery.
- Time stretcher y su licencia.
- FLAC 16 vs 24 bit.
- Backend de BPM/beatgrid.
- Matriz exacta de teléfonos, DACs/controladores y presupuesto RAM/térmico.
- PFL garantizado por Split Cue y perfiles USB certificados.
- Mismo proceso o proceso `:prep`.
- Formato de recording posterior a WAV inicial.

## 19. Referencias normativas consultadas

- [Android: cambios de orientación y resizabilidad al target API 36](https://developer.android.com/about/versions/16/behavior-changes-16)
- [Android: orientación, aspect ratio y apps adaptativas](https://developer.android.com/develop/adaptive-apps/guides/app-orientation-aspect-ratio-resizability)
- [Android: timeout de foreground services mediaProcessing](https://developer.android.com/develop/background-work/services/fgs/timeout)
- [Android: audio de baja latencia con Oboe](https://developer.android.com/games/sdk/oboe/low-latency-audio)
- [Oboe Full Guide](https://github.com/google/oboe/blob/main/docs/FullGuide.md)
- [Android NDK Media API](https://developer.android.com/ndk/reference/group/media)
- [Android AudioManager y capacidades de mixer USB](https://developer.android.com/reference/android/media/AudioManager)
- [ONNX Runtime: deployment móvil](https://onnxruntime.ai/docs/tutorials/mobile/)
- [ONNX Runtime: build reducido](https://onnxruntime.ai/docs/build/custom.html)
- [LiteRT Android](https://ai.google.dev/edge/litert/android)

## 20. Resultado esperado de la arquitectura

Esta separación permite validar el producto diferencial —instrumental de A con acapella de B y transiciones por stems— antes de asumir el coste de ML móvil, routing profesional o toda la superficie de una suite DJ. El motor realtime permanece determinista, el pipeline PREP puede evolucionar o fallar sin comprometer playback y las features Android no quedan acopladas a una librería concreta de inferencia o DSP.
