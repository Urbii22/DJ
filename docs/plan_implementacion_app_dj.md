# Plan maestro de producto e implementación - Aplicación DJ móvil con Stems

**Plataforma objetivo:** Android (modo horizontal)
**Objetivo:** aplicación DJ móvil completa, usable y ampliable, orientada a mezclar canciones y manipular en tiempo real sus componentes musicales: voz, instrumental, batería, bajo y resto musical.
**Prioridad de producto:** aislamiento y recombinación creativa de partes de la canción. Los loops, FX, sampler, sincronización, EQ y demás herramientas DJ complementan esa función central.
**Estado del documento:** plan maestro V2.0 - producto, UX, arquitectura, implementación, pruebas y roadmap.

---

# 1. Visión del producto

La aplicación se plantea como una mesa DJ móvil completa, optimizada para pantalla horizontal y enfocada en ocho áreas principales:

- **MIXER** - mezcla rápida de dos decks.
- **STEMS** - control detallado de voz, batería, bajo y resto/música.
- **FX** - efectos de actuación sencillos y sincronizados.
- **LIBRARY** - biblioteca, búsqueda y carga de canciones.
- **PREP** - análisis previo: BPM, beatgrid, waveform, tonalidad y stems.
- **EQ** - ecualización avanzada opcional de seis bandas.
- **SAMPLER** - pads para one-shots, loops cortos y fragmentos capturados.
- **OUTPUT / RECORD** - preescucha, routing compatible y grabación de la mezcla.

La prioridad no es copiar sin criterio Rekordbox, Serato o djay, sino concentrar las funciones que aportan valor real en móvil y hacer que el aislamiento de partes sea inmediato. La app debe poder usarse en tres niveles:

1. **Mezcla rápida:** cargar dos canciones, sincronizar, ecualizar y hacer una transición.
2. **Mezcla creativa con stems:** mantener instrumental, voz, batería o bajo de forma independiente y combinar partes de canciones distintas.
3. **Actuación avanzada:** usar hot cues, sampler, FX, loops, key shift, grabación y controladores compatibles.

Flujo principal:

```text
IMPORTAR CANCIÓN
       ↓
PREPARAR
 ├─ BPM
 ├─ Beatgrid
 ├─ Tonalidad
 ├─ Waveform
 └─ STEMS
       ↓
GUARDAR AUDIO PREPARADO
       ↓
BIBLIOTECA
       ↓
LOAD A / LOAD B
       ↓
MIXER
       ↓
MEZCLA EN TIEMPO REAL
```

### Casos de uso principales

La función diferencial no se limita a dejar solo la percusión. El usuario debe poder convertir cualquier canción preparada en material de mezcla reutilizable.

#### A. Instrumental de A + voz de B

```text
DECK A
VOCALS    OFF
DRUMS     ON
BASS      ON
MUSIC     ON

          +

DECK B
VOCALS    ON
DRUMS     OFF
BASS      OFF
MUSIC     OFF
```

#### B. Base rítmica de A + canción completa B

```text
DECK A - techno
VOCALS    OFF
DRUMS     ON
BASS      OFF
MUSIC     OFF

          +

DECK B - canción completa
VOCALS    ON
DRUMS     ON
BASS      ON
MUSIC     ON
```

El diseño técnico debe optimizar este caso de uso por encima de funciones secundarias.

#### C. Instrumental instantánea

```text
INSTRUMENTAL = VOCALS OFF + DRUMS ON + BASS ON + MUSIC ON
```

#### D. Acapella instantánea

```text
ACAPELLA = VOCALS ON + DRUMS OFF + BASS OFF + MUSIC OFF
```

#### E. Transición progresiva

```text
Canción A completa
      ↓ retirar voz
Instrumental A
      ↓ retirar música y bajo
Solo batería A
      + introducir B
Canción B completa
```

### Principios de producto

- **Stems primero:** instrumental y acapella deben estar a una acción desde MIXER.
- **Progresivo:** controles esenciales visibles; controles avanzados en pantallas dedicadas.
- **No destructivo:** EQ, stems, cues, loops y FX no modifican el archivo original.
- **Offline-first:** una canción preparada debe funcionar sin conexión.
- **Tolerante a archivos sin preparar:** cualquier canción compatible debe poder reproducirse como mezcla original.
- **Audio antes que animaciones:** si una función amenaza la estabilidad del motor, se degrada o se pospone.
- **Móvil real:** controles táctiles grandes, landscape, gestos predecibles y sin depender de precisión milimétrica.
- **Ampliable:** el diseño debe admitir controladores MIDI, más stems o más decks sin reescribir el motor.

---

# 2. Alcance del producto y de la primera versión pública

El objetivo final es una aplicación completa, pero se construirá mediante entregas funcionales. La primera versión pública debe ser útil por sí misma; las funciones experimentales o dependientes del hardware se activarán cuando superen sus pruebas de calidad.

## 2.1 Funciones incluidas en V1 pública

### Reproducción y mezcla

- Dos decks independientes.
- Play / Pause.
- Cue.
- Seek.
- Waveform.
- BPM.
- Beatgrid.
- Pitch / tempo.
- Key lock.
- Sync de BPM y fase.
- Loops de 4, 8 y 16 beats.
- Loops de 1, 2 y 32 beats como ampliación configurable.
- Hot Cues 1-8.
- Quantize.
- Slip mode para hot cues, loops y beat roll cuando proceda.
- Nudge temporal para corregir fase manualmente.
- Crossfader.
- Ganancia por deck.
- Master gain.
- Master limiter.
- Auto-gain opcional basado en análisis de loudness.
- Medidores pre-fader, post-fader y master.

### Stems

Cada canción preparada se divide en:

- `VOCALS`
- `DRUMS`
- `BASS`
- `MUSIC / OTHER`

Funciones:

- Activar/desactivar stem.
- Mute.
- Solo.
- Fader de volumen individual.
- Presets rápidos.
- `DRUMS SOLO` accesible en una acción.
- `INSTRUMENTAL` accesible en una acción.
- `ACAPELLA` accesible en una acción.
- Automatización manual de transiciones de stems mediante macros/presets.
- Vista de waveform por stem en PREP y STEMS.

### Ecualización

EQ rápido en cada deck:

- LOW.
- MID.
- HIGH.

EQ avanzado:

- 60 Hz.
- 120 Hz.
- 400 Hz.
- 1 kHz.
- 4 kHz.
- 12 kHz.
- Rango aproximado de -12 dB a +12 dB.

### FX

V1 incluirá:

- Filter LPF / HPF.
- Echo.
- Delay.
- Reverb.
- Beat Roll.
- FX asignables a Deck A o Deck B.
- Cadena ordenable en una fase avanzada.
- Dry/Wet común y por efecto.
- Freeze / Echo Out para finalizar transiciones.

### Sampler

- 8 pads iniciales, ampliables por bancos.
- One-shot, hold y toggle.
- Disparo libre o cuantizado.
- Volumen por pad y bus de sampler.
- Carga de WAV, FLAC, MP3 y AAC compatibles.
- Captura de un fragmento desde un deck cuando sea técnicamente seguro.
- Packs locales y banco de favoritos.

### Biblioteca y preparación

- Música local.
- Importación manual de archivos.
- Playlists internas.
- Favoritos.
- Recientes.
- BPM / Key / duración.
- Estado de análisis.
- Estado `STEM READY`.
- Cola de preparación.
- Gestión de caché.

### Audio

- Altavoz del teléfono.
- Bluetooth.
- USB / DAC cuando Android lo permita.
- Recuperación ante desconexión de dispositivo.
- Preescucha PFL/CUE cuando el dispositivo y routing lo permitan.
- Split Cue opcional.
- Salida USB multicanal para interfaces compatibles.
- Grabación estéreo del master en almacenamiento privado o destino SAF.
- Compatibilidad progresiva con controladores MIDI/USB/Bluetooth MIDI.

---

## 2.2 Funciones condicionadas o posteriores a V1

Para mantener el proyecto viable se dejan fuera inicialmente:

- Scratch.
- Jog wheels virtuales complejos.
- Vídeo.
- Integración directa con Spotify o SoundCloud.
- Grabación multipista.
- Mapping avanzado y editor completo de controladores MIDI.
- Cloud sync.
- Cuentas de usuario.
- 4+ decks.
- Separación individual de kick, snare y hi-hat.
- Generación musical con IA.
- Automix por IA.
- Separación en tiempo real durante la reproducción. V1 prepara los stems antes de usarlos.
- Reemplazo generativo de instrumentos.
- Detección perfecta de tempo variable en cualquier grabación en vivo.
- Streaming protegido por DRM o integraciones no autorizadas.

## 2.3 Matriz de alcance

| Capacidad | V1 pública | Posterior / condicionada |
|---|---|---|
| Dos decks | Sí | Cuatro decks |
| Reproducción sin stems | Sí | - |
| Instrumental / acapella / drums / bass | Sí | Kick, snare, hi-hat, guitarra, piano |
| Stems preparados externamente | Sí | - |
| Stems generados en el móvil | Si supera benchmark | Optimización específica por NPU |
| BPM, beatgrid, sync, loops | Sí | Tempo maps complejos |
| Hot Cues y Quantize | Sí | Saved Loops y memory cues avanzados |
| EQ 3 bandas | Sí | EQ 6 bandas y presets por track |
| Filter, Echo, Delay | Sí | Reverb avanzada, Beat Roll, FX Pad |
| Sampler básico | Sí | Captura avanzada y secuenciador |
| Grabación master | Sí | Grabación multipista |
| Bluetooth | Sí, con latencia advertida | Compensación específica por dispositivo |
| PFL / Cue | Según routing | Interfaces USB multicanal y split routing |
| MIDI | Perfiles seleccionados | Editor de mappings y catálogo amplio |

## 2.4 Definición de “completa”

Una aplicación DJ completa no significa mostrar todos los controles simultáneamente. Significa cubrir el flujo completo:

```text
IMPORTAR → ANALIZAR → PREPARAR STEMS → ORGANIZAR →
CARGAR → PREESCUCHAR → SINCRONIZAR → MEZCLAR →
AISLAR / RECOMBINAR → APLICAR FX / SAMPLER → GRABAR
```

La interfaz debe revelar complejidad por capas para seguir siendo usable en un teléfono.

---

# 3. Stack tecnológico

| Área | Tecnología propuesta |
|---|---|
| App Android | Kotlin |
| UI | Jetpack Compose |
| Arquitectura UI | MVVM / UDF |
| Asincronía | Kotlin Coroutines + Flow |
| Base de datos | Room |
| Música local | MediaStore + Storage Access Framework |
| Decodificación | MediaExtractor + MediaCodec |
| Motor audio | C++ + Oboe |
| Kotlin ↔ C++ | JNI |
| DSP | C++ |
| Resampling | Oboe SRC o librería C++ intercambiable, fuera del callback cuando sea posible |
| Time stretching | interfaz propia; benchmark y licencia antes de elegir SoundTouch, Rubber Band u opción comercial |
| Inferencia stems móvil | backend intercambiable: ONNX Runtime XNNPACK/CPU, LiteRT o runtime específico tras benchmark |
| Herramienta de benchmark de stems | python-audio-separator |
| Cola persistente de preparación | Room + WorkManager + Foreground Service `mediaProcessing` para trabajo activo |
| Reproducción persistente | MediaSession + Foreground Service `mediaPlayback` |
| Persistencia de audio preparado | App-specific persistent storage; `cacheDir` solo para temporales |
| Observabilidad local | métricas C++/Kotlin, logs limitados y exportación manual de diagnóstico |
| Tests nativos | GoogleTest/Catch2, instrumented tests y pruebas de dispositivo real |

### Plataforma mínima propuesta

- `minSdk 29` como punto de partida para reducir variabilidad; revisar antes de publicar.
- `targetSdk` igual al requerido actualmente por Google Play en cada release.
- ABI inicial `arm64-v8a`.
- Soporte prioritario para teléfonos modernos con 6 GB de RAM o más.
- Modo tablet mediante layouts adaptativos, sin asumir una relación de aspecto fija.

### Principio de diseño

La UI Android **no procesa audio directamente**. Kotlin envía órdenes al motor mediante una cola de comandos preasignada. El pipeline de audio de tiempo real vive en C++. Los parámetros continuos, como crossfader o gains, se publican mediante valores atómicos o mensajes coalescidos para evitar saturar JNI.

### Gate de licencias

Antes de integrar una dependencia o un modelo se registra:

- licencia del código;
- licencia de los pesos;
- posibilidad de distribución en Google Play;
- obligación de atribución o relinkado;
- coste de licencia comercial;
- política de actualización y vulnerabilidades.

---

# 4. Arquitectura general

```text
┌───────────────────────────────────────┐
│             ANDROID UI                │
│        Kotlin + Compose               │
│                                       │
│ Mixer / Stems / FX / Library / Prep   │
│ Sampler / Record / Routing / Settings │
└───────────────────┬───────────────────┘
                    │
                 ViewModels
                    │
               Use Cases
                    │
         ┌──────────┴──────────┐
         │                     │
         ▼                     ▼
┌─────────────────┐   ┌────────────────────┐
│ DATA LAYER      │   │ AUDIO CONTROLLER   │
│                 │   │ Kotlin / JNI       │
│ Room            │   └─────────┬──────────┘
│ MediaStore      │             │
│ PersistentStore │             ▼
└───────┬─────────┘     ┌──────────────────┐
        │               │ C++ AUDIO ENGINE │
        │               │                  │
        │               │ Deck A           │
        │               │ Deck B           │
        │               │ DSP              │
        │               │ Crossfader       │
        │               │ Master           │
        │               └────────┬─────────┘
        │                        │
        ▼                        ▼
┌─────────────────┐          OBOE
│ PREP / STEM     │             │
│                 │             ▼
│ ONNX / ML       │      Android audio
│ preprocessing   │             │
└─────────────────┘             ▼
                        Master / Cue / Record
```

### Límites entre capas

- **UI:** expresa intención, no controla buffers ni codecs.
- **Domain:** mantiene sesión, reglas de sync, presets y estados.
- **Data:** Room, URIs, permisos, metadatos, almacenamiento persistente.
- **Prep:** decode offline, waveform, BPM, beatgrid, key, loudness y stems.
- **Audio native:** reproducción, transporte, mezcla, DSP, sampler y buses.
- **Platform:** Oboe, audio focus, MediaSession, routing y notificaciones.

Los módulos se comunican mediante interfaces estables. Ninguna pantalla debe conocer rutas físicas de archivos o detalles de ONNX.

---

# 5. Estructura del proyecto

```text
dj-app/
│
├── app/
│
├── core/
│   ├── model/
│   ├── database/
│   ├── storage/
│   ├── common/
│   └── ui/
│
├── audio/
│   ├── api/
│   ├── native/
│   ├── decoder/
│   ├── transport/
│   ├── routing/
│   ├── sampler/
│   ├── recording/
│   └── dsp/
│
├── stems/
│   ├── model/
│   ├── inference/
│   ├── storage/
│   └── processing/
│
├── analysis/
│   ├── bpm/
│   ├── beatgrid/
│   ├── waveform/
│   ├── key/
│   └── loudness/
│
└── features/
    ├── mixer/
    ├── stems/
    ├── fx/
    ├── library/
    ├── prep/
    ├── eq/
    ├── sampler/
    ├── recording/
    ├── routing/
    ├── controller/
    └── settings/
```

La separación modular permite sustituir, por ejemplo, el motor de stems sin modificar el Mixer.

---

# 6. Motor de audio

El motor de audio es la parte más crítica del proyecto y debe implementarse antes que las funcionalidades avanzadas.

## 6.1 Fuentes admitidas por un Deck

Un deck nunca depende de que existan stems:

```text
DeckSource
├── OriginalTrackSource
└── PreparedStemSource
    ├── Vocals
    ├── Drums
    ├── Bass
    └── Music / Other
```

Si el usuario carga un track no preparado, se usa `OriginalTrackSource`. Cuando hay un `PreparedStemSource` válido, la app permite cambiar stems sin reiniciar el transporte.

## 6.2 Audio graph de un Deck

```text
ORIGINAL ───────────────────────────────┐
                                       ├─► SOURCE SELECT
VOCALS ────── Gain / Mute / Solo ───┐   │
DRUMS  ────── Gain / Mute / Solo ───┤   │
BASS   ────── Gain / Mute / Solo ───┼─► SUM
MUSIC  ────── Gain / Mute / Solo ───┘
                         │
                         ▼
                    Time Stretch
                         │
                         ▼
                     6-band EQ
                         │
                         ▼
                   LOW/MID/HIGH
                         │
                         ▼
                     FX Rack
                         │
                         ▼
                    Channel Gain
                         │
                         ▼
                     Metering
                         │
                         ├─► CUE / PFL BUS
                         │
                         ▼
                   Channel Fader
```

Después los decks, sampler y buses convergen:

```text
Deck A ───────┐
              │
          CROSSFADER
              │
Deck B ───────┘
              │
Sampler ──────┤
              │
              ▼
         Master Gain
              │
              ▼
           Limiter
              │
              ├─► Recorder
              └─► Master Output

Cue A / Cue B / Sampler Cue
              ↓
          Cue Mix / Split Cue
              ↓
          Cue Output compatible
```

## 6.3 Gain staging

- Los stems reconstruidos pueden superar el pico de la mezcla original.
- Cada deck mantiene headroom interno configurable, inicialmente alrededor de -6 dB.
- `AutoGain` solo propone compensación; el usuario puede desactivarlo.
- El limiter protege el master, pero no debe utilizarse para ocultar una mala suma de gains.
- Los medidores distinguen pre-fader, post-fader y master.
- Un stem con `+6 dB` puede provocar clipping interno; la UI debe mostrar advertencia visual antes del master.

## 6.4 Formato interno

- PCM `Float32` interleaved o planar según el bloque DSP.
- Stereo como salida principal.
- Sample rate del engine igual al stream Oboe abierto.
- Frames por callback obtenidos del stream; no se asume un tamaño fijo universal.
- Todos los buffers, delay lines y estados DSP se preasignan antes de comenzar reproducción.

---

# 7. Reloj único por Deck

No deben existir cuatro reproductores temporales independientes para los stems.

Cada Deck mantiene un único `TransportClock` expresado en samples:

```text
DeckPosition = 2,417,238 samples
```

Todos los stems leen exactamente esa posición:

```text
Vocals → 2,417,238
Drums  → 2,417,238
Bass   → 2,417,238
Music  → 2,417,238
```

Esto evita drift y problemas de fase.

El reloj común controla:

- reproducción;
- pausa;
- seek;
- cue;
- loops;
- time stretch;
- sync;
- beat phase.
- hot cues;
- slip position;
- quantize;
- nudges de fase;
- automatización de presets de stems.

El transport mantiene dos posiciones cuando Slip está activo:

```text
audiblePosition  = posición que escucha el usuario
slipPosition     = posición que seguiría la canción sin la intervención
```

Al terminar un hot cue, loop temporal o beat roll, la reproducción vuelve a `slipPosition`.

---

# 8. Threading y tiempo real

## 8.1 Regla principal

El callback de audio de Oboe **solo hace trabajo determinista y de baja latencia**.

Puede:

- consumir PCM de buffers;
- aplicar gain;
- mezclar stems;
- aplicar EQ;
- aplicar FX;
- ejecutar time stretch compatible con tiempo real;
- aplicar crossfader;
- limiter;
- escribir audio de salida.

No puede:

- abrir archivos;
- hacer consultas Room;
- ejecutar IA;
- descargar contenido;
- escribir archivos;
- generar objetos continuamente;
- hacer logging pesado;
- esperar locks bloqueantes.

## 8.2 Modelo de threads

```text
UI THREAD
    │
    ├── comandos
    ▼
CONTROL THREAD

DECK A DECODE COORDINATOR
├── Original decoder o 4 stem decoders
└── Resampler / frame alignment

DECK B DECODE COORDINATOR
├── Original decoder o 4 stem decoders
└── Resampler / frame alignment

SAMPLER WORKER
RECORDER WRITER

ANALYSIS THREAD

STEM INFERENCE THREAD

DATABASE / IO THREAD
        │
        ▼
lock-free ring buffers
        │
        ▼
REALTIME AUDIO THREAD
        │
        ▼
      OBOE
```

## 8.3 Comunicación realtime-safe

- Cola SPSC de comandos discretos: load preparado, play, pause, seek, loop, cue.
- Parámetros continuos atómicos: gain, crossfader, filter, dry/wet.
- Suavizado dentro del motor para que los eventos táctiles no creen zipper noise.
- Los mensajes repetidos del mismo slider se coalescen antes de JNI.
- La destrucción de objetos se realiza después de que el callback deje de referenciarlos.
- Los cambios de graph utilizan double buffering o intercambio seguro de snapshots inmutables.

## 8.4 Recuperación de stream

Si Oboe informa desconexión:

1. Marcar salida como `RECONFIGURING`.
2. Mantener posiciones y estado de sesión.
3. Detener de forma segura el stream antiguo.
4. Abrir el nuevo dispositivo con su configuración nativa.
5. Reconstruir resamplers y buffers dependientes del sample rate.
6. Prefill de ring buffers.
7. Reanudar con fade-in corto si la política de UX lo permite.

---

# 9. Buffers PCM

Los decoders trabajan por adelantado:

```text
Decoder Worker
      │
      ▼
█████████████████████
Ring Buffer
      │
      ▼
Realtime Audio Thread
```

Configuración inicial propuesta:

- Sample rate nativo devuelto por el stream Oboe, normalmente 48 kHz, sin asumirlo antes de abrir.
- Stereo.
- Float32 interno.
- Buffer de seguridad aproximado: 1-2 segundos por fuente.

Un ejemplo a 44.1 kHz stereo Float32:

```text
44,100 × 2 × 4 bytes ≈ 353 KB/s
```

Con 4 stems × 2 decks × 2 segundos, el buffer PCM sigue siendo razonable para un móvil moderno.

## 9.1 Política de sample rate

```text
Archivo original / stems
        ↓ decode
PCM en sample rate de origen
        ↓ resampler
PCM en sample rate del AudioEngine
        ↓ ring buffer
Realtime callback
```

Reglas:

- Todos los stems de un set se normalizan al mismo sample rate y frame count al escribirlos.
- La posición de transporte se expresa en frames del engine; las conversiones usan enteros o precisión suficiente para evitar drift.
- Si cambia el dispositivo de salida y cambia el sample rate, el engine reconstruye la conversión sin perder la posición musical.
- El resampler no puede hacer asignaciones dentro del callback.

## 9.2 Coordinación de ocho fuentes

Cada `DeckDecodeCoordinator` mantiene un índice de frame común. Un stem lento no puede avanzar de forma independiente.

```text
target block: frames 240000..241023
Vocals decoder → mismo rango
Drums decoder  → mismo rango
Bass decoder   → mismo rango
Music decoder  → mismo rango
```

Si una fuente todavía no está lista:

- el coordinator intenta recuperar antes del deadline;
- registra starvation;
- utiliza silencio solo como último recurso;
- nunca desplaza temporalmente ese stem respecto a los demás.

## 9.3 Seek, cue y loops

- El seek en formatos comprimidos puede aterrizar antes del punto solicitado; se decodifica y descarta hasta el frame exacto.
- Un cue guarda frame, beat y versión del beatgrid.
- Los loops precargan el inicio antes de alcanzar el final.
- Los loops cortos pueden usar un `LoopBuffer` dedicado.
- El estado del time stretcher se resetea o se cruza suavemente para evitar artefactos en saltos.
- Para AAC se registran priming y padding; no se presupone alineación automática.

---

# 10. Importación y formatos

## 10.1 Formatos iniciales

- MP3.
- AAC.
- M4A.
- MP4 con track de audio.
- WAV.
- FLAC.

Un MP4 no se trata como vídeo dentro del mixer: `MediaExtractor` selecciona la pista de audio y `MediaCodec` la decodifica.

### Validación de importación

- MIME real y no solo extensión.
- Duración y tamaño razonables.
- Al menos una pista de audio decodificable.
- Rechazo de archivos vacíos o corruptos.
- Límites configurables para evitar agotar almacenamiento o memoria.
- Error por track; un archivo defectuoso no detiene la cola completa.

## 10.2 Fuentes de importación

### MediaStore

Para música indexada por Android.

### Storage Access Framework

Para seleccionar manualmente archivos de:

- Downloads.
- Music.
- USB.
- gestores de archivos.
- carpetas externas compatibles.

La app solicita permiso persistente cuando el proveedor lo admite. Si el usuario mueve o elimina el documento, `TrackAvailability` pasa a `MISSING` y se ofrece `LOCATE`.

## 10.3 Identidad del archivo

No se depende de una ruta física. La identidad combina:

- URI persistida;
- tamaño;
- última modificación;
- hash de contenido calculado en background;
- fingerprint rápido para detectar cambios antes de recalcular el hash completo.

Los resultados de análisis siempre se asocian a `sourceHash + analysisVersion`.

---

# 11. Modelo de datos

## 11.1 Track

```kotlin
data class Track(
    val id: Long,
    val uri: String,
    val sourceType: TrackSourceType,
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val artworkUri: String?,
    val sourceHash: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long?,
    val availability: TrackAvailability,
    val sampleRate: Int?,
    val channels: Int?,
    val frameCount: Long?
)
```

## 11.2 TrackAnalysis

```kotlin
data class TrackAnalysis(
    val trackId: Long,
    val bpm: Double?,
    val bpmConfidence: Float?,
    val key: String?,
    val keyConfidence: Float?,
    val beatOffsetSamples: Long?,
    val beatGridPath: String?,
    val beatGridVersion: Int,
    val waveformPath: String?,
    val integratedLufs: Float?,
    val truePeakDb: Float?,
    val sourceHash: String,
    val analysisVersion: Int
)
```

## 11.3 StemSet

```kotlin
data class StemSet(
    val trackId: Long,
    val modelId: String,
    val modelVersion: String,
    val sourceHash: String,
    val status: StemStatus,
    val vocalsPath: String?,
    val drumsPath: String?,
    val bassPath: String?,
    val musicPath: String?,
    val sampleRate: Int,
    val channelCount: Int,
    val frameCount: Long,
    val codec: String,
    val bitDepth: Int,
    val alignmentVersion: Int,
    val checksums: Map<StemType, String>,
    val createdAt: Long,
    val sizeBytes: Long
)
```

## 11.4 CuePoint

```kotlin
data class CuePoint(
    val id: Long,
    val trackId: Long,
    val positionSamples: Long,
    val type: CueType,
    val colorArgb: Long?,
    val quantizedBeatIndex: Long?,
    val label: String?
)
```

## 11.5 EQPreset

```kotlin
data class TrackEqPreset(
    val trackId: Long,
    val band60: Float,
    val band120: Float,
    val band400: Float,
    val band1k: Float,
    val band4k: Float,
    val band12k: Float
)
```

## 11.6 SessionSnapshot

Incluye tracks, posiciones, transporte, crossfader, gains, EQ, stems, FX, sampler, master, cue mix y routing preferido. Se escribe con debounce y de forma transaccional.

## 11.7 PreparationJob

```kotlin
data class PreparationJob(
    val id: Long,
    val trackId: Long,
    val requestedOutputs: Set<PrepOutput>,
    val state: PrepState,
    val progress: Float,
    val currentStage: PrepStage,
    val checkpointPath: String?,
    val retryCount: Int,
    val lastErrorCode: String?,
    val createdAt: Long,
    val updatedAt: Long
)
```

## 11.8 SamplerPad

Guarda banco, pad, URI, modo de disparo, gain, color, quantize, duración, trim, fade-in y fade-out.

---

# 12. Pipeline de análisis previo

Al importar una canción:

```text
Decode PCM
   │
   ├── Waveform
   ├── BPM
   ├── Beatgrid
   ├── Tonalidad
   ├── Loudness / True Peak
   ├── Frases / secciones opcionales
   └── Stems
```

El análisis se realiza **antes de la sesión**, no dentro del callback de audio.

---

# 13. Waveform

No se almacenan todas las muestras para dibujar la forma de onda.

Se generan varios niveles de detalle:

```text
RAW PCM
sample rate de análisis
      ↓
PEAKS cada 512 samples
      ↓
PEAKS cada 2,048 samples
      ↓
PEAKS cada 8,192 samples
```

Uso:

- vista completa de canción -> peaks grandes;
- zoom -> peaks de mayor resolución.

Cada bloque puede almacenar:

- pico positivo L/R;
- pico negativo L/R;
- opcional RMS.
- envolvente por bandas para waveform RGB opcional;
- marcadores de beat, bar, cue, loop y sección en capas separadas.

La UI no debe regenerar waveforms al hacer zoom. Selecciona el nivel de detalle adecuado y dibuja solo el rango visible.

---

# 14. Detección de BPM

Pipeline inicial:

```text
PCM
 ↓
Mono
 ↓
Filtro / preprocesado
 ↓
STFT
 ↓
Spectral Flux
 ↓
Onset Envelope
 ↓
Autocorrelation / Tempogram
 ↓
Candidatos BPM
 ↓
Corrección 60 / 120 / 240
 ↓
BPM final
```

En techno debería funcionar especialmente bien por la regularidad del kick.

Debe existir corrección manual:

- `×2 BPM`.
- `÷2 BPM`.
- Tap BPM.
- rango de búsqueda configurable;
- selección manual del primer beat;
- indicador de confianza.

---

# 15. Beatgrid

El beatgrid almacena posiciones precisas en samples:

```text
Beat 1        Beat 2        Beat 3        Beat 4
│             │             │             │
●─────────────●─────────────●─────────────●
```

Se utilizará para:

- Sync.
- Loop.
- Delay sincronizado.
- Beat Roll.
- Cue y Hot Cues cuantizados.
- Sampler cuantizado.
- FX temporizados.

Herramientas de PREP:

- definir primer beat;
- desplazar grid;
- ajustar BPM;
- ×2;
- ÷2;
- Tap BPM.
- insertar o eliminar anchor;
- bloquear grid tras corrección;
- mantener una versión para invalidar cues cuantizados si el grid cambia.

Para techno y música electrónica se usa inicialmente un BPM constante. Un `TempoMap` con varios tramos queda previsto para canciones con tempo variable.

---

# 16. Tonalidad

No es prioritaria para el primer prototipo, pero sí útil en Library.

Pipeline posible:

```text
PCM
 ↓
STFT
 ↓
Chroma 12 bins
 ↓
Perfil tonal
 ↓
Major / Minor
 ↓
Camelot
```

Ejemplos:

```text
Am → 8A
C  → 8B
```

Funciones derivadas:

- búsqueda por tonalidad;
- compatibilidad Camelot;
- Key Shift por semitonos;
- Key Sync opcional y siempre reversible;
- advertencia si el cambio de tono supera el rango de calidad definido.

## 16.1 Loudness y AutoGain

El análisis calcula loudness integrado y true peak. `AutoGain` propone una compensación para evitar saltos grandes entre canciones, pero respeta headroom y nunca eleva automáticamente una señal por encima del límite seguro.

---

# 17. Separación por stems

La app no entrenará un modelo desde cero.

Utilizará un modelo preentrenado que recibe la mezcla y estima:

```text
Original
   │
   ▼
Stem Model
   │
   ├── Vocals
   ├── Drums
   ├── Bass
    └── Music / Other
```

## 17.1 Salidas musicales orientadas al usuario

La UI no obliga al usuario a pensar en la implementación del modelo:

| Control | Resultado |
|---|---|
| ALL | Canción preparada completa |
| INSTRUMENTAL | Todo salvo voz |
| ACAPELLA | Solo voz |
| DRUMS | Solo batería/percusión |
| BASS | Solo bajo |
| MUSIC | Melodía, sintetizadores y resto |
| RHYTHM | Drums + Bass |
| NO DRUMS | Vocals + Bass + Music |
| NO BASS | Vocals + Drums + Music |

## 17.2 Modos de separación

- **2 stems:** vocals + instrumental. Puede priorizar la calidad del caso instrumental/acapella.
- **4 stems:** vocals + drums + bass + other. Es el modo principal para mezcla creativa.
- **6 stems opcional:** añade guitarra/piano u otras fuentes si un modelo y dispositivo lo soportan con calidad suficiente.

La app puede ofrecer un preset `Instrumental HQ` generado con un modelo especializado de dos stems. No se mezclan arbitrariamente salidas de modelos distintos sin validar fase, ganancia y artefactos.

## 17.3 Prioridad específica

La selección no prioriza únicamente drums. Debe ponderar:

1. calidad de instrumental y acapella;
2. calidad de drums para transiciones techno;
3. conservación del bajo;
4. pocos artefactos al recombinar stems;
5. rendimiento y memoria móvil;
6. licencia y tamaño del modelo.

## 17.4 Alineación y reconstrucción

- Recortar o rellenar todas las salidas al mismo número de frames.
- Corregir latencia fija del modelo si existe.
- Guardar sample rate, frame count y checksum.
- Validar la alineación después de codificar y volver a decodificar.
- Medir picos al sumar stems.
- Aplicar fades/overlap en los límites de chunks para evitar costuras.

Un set preparado mantiene un modo estable durante la mezcla. La app no alterna constantemente entre original y stems porque el cambio tímbrico podría ser audible. El usuario puede elegir `ORIGINAL` o `STEMS`, con crossfade seguro al cambiar.

---

# 18. Benchmark de modelos de stems

Antes de decidir el runtime móvil se debe realizar una prueba reproducible.

## Dataset

Crear un conjunto de aproximadamente 20 canciones techno representativas:

- kicks potentes;
- hi-hats abiertos;
- melodías densas;
- voces;
- bajos muy presentes;
- tracks minimalistas;
- tracks con mucha compresión.
- pop/rock con voces densas para probar instrumental y acapella;
- canciones con coros y reverb;
- temas con bajo solapado con kick;
- material con stems originales conocidos cuando sea posible.

## Evaluar

Para cada modelo:

- calidad de drums;
- fuga de sintetizadores hacia drums;
- pérdida del kick;
- artefactos;
- calidad de bass;
- calidad de instrumental;
- inteligibilidad y bleed de acapella;
- fidelidad de la suma de stems;
- costuras entre chunks;
- velocidad de proceso;
- RAM;
- VRAM cuando se pruebe en PC;
- tamaño de modelo;
- facilidad de conversión móvil;
- licencia de pesos.
- consumo energético;
- temperatura y throttling;
- compatibilidad real en cada backend Android.

## Protocolo

1. Normalizar condiciones de entrada, sin normalizar artificialmente las salidas para la escucha.
2. Generar todas las variantes con parámetros registrados.
3. Hacer prueba ciega con escala 1-5 por stem y por caso de uso.
4. Medir SDR/SI-SDR solo donde exista referencia válida.
5. Ejecutar benchmark en PC y después en al menos tres móviles.
6. Rechazar modelos cuya licencia, memoria o calidad no cumpla los gates.

## Gates mínimos antes de integrar en Android

- Ningún crash u OOM en una canción de duración objetivo.
- RAM máxima dentro del presupuesto definido para el dispositivo mínimo.
- Procesamiento cancelable y reanudable por chunks.
- Calidad aprobada para instrumental, acapella y drums.
- Modelo y runtime redistribuibles legalmente.
- Resultado alineado y reproducible offline.

`python-audio-separator` es útil para comparar familias y pesos de forma rápida antes de integrar nada en Android.

---

# 19. Estrategia de implementación de stems

## Fase A - desarrollo externo

Primero se generan stems en PC:

```text
Android / archivos
       │
       ▼
Herramienta Python
       │
       ▼
Vocals.flac
Drums.flac
Bass.flac
Music.flac
       │
       ▼
App Android
```

Objetivo: desarrollar y validar todo el mixer de stems sin depender todavía de inferencia móvil.

## Fase B - inferencia Android

Después:

```text
Audio
 ↓
modelo convertido
 ↓
ONNX Runtime / LiteRT / backend elegido
 ↓
CPU / GPU / NPU según capacidades reales
 ↓
Stems
 ↓
PersistentStemStore
```

Definir una interfaz estable:

```kotlin
interface StemInferenceEngine {
    suspend fun separate(
        input: PreparedPcmSource,
        request: StemRequest,
        progress: StemProgressSink,
        cancellation: CancellationSignal
    ): StemResult
}
```

Implementaciones futuras:

```text
PythonStemEngine
OnnxStemEngine
LiteRtStemEngine
ExternalImportedStemEngine
```

La lógica superior nunca depende del backend específico.

---

# 20. Almacenamiento persistente de stems

Estructura conceptual:

```text
/files/prepared/{sourceHash}/{modelId}-{modelVersion}/
│
├── metadata.json
├── waveform.bin
├── beatgrid.bin
├── vocals.flac
├── drums.flac
├── bass.flac
└── music.flac
```

`cacheDir` se reserva para chunks, PCM temporal y resultados regenerables. Los stems listos se guardan en almacenamiento persistente administrado por la app.

Escritura segura:

```text
output.tmp
   ↓ finalizar codec
validar tamaño / frames / checksum
   ↓ commit atómico
output.flac
```

Un `metadata.json` o registro Room solo cambia a READY cuando todos los archivos han sido confirmados.

Opciones:

### Calidad

FLAC lossless, inicialmente PCM 16 o 24 bits según benchmark de calidad/espacio.

### Storage Saver futuro

AAC de alta calidad únicamente si se compensa y valida priming/padding. No se habilita hasta demostrar alineación exacta entre stems.

---

# 21. Gestión de almacenamiento

Pantalla PREP / Settings:

```text
PREPARED AUDIO

23 canciones
4.7 GB

Limit:
○ 2 GB
● 5 GB
○ 10 GB
○ Unlimited
```

Política de limpieza:

- LRU para stems no utilizados.
- No eliminar tracks cargados.
- No eliminar tracks marcados como pinned/favorite si se decide protegerlos.
- Nunca eliminar mientras una sesión los utiliza.
- proteger explícitamente tracks pinned;
- mostrar espacio que se recuperará antes de eliminar;
- limpiar temporales huérfanos tras un periodo de seguridad;
- no borrar silenciosamente un set cuya regeneración no sea posible.

Estimación orientativa: cuatro stems estéreo de cinco minutos ocupan aproximadamente 202 MiB en PCM 16-bit antes de compresión. La UI calcula una estimación previa usando duración, formato y experiencia histórica del dispositivo.

---

# 22. Estados del pipeline PREP

```text
NOT_ANALYZED
QUEUED
DECODING
ANALYZING
SEPARATING_STEMS
WRITING_OUTPUTS
VALIDATING_OUTPUTS
READY
FAILED
CANCELLED
PAUSED_THERMAL
PAUSED_PLAYBACK
WAITING_FOR_STORAGE
```

UI de ejemplo:

```text
Electric Dreams

Analyzing stems
████████████░░░░ 72 %

Vocals ✓
Drums  ✓
Bass   ...
Music  ...

[CANCEL]
```

---

# 23. Procesamiento en background

La preparación se ejecuta fuera del mixer.

La cola vive en Room y sobrevive al proceso. El trabajo activo usa WorkManager y, cuando corresponde, un foreground service `mediaProcessing`. En Android moderno ese servicio no se considera ilimitado: debe manejar timeout, interrupción y reanudación.

Principios:

- una sola canción procesándose de forma pesada en móvil;
- cola de trabajo;
- progreso observable;
- cancelación;
- pausa automática si comienza una sesión;
- recuperación de trabajo incompleto.
- checkpoints por chunk;
- `Service.onTimeout()`;
- pausa por batería baja configurable;
- opción `solo mientras carga`;
- comprobación de almacenamiento antes de comenzar;
- notificación con progreso, pausa y cancelación.

---

# 24. Control térmico

La separación de stems puede calentar el dispositivo.

Política:

```text
THERMAL NORMAL
→ procesamiento normal

THERMAL MODERATE
→ reducir threads / prioridad

THERMAL SEVERE
→ pausar stems
```

Si el usuario comienza reproducción:

```text
Stem inference
↓
PAUSE / THROTTLE

Realtime playback
↓
PRIORIDAD ABSOLUTA
```

---

# 25. Pantalla MIXER

Es la pantalla principal y debe ser la más rápida de utilizar.

Los mockups de referencia establecen la dirección visual:

- Deck A azul y Deck B violeta.
- Dos decks simétricos.
- Waveform, BPM, pitch y transporte en la zona superior/media.
- Crossfader persistente cerca del borde inferior.
- Navegación inferior a MIXER, STEMS, FX, LIBRARY, PREP, EQ y SAMPLER.
- Panel avanzado lateral o pantalla dedicada cuando el ancho no permite mostrarlo sin reducir controles críticos.

Cada Deck mostrará:

- artwork;
- título;
- artista;
- BPM;
- waveform;
- posición;
- tiempo restante;
- Play/Pause;
- Cue;
- Sync;
- Pitch;
- Loop 4 / 8 / 16;
- Hot Cues principales o acceso a su pad;
- LOW / MID / HIGH;
- VOCAL / BASS / DRUMS / MUSIC.
- accesos directos INSTRUMENTAL y ACAPELLA mediante preset o menú corto;
- nivel y clipping del canal;
- botón CUE/PFL cuando exista salida compatible.

En la parte inferior:

- crossfader grande;
- navegación.

## 25.1 Jerarquía táctil

Prioridad 1, siempre visible:

- Play/Pause.
- Cue.
- Waveform y posición.
- Pitch.
- Sync.
- Stem shortcuts.
- Crossfader.

Prioridad 2:

- EQ 3 bandas.
- Gain.
- Loop.
- Hot Cues.
- PFL.

Prioridad 3 en panel o pantalla dedicada:

- EQ 6 bandas.
- Cadena de FX.
- Sampler avanzado.
- Routing.

## 25.2 Adaptación a pantallas

- `Compact landscape`: dos decks y controles esenciales; paneles avanzados ocupan pantalla completa.
- `Expanded landscape`: panel EQ/FX/Sampler lateral, como en el mockup combinado.
- Tablet: dos decks completos y panel contextual simultáneo.
- Ningún control crítico queda debajo de cutouts, cámaras o barras del sistema.

## 25.3 Gestos

- Tap: acción inmediata.
- Long press en stem: Solo.
- Arrastre horizontal de waveform: seek cuando el deck está detenido; política configurable durante play.
- Pinch: zoom de waveform si aporta valor.
- Doble tap en knob/fader: reset a unity o valor por defecto.
- Todos los gestos tienen alternativa visible; no se esconden funciones esenciales solo en long press.

---

# 26. Play / Pause

El transporte no se reinicializa.

```text
PLAY
↓
transport.running = true
```

La reproducción comienza desde el cursor actual en el siguiente callback disponible.

Pause mantiene:

- posición;
- loops;
- cue;
- configuración stems;
- EQ;
- FX.

---

# 27. CUE

V1:

- establecer un cue principal;
- pulsar CUE detenido -> volver al cue;
- mantener CUE -> reproducir temporalmente;
- soltar -> volver al cue.

Internamente:

```text
cueSample = 4,318,242
```

Futuro:

- Memory Cues con comentarios y saved loops.

## 27.1 Hot Cues

- Ocho slots por track.
- Color y etiqueta.
- Disparo cuantizado configurable.
- Guardado en frames y referencia de beatgrid.
- Comportamiento Gate o Trigger.
- Integración con Slip.
- Prevención de sobrescritura accidental mediante confirmación o undo.

---

# 28. Pitch / Tempo

Rango inicial recomendado:

- ±8 %.

Opciones futuras:

- ±6 %.
- ±8 %.
- ±10 %.
- ±16 %.
- Wide opcional solo si el time stretcher mantiene calidad suficiente.

Ejemplo:

```text
128 BPM × 1.02 = 130.56 BPM
```

El pitch fader incluye:

- center detent visual y háptico opcional;
- reset a 0 %;
- lectura BPM resultante;
- pitch bend/nudge momentáneo separado del tempo permanente.

---

# 29. Time stretching y Key Lock

Se necesita cambiar tempo sin alterar necesariamente el tono.

Definir una abstracción:

```cpp
class TimeStretchProcessor {
public:
    virtual void setTempoRatio(float ratio) = 0;
    virtual void setPitchScale(float scale) = 0;
    virtual void process(...) = 0;
};
```

Objetivo:

- `tempoRatio != 1`.
- pitch bloqueado cuando Key Lock está activo.
- sustituir la librería posteriormente sin cambiar DeckEngine.

SoundTouch es un candidato inicial por su orientación a tiempo real y soporte de Android; cualquier elección final debe revisarse también desde el punto de vista de licencia.

Benchmark del time stretcher:

- transitorios de batería;
- voces;
- bajos sostenidos;
- ratios habituales de ±8 % y extremos configurados;
- latencia de procesamiento;
- CPU con dos decks y todos los DSP activos;
- cambio dinámico de ratio sin clicks;
- licencia para la forma de distribución elegida.

---

# 30. SYNC

SYNC debe resolver dos problemas:

1. Igualar BPM.
2. Igualar fase del beatgrid.

Ejemplo:

```text
Deck A = 128 BPM
Deck B = 124 BPM
```

Ratio:

```text
128 / 124 ≈ 1.032258
```

B utiliza ese tempo ratio.

Después se corrige la fase:

```text
A: |1---2---3---4---|
B:   |1---2---3---4---|

          ↓

A: |1---2---3---4---|
B: |1---2---3---4---|
```

---

# 31. Master Deck

Estado conceptual:

```text
SYNC MASTER = A
```

Si A cambia de 128 a 130 BPM, B sigue al master mientras Sync esté activo.

El usuario podrá cambiar master o desactivar Sync.

SYNC no sustituye al control manual. Deben existir `Nudge -/+`, pitch fader y opción de sync solo BPM sin phase lock.

---

# 32. Loops

V1:

- 1 beat.
- 2 beats.
- 4 beats.
- 8 beats.
- 16 beats.
- 32 beats cuando el grid y memoria lo permitan.

```text
loopStart = beat[n]
loopEnd   = beat[n + beatCount]
```

El salto de `loopEnd` a `loopStart` debe ser sample-accurate y evitar clicks.

Los loops son una herramienta secundaria respecto a stems, pero se integran con:

- Quantize.
- Slip.
- halve/double.
- loop move por beats.
- saved loop posterior.

---

# 33. Stems rápidos dentro de MIXER

Botones de componentes:

```text
VOCAL | BASS | DRUMS | MUSIC
```

### Tap

Toggle ON/OFF.

### Long press

Solo.

Ejemplo:

```text
Long press DRUMS

VOCAL OFF
BASS  OFF
DRUMS ON
MUSIC OFF
```

Esta interacción debe ser una de las más rápidas de toda la app.

Accesos de preset recomendados:

```text
[ALL] [INSTRUMENTAL] [ACAPELLA] [RHYTHM] [DRUMS]
```

En pantallas compactas se muestra un preset principal y un selector corto. El usuario puede fijar sus dos presets favoritos en MIXER.

---

# 34. Pantalla STEMS

Permite mezcla fina de componentes.

Para cada deck:

```text
VOCAL
████████● 0 dB
[MUTE] [SOLO]

DRUMS
████████● 0 dB
[MUTE] [SOLO]

BASS
████████● 0 dB
[MUTE] [SOLO]

MUSIC
████████● 0 dB
[MUTE] [SOLO]
```

Cada fader modifica `stemGain`.

Rango práctico:

- +6 dB máximo.
- 0 dB unity.
- -∞ mute.

La pantalla también muestra:

- waveform individual por stem si está disponible;
- estado de calidad y modelo;
- indicador de suma/clipping;
- selector Deck A/B o vista doble según ancho;
- undo del último cambio de preset;
- opción link para aplicar una macro coordinada entre decks.

---

# 35. Presets de Stems

Presets iniciales:

- ALL.
- DRUMS SOLO.
- INSTRUMENTAL.
- ACAPELLA / VOCALS SOLO.
- RHYTHM: DRUMS + BASS.
- NO BASS.
- NO DRUMS.
- MUSIC SOLO.
- BASS SOLO.
- CUSTOM.

`INSTRUMENTAL`, `ACAPELLA` y `DRUMS SOLO` deben ser especialmente visibles.

## 35.1 Macros de transición

Una macro no genera música; interpola gains de stems durante un número de beats:

```text
FULL → INSTRUMENTAL durante 4 beats
INSTRUMENTAL → RHYTHM durante 8 beats
RHYTHM → DRUMS durante 4 beats
```

Requisitos:

- inicio cuantizado opcional;
- duración 1/2/4/8/16 beats;
- curva linear/equal-power;
- cancelación manual inmediata;
- el usuario puede tomar control de un fader durante la macro;
- estado visual inequívoco.

---

# 36. Transiciones suaves de stems

Un mute no debe saltar instantáneamente de 1.0 a 0.0.

Usar una rampa corta:

```text
1.0
0.8
0.6
0.4
0.2
0.0
```

Esto evita clicks derivados de discontinuidades.

La misma estrategia se aplica a:

- gains;
- crossfader;
- bypass de EQ;
- activación de FX cuando sea necesario.
- cambio Original/Stems;
- presets y macros;
- apertura/cierre del recorder.

---

# 37. EQ rápido de Deck

Tres filtros:

### LOW

Low shelf.

### MID

Peaking filter.

### HIGH

High shelf.

Implementación mediante biquads.

El EQ rápido está pensado para mezclar, no para corregir quirúrgicamente una canción.

Modo de aislamiento DJ opcional:

- rango mínimo `-∞` o kill para LOW/MID/HIGH;
- rango máximo limitado para conservar headroom;
- curvas y frecuencias de crossover definidas y testeadas, no dependientes del frame rate de UI.

---

# 38. EQ avanzado de seis bandas

Pantalla:

```text
60 Hz | 120 Hz | 400 Hz | 1 kHz | 4 kHz | 12 kHz
```

Rango:

```text
+12 dB
  0 dB
-12 dB
```

Funciones:

- seleccionar Deck A/B;
- ON/OFF;
- RESET;
- preset CUSTOM;
- guardar ajustes por track opcionalmente.

Orden de señal:

```text
STEMS
 ↓
TRACK EQ 6 BAND
 ↓
DJ EQ LOW/MID/HIGH
 ↓
FX
```

---

# 39. FX - arquitectura

Cada Deck dispone de un `FxRack`.

```text
Input
 ↓
Filter
 ↓
Echo / Delay
 ↓
Beat Roll
 ↓
Reverb
 ↓
Output
```

Los módulos desactivados deben evitar coste DSP innecesario cuando sea posible.

Cada módulo declara:

- latencia;
- memoria máxima;
- si conserva cola al bypass;
- parámetros realtime-safe;
- política al cambiar BPM;
- capacidad de reset sin click.

---

# 40. Filter

Primera implementación:

- Low Pass Filter.
- High Pass Filter.
- frecuencia ajustable.
- resonancia moderada.
- wet/dry si aporta valor.

Debe ser uno de los controles más inmediatos del FX screen.

---

# 41. Echo y Delay sincronizados

Todos los tiempos derivados del BPM.

Ejemplo:

```text
120 BPM
1 beat = 60 / 120 = 0.5 s
```

Delay 1/2:

```text
0.25 s
```

Internamente:

```text
delaySamples = sampleRate × delaySeconds
```

Opciones:

- 1/4.
- 1/2.
- 3/4.
- 1 beat.
- feedback;
- ping-pong opcional;
- freeze/echo-out;
- cola que puede continuar al cerrar el canal si el usuario activa post-fader FX.

---

# 42. Beat Roll

Utiliza un circular buffer.

Mientras se mantiene activo:

```text
LIVE AUDIO
████████████████████

       ↓ roll

████ ████ ████ ████
```

La posición real del track continúa avanzando.

Al liberar Beat Roll, la reproducción vuelve al punto donde habría llegado la canción original.

---

# 43. Reverb

V1:

- un algoritmo eficiente;
- Amount;
- Dry/Wet;
- presets simples como Room / Hall si no complican DSP.

No se necesita una reverb de estudio compleja.

---

# 44. FX Pad

Función de una fase posterior dentro de V1 si el rendimiento lo permite.

Concepto:

```text
        WET
          ↑
          │       ●
          │
          └──────────→ PARAMETER
```

X y Y modifican dos parámetros simultáneamente.

El FX Pad usa takeover seguro: al tocar, captura los valores actuales; al soltar, puede mantenerlos, volver al preset o ejecutar un release configurable.

---

# 45. Crossfader

Curva inicial: **equal power**.

Conceptualmente:

```text
A = cos(x × π / 2)
B = sin(x × π / 2)
```

Objetivo: evitar una caída perceptible de volumen al pasar por el centro.

Opciones futuras:

- Smooth.
- Linear.
- Sharp.

El crossfader puede asignar el sampler a master independiente o a uno de los lados. La UI muestra clipping del bus combinado, especialmente en el centro de la curva equal-power.

---

# 46. Headroom y Master Limiter

Mantener margen interno de mezcla.

Ejemplo:

```text
Deck processing target ≈ -6 dB headroom
```

El bus master:

```text
Deck A + Deck B
      ↓
Master Gain
      ↓
Limiter
      ↓
Output
```

El limiter se usa como protección ante clipping accidental, no como efecto creativo.

---

# 47. Pantalla LIBRARY

Campos principales:

```text
TITLE
ARTIST
BPM
KEY
DURATION
STATUS
```

Estados:

- STEM READY.
- INSTRUMENTAL READY.
- ANALYZED.
- NO STEMS.
- PROCESSING.
- MISSING.
- OUTDATED: cambió el archivo o la versión de análisis.
- ERROR.

Acciones rápidas:

- LOAD A.
- LOAD B.
- PREP.
- FAVORITE.
- PREVIEW / PFL.
- ADD TO QUEUE.
- DELETE PREPARED AUDIO.
- PIN PREPARED AUDIO.

La fila seleccionada muestra waveform y acciones rápidas sin obligar a abrir un menú contextual. `LOAD A` y `LOAD B` se mantienen como en los mockups.

---

# 48. Playlists

Iniciales:

- All Tracks.
- Techno.
- House.
- Favorites.
- Recent.

Además:

- playlists propias almacenadas en Room;
- una pista puede pertenecer a varias playlists;
- no es necesario alterar playlists del sistema operativo.

---

# 49. Búsqueda y filtros

Buscar por:

- título;
- artista;
- BPM;
- key.

Filtros:

- BPM mínimo/máximo;
- key;
- Stem Ready;
- Favorites;
- recientemente reproducidas.
- duración;
- instrumental/acapella ready;
- calidad de separación;
- modelo de stems;
- disponibilidad del archivo.

---

# 50. Recomendación simple de siguiente canción

No necesita IA generativa.

Ordenar por:

1. compatibilidad de BPM;
2. compatibilidad Camelot;
3. favoritos / historial opcional.
4. estado de preparación;
5. energía/loudness o etiqueta manual en una fase posterior.

Ejemplo:

```text
CURRENT: 128 BPM / 8A

NEXT TRACKS
1. Track X   128 BPM   8A
2. Track Y   129 BPM   9A
3. Track Z   127 BPM   8B
```

---

# 51. Audio routing

La app detectará los dispositivos de audio disponibles.

Pantalla conceptual:

```text
AUDIO OUTPUT

● Bluetooth speaker
○ Phone
○ USB DAC
```

Debe observar también el dispositivo efectivo utilizado por Android.

La selección es una preferencia, no una promesa absoluta. El sistema operativo puede elegir otra ruta o invalidar el stream. La UI diferencia:

```text
PREFERRED OUTPUT: USB DAC
ACTIVE OUTPUT: USB DAC
```

Si no coinciden, se informa sin bloquear la sesión.

## 51.1 Buses

- `MASTER`: mezcla enviada al público y al recorder.
- `CUE/PFL`: preescucha de Deck A/B y sampler antes del channel fader.
- `BOOTH` futuro: salida secundaria con gain propio.
- `RECORD`: tap definido del master, normalmente post-fader y post-limiter según opción.

## 51.2 Modos de cue

1. **Sin cue:** una única salida estéreo.
2. **Cue Mix:** auriculares compatibles reciben mezcla graduable CUE↔MASTER.
3. **Split Cue:** un canal para cue y otro para master, ambos mono.
4. **USB multicanal:** master y cue en pares separados cuando la interfaz lo soporte.

La app detecta capacidades y solo muestra modos realmente disponibles.

---

# 52. Bluetooth

Bluetooth se soporta como salida práctica para fiestas.

Limitación:

- introduce latencia variable.

No impide:

- mezcla;
- crossfade;
- stems;
- EQ;
- FX.

Sí complica:

- scratch;
- cue monitorizado con precisión extrema;
- beat juggling táctil ultra sensible.

Por eso esas funciones se excluyen inicialmente.

La UI muestra una advertencia no intrusiva de latencia Bluetooth. Las decisiones de sync y mezcla ocurren en el engine, pero la respuesta acústica a un toque puede llegar tarde. No se ofrece una cifra falsa de latencia exacta si el sistema no puede medirla de forma fiable.

---

# 53. Audio Focus y eventos del sistema

Gestionar:

- llamada entrante;
- otra aplicación de audio;
- pérdida de audio focus;
- desconexión Bluetooth;
- desconexión USB;
- auriculares retirados.

Política recomendada:

- pause/fade cuando Android exige perder focus;
- nunca reproducir inesperadamente después de recuperar focus si la UX no lo justifica;
- mostrar aviso de cambio de salida.

---

# 54. Playback Service

La sesión debe sobrevivir a apagados temporales de pantalla.

Crear un servicio foreground de reproducción:

```text
DJPlaybackService + MediaSession
```

Responsabilidades:

- poseer el AudioEngine;
- manejar audio focus;
- mantener sesión activa;
- exponer estado a UI;
- reaccionar al lifecycle de la app.
- publicar controles de parada/pausa seguros;
- mantener una notificación obligatoria durante reproducción;
- no iniciar audio automáticamente tras boot o restauración;
- reabrir el stream ante route change;
- rechazar audio focus si el estado de Android no permite solicitarlo.

---

# 55. Autosave de sesión

Persistir periódicamente:

- track Deck A;
- track Deck B;
- posiciones;
- BPM efectivo;
- pitch;
- crossfader;
- stems activos;
- stem gains;
- EQ;
- cue;
- loop;
- master selection.
- hot cues y quantize;
- routing y cue mix;
- sampler bank y pads cargados;
- recorder state sin reanudar grabación automáticamente;
- macros de stems y FX activos.

Tras reinicio:

```text
Restore previous session?
```

Restaurar estado, pero no comenzar audio automáticamente sin una acción clara del usuario.

## 55.1 Grabación de sesión

La grabación recibe PCM del bus master mediante un ring buffer separado. El callback no escribe archivos.

```text
Master Bus
   ├─► Oboe Output
   └─► Record Ring Buffer
             ↓
        Recorder Writer
             ↓
     WAV temporal / codec final
```

Funciones:

- Start/Stop explícito.
- Tiempo y espacio estimado.
- Marcadores de track change opcionales en metadata.
- WAV como formato seguro inicial; AAC/FLAC si el encoder y muxer cumplen los requisitos.
- Recuperación de grabación temporal tras cierre inesperado.
- Exportación mediante SAF.
- Nunca grabar audio protegido o fuentes no autorizadas.

---

# 56. Manejo de errores

## Archivo eliminado

```text
Track unavailable
[LOCATE] [REMOVE]
```

## Formato incompatible

```text
Unsupported audio format
```

## Poco espacio

```text
Stem analysis requires 320 MB
Available: 110 MB
```

## Fallo del modelo

```text
Stem analysis failed
[RETRY]
```

## Set de stems corrupto o desalineado

```text
Prepared stems failed validation
[REBUILD] [USE ORIGINAL]
```

La aplicación nunca carga parcialmente un set como READY.

## Temperatura

```text
Analysis paused - device too hot
```

## Bluetooth perdido

```text
Bluetooth disconnected
Audio moved to phone
```

## Buffer underrun

- registrar métrica;
- recuperar automáticamente;
- no bombardear al usuario con mensajes.

## Cambio de sample rate o dispositivo

- pausar/fade;
- reabrir stream;
- reconstruir conversión;
- prefill;
- reanudar solo si es seguro.

## Permiso SAF perdido

```text
Permission to this track was lost
[LOCATE] [REMOVE]
```

## Foreground processing timeout

- guardar checkpoint;
- detener el servicio dentro del plazo;
- dejar job en `PAUSED_SYSTEM`;
- informar cómo reanudar.

---

# 57. Settings

## Audio

- Crossfader curve.
- Pitch range.
- Key Lock default.
- Audio output.
- Audio buffer mode: Auto / Safe / Low latency.
- Cue mode y Cue/Master mix.
- AutoGain y target loudness.
- Limiter ON obligatorio en V1 o ajuste protegido.
- Recording format.

## Stems

- Quality.
- Prepared audio limit.
- Auto-analyze imports.
- Auto-analyze stems ON/OFF.
- separación 2/4 stems;
- solo mientras carga;
- pausa durante reproducción;
- modelo y versión instalados;
- borrar temporales / borrar preparados.

## Library

- rescaneo.
- carpetas / permisos cuando corresponda.

## UI

- landscape forzado en mixer;
- mantener pantalla encendida durante sesión opcionalmente.
- tamaño de controles;
- reducir animaciones;
- feedback háptico;
- colores de Deck A/B;
- panel avanzado lateral o pantalla completa;
- modo daltónico y contraste.

## Controller

- dispositivo MIDI conectado;
- perfil activo;
- test de entradas;
- takeover mode Soft/Pickup;
- reset de mapping.

---

# 58. Telemetría técnica local

Guardar métricas de diagnóstico local:

- audio underruns;
- callback average time;
- callback peak time;
- decoder starvation;
- memory usage;
- stem processing duration;
- stem failures;
- prepared-storage size;
- thermal pauses.
- route changes;
- recorder starvation;
- command queue saturation;
- stem alignment validation failures;
- time-stretcher CPU;
- callback p50/p95/p99 y peak.

No es necesario enviarlas a ningún servidor en V1.

---

# 59. Pruebas unitarias de DSP

## EQ

Entrada:

```text
Sine 60 Hz
```

Aplicar +6 dB y comprobar tolerancia de ganancia.

## Delay

Impulse:

```text
●____________________
```

Salida esperada:

```text
●______●______●______
```

## Crossfader

Verificar:

```text
x=0   → A=100%, B=0%
x=0.5 → curva esperada
x=1   → A=0%, B=100%
```

## Limiter

Probar señales >0 dBFS y confirmar ausencia de overflow/clipping duro en output.

---

# 60. Tests de sincronización de stems

Generar stems artificiales con un click en la misma muestra:

```text
Vocals click @ sample 100000
Drums  click @ sample 100000
Bass   click @ sample 100000
Music  click @ sample 100000
```

Ejecutar:

- play;
- pause;
- seek;
- loops;
- time stretch;
- sync;
- cambios de stem gain.

Los cuatro impulsos deben permanecer alineados.

Pruebas adicionales:

- stems con longitudes distintas deben ser rechazados o corregidos antes de READY;
- round-trip FLAC encode/decode mantiene frame count;
- seek simultáneo a los cuatro stems;
- cambio de preset durante time stretch;
- macro de stems cancelada a mitad;
- cambio Original↔Stems sin click y con política definida.

---

# 61. Stress tests

Caso máximo V1:

```text
Deck A
- 4 stems
- time stretch
- 6-band EQ
- DJ EQ
- Echo

Deck B
- 4 stems
- time stretch
- 6-band EQ
- DJ EQ
- Reverb

+
Sampler 8 pads
+
Recorder activo
+
Crossfader
+
Master limiter
+
Waveforms
```

Ejecutar durante 60 minutos en cada build candidata y un soak de 4-8 horas antes de release.

Validar:

- cero crashes;
- cero dropouts perceptibles;
- sin crecimiento sostenido de RAM;
- sin desincronización;
- temperatura aceptable;
- UI fluida.

---

# 62. Device testing

No depender solo del emulador.

Matriz mínima:

- Samsung gama alta.
- Pixel moderno.
- Android gama media.
- dispositivo con 6 GB de RAM;
- al menos dos versiones mayores de Android soportadas;
- tablet o pantalla de relación de aspecto distinta.

Probar:

- altavoz interno;
- Bluetooth;
- USB DAC cuando esté disponible;
- diferentes sample rates;
- pantalla bloqueada/desbloqueada;
- thermal throttling.
- llamada/notificación/audio focus;
- rotación y recreación de Activity;
- cambio repetido entre altavoz, Bluetooth y USB;
- controlador MIDI compatible;
- grabación prolongada;
- poca batería y poco almacenamiento.

---

# 63. Performance gates

No añadir una función nueva si rompe estos límites:

### Realtime callback

- p99 por debajo del 50 % del presupuesto del callback en el dispositivo mínimo.
- peak por debajo del deadline.
- cero allocations, file I/O y locks bloqueantes.

### Decoder

- cero starvation en el soak nominal.
- recuperación registrada en pruebas de presión controlada.

### UI

- objetivo 60 FPS;
- los frames lentos no pueden bloquear controles de transporte;
- waveform limita frecuencia de actualización si el dispositivo entra en modo térmico.

### Memoria

- sin leaks tras 100 cambios de track y 50 reaperturas de stream;
- presupuesto de RAM por módulo documentado.

### IA

- nunca compite con el realtime audio;
- respeta presupuesto de RAM, temperatura y almacenamiento;
- puede cancelarse y continuar desde checkpoint.

### Stems

- error máximo de alineación: un frame después de normalización;
- frame count idéntico;
- checksums válidos;
- ningún click en Mute/Solo/Preset;
- instrumental, acapella y drums superan evaluación auditiva definida.

### Recorder

- cero pérdida de frames en el soak;
- archivo final recuperable;
- parada por poco espacio antes de corromper la salida.

### Prioridad absoluta

```text
Playback > UI secundaria > análisis > stem inference
```

---

# 64. Plan de implementación por fases

Cada fase incluye implementación, pruebas automatizadas, pruebas en dispositivo y actualización de métricas. Hardening no se concentra únicamente al final.

## Fase -1 - Product y Technical Risk Spikes

Objetivo: reducir los riesgos que podrían invalidar el producto antes de construir toda la UI.

Spikes time-boxed:

- separar instrumental/acapella y cuatro stems en PC;
- convertir al menos un modelo candidato a ONNX o LiteRT;
- ejecutar una canción corta en el móvil objetivo;
- medir RAM, tiempo, temperatura y calidad;
- abrir Oboe a sample rate nativo;
- probar cambio altavoz↔Bluetooth y reapertura;
- comprobar viabilidad de PFL con USB/split cue;
- registrar licencias de time stretch y modelos.

**Criterio de salida:** decisión documentada sobre stems móviles, formato persistente, minSdk, dispositivos objetivo y funciones de routing garantizadas.

## Fase 0 - Proof of Concept

Implementar:

- proyecto Android + NDK;
- Oboe;
- abrir archivo;
- decoder;
- ring buffer;
- reproducir;
- play/pause;
- seek.
- apertura de stream nativo y error callback;
- reproducción desde URI de ContentResolver;
- resampling de un archivo 44.1 kHz a engine 48 kHz o configuración real;
- audio focus y servicio mínimo;
- métricas de callback y underrun.

**Criterio de salida:** una canción reproduce 60 minutos sin glitches, el callback cumple presupuesto y el engine se recupera de una reapertura controlada.

---

## Fase 1 - DeckEngine

Crear:

```text
DeckEngine
Transport
AudioClock
DecoderWorker
RingBuffer
Resampler
OriginalTrackSource
```

Funciones:

- load;
- play;
- pause;
- seek;
- gain.
- frame-accurate seek;
- prefill;
- comando realtime-safe;
- tests de transporte y decoder.

---

## Fase 2 - Dos decks

Añadir:

- Deck A.
- Deck B.
- Crossfader.
- Master Bus.
- Limiter.
- metering;
- gain staging;
- audio focus y route recovery de los dos decks.

**Milestone:** mezclar dos canciones manualmente.

---

## Fase 3 - Mixer UI

Implementar la pantalla principal:

- artwork;
- track info;
- waveform;
- play;
- cue;
- pitch;
- crossfader;
- load state.
- controles prioritarios definidos en la sección 25;
- adaptación compact/expanded;
- accessibility semantics;
- prueba multitouch y coalescing JNI.

Todavía sin stems.

---

## Fase 4 - Análisis musical

Orden:

```text
Waveform
↓
BPM
↓
Beatgrid
↓
Loudness / AutoGain
↓
Loop
↓
Sync
```

Incluir desde esta fase una biblioteca mínima Room/MediaStore/SAF; la UI avanzada de Library llegará después, pero la identidad de tracks no puede aplazarse.

---

## Fase 5 - Time Stretch

Añadir:

- tempo independiente de pitch;
- Key Lock;
- master/follower;
- Sync real.
- Key Shift;
- benchmark de calidad/licencia;
- nudge y sync BPM-only.

**Milestone:** app DJ convencional básica y usable.

---

## Fase 6 - Stem Proof of Concept

En PC:

```text
dataset techno + canciones vocales + material con referencia
↓
benchmark 2-stem y 4-stem
↓
seleccionar modelo
↓
generar instrumental, acapella y cuatro stems
```

---

## Fase 7 - Stem Mixer

Cargar stems previamente generados.

Implementar:

- `StemSource`.
- cuatro sources sample-locked.
- gain.
- mute.
- solo.
- selector Original/Stems;
- resampling y frame alignment;
- validación de frame count y checksums;
- Instrumental, Acapella, Rhythm y Drums presets.

**Milestone clave:** usar instrumental de A + acapella de B, y aislar drums de A mientras entra B, sin drift ni clicks.

---

## Fase 8 - STEMS UI

Implementar:

- botones rápidos en MIXER;
- pantalla STEMS;
- faders;
- mute;
- solo;
- presets;
- DRUMS SOLO.
- INSTRUMENTAL.
- ACAPELLA.
- RHYTHM.
- macros de transición básicas.
- waveform por stem en PREP.

---

## Fase 9 - PREP

Pipeline:

```text
Import
↓
Decode
↓
Analyze
↓
Separate
↓
Validate
↓
PersistentStemStore
```

Añadir:

- queue;
- progress;
- cancel;
- retry;
- persistent storage management;
- checkpoints;
- atomic commit;
- timeout de mediaProcessing;
- thermal y playback pause.

---

## Fase 10 - Inferencia de stems móvil

Portar el modelo seleccionado usando el backend que gane el spike; no se fija ONNX por anticipado.

Benchmark:

- CPU.
- GPU disponible.
- tiempo por minuto de audio.
- memoria.
- temperatura.
- consumo de batería.
- calidad.
- tamaño de app/modelo;
- compatibilidad de operadores;
- cancelación/checkpoints;
- impacto sobre reproducción si ambas tareas coinciden accidentalmente.

Si el modelo elegido no encaja, probar otro modelo o runtime manteniendo la interfaz `StemInferenceEngine`.

---

## Fase 11 - Library completa

Implementar:

- MediaStore;
- SAF;
- Room;
- búsqueda;
- filtros;
- playlists;
- Load A/B;
- estados de análisis.
- Preview/PFL;
- cola de preparación;
- pin/delete prepared audio;
- detección MISSING/OUTDATED;
- recomendación simple.

---

## Fase 12 - EQ

Orden:

1. LOW/MID/HIGH.
2. EQ avanzado de seis bandas.
3. presets por track si aportan valor.

---

## Fase 13 - FX

Orden recomendado:

1. Filter.
2. Echo.
3. Delay.
4. Beat Roll.
5. Reverb.
6. FX Pad.

Filter y Echo son prioritarios por su utilidad directa en techno.

---

## Fase 14 - Audio routing

Añadir:

- Bluetooth;
- USB;
- dispositivo actual;
- disconnect recovery;
- audio focus.
- PFL / Cue Mix;
- Split Cue;
- USB multicanal cuando sea compatible;
- reapertura de stream y restauración de sesión.

---

## Fase 14B - Sampler

Orden:

1. 8 pads en memoria predecodificada.
2. One-shot / Hold / Toggle.
3. Gain, trim, fades y choke groups.
4. Quantize.
5. Bancos persistentes.
6. Captura desde deck si supera pruebas realtime.

---

## Fase 14C - Recording

- record ring buffer;
- writer fuera de realtime;
- recuperación temporal;
- espacio disponible;
- WAV inicial y export SAF;
- metadata de sesión.

---

## Fase 14D - Controller Support

- subsistema MIDI desacoplado;
- input monitor;
- perfiles seleccionados;
- soft takeover;
- LED feedback cuando el controlador lo permita;
- conexión/desconexión sin detener audio;
- editor de mappings en una release posterior.

---

## Fase 15 - Hardening

Corregir:

- race conditions;
- underruns;
- leaks;
- edge cases de lifecycle;
- thermal;
- recuperación de sesión;
- archivos eliminados;
- prepared-store corruption;
- recorder starvation;
- command queue saturation;
- SAF permission loss;
- foreground-service timeout;
- controller disconnect;
- migraciones Room;
- actualización de modelo y reanálisis.

---

## Fase 16 - Pulido UX

Solo después de estabilizar audio:

- animaciones;
- microinteracciones;
- iconografía final;
- feedback háptico opcional;
- tutorial inicial;
- presets UX;
- polish de artwork y waveform.
- onboarding por nivel: básico, stems y avanzado;
- accesibilidad y modo alto contraste;
- validación contra los mockups de referencia;
- prueba de uso con una mano apoyada y landscape real.

---

# 65. Releases internas

## V0.0 - Risk Spikes

- Modelo 2/4-stem evaluado.
- Primer benchmark móvil.
- Decisión de runtime y licencias.
- Prueba de routing y sample rate.

## V0.1 - Audio Engine

- 1 Deck.
- Play.
- Pause.
- Seek.
- Resampler.
- OriginalTrackSource.
- Route recovery básico.

## V0.2 - Mixer

- 2 Decks.
- Crossfader.
- Waveforms.
- Pitch.

## V0.3 - DJ

- BPM.
- Beatgrid.
- Cue.
- Loops.
- Sync.
- EQ básico.
- Hot Cues.
- Quantize.
- AutoGain básico.

## V0.4 - Stems

- Vocals.
- Drums.
- Bass.
- Music.
- Mute.
- Solo.
- Instrumental.
- Acapella.
- Rhythm.
- Presets y macros básicas.

## V0.5 - Prep

- análisis.
- stems.
- PersistentStemStore.
- queue.
- validación, checkpoints y thermal.

## V0.6 - FX

- Filter.
- Echo.
- Delay.
- Reverb.
- Beat Roll.
- Sampler 8 pads.
- Grabación master.

## V0.7 - Standalone Mobile

- stem inference on-device si supera los gates.
- fallback a stems importados.

## V0.8 - Routing y Controller Beta

- PFL/Cue según hardware.
- Split Cue / USB multicanal.
- perfiles MIDI seleccionados.
- recovery completo de rutas.

## V0.9 - Release Candidate

- soak tests.
- migraciones.
- accesibilidad.
- onboarding.
- auditoría de licencias.
- matrix de dispositivos.

## V1.0

```text
MIXER     ✓
STEMS     ✓
FX        ✓
LIBRARY   ✓
PREP      ✓
EQ        ✓
SAMPLER   ✓
RECORD    ✓

Offline           ✓
Bluetooth         ✓
USB               ✓
2 decks           ✓
BPM / Sync        ✓
Loops             ✓
Stem generation   ✓
Session restore   ✓
Instrumental      ✓
Acapella          ✓
Hot Cues          ✓
Sampler           ✓
Master recording  ✓
```

---

# 66. Backlog inicial de implementación

```text
DJ-001  Crear proyecto Android / NDK
DJ-002  Integrar Oboe
DJ-003  Audio output callback
DJ-004  MediaExtractor decoder
DJ-005  PCM ring buffer
DJ-006  Deck transport
DJ-007  Play / Pause
DJ-008  Seek
DJ-009  Segundo Deck
DJ-010  Crossfader
DJ-011  Master limiter
DJ-012  Waveform analyzer
DJ-013  Mixer UI
DJ-014  BPM detector
DJ-015  Beatgrid
DJ-016  Loop engine
DJ-017  Time stretch
DJ-018  Sync engine
DJ-019  StemSource abstraction
DJ-020  4-stem Deck
DJ-021  Mute / Solo stems
DJ-022  DRUMS SOLO
DJ-023  Stems UI
DJ-024  Stem model benchmark
DJ-025  Prep pipeline
DJ-026  Stem cache
DJ-027  Library
DJ-028  3-band EQ
DJ-029  Advanced EQ
DJ-030  Filter
DJ-031  Echo
DJ-032  Delay
DJ-033  Beat Roll
DJ-034  Reverb
DJ-035  Audio routing
DJ-036  Session persistence
DJ-037  Stress tests
DJ-038  Stem inference Android
DJ-039  Thermal management
DJ-040  V1 QA
DJ-041  Spike ONNX/LiteRT en dispositivo
DJ-042  Auditoría de licencias de modelos y time stretch
DJ-043  Resampler y política de sample rate
DJ-044  Oboe disconnect/reopen state machine
DJ-045  OriginalTrackSource / PreparedStemSource
DJ-046  DeckDecodeCoordinator multi-stem
DJ-047  Frame alignment y padding
DJ-048  FLAC persistent stem writer
DJ-049  Atomic prepared-store commit
DJ-050  Checksums y corruption recovery
DJ-051  Instrumental preset
DJ-052  Acapella preset
DJ-053  Rhythm / No Drums / No Bass presets
DJ-054  Stem transition macros
DJ-055  Hot Cues 1-8
DJ-056  Quantize engine
DJ-057  Slip transport
DJ-058  Nudge / pitch bend
DJ-059  Loudness y AutoGain
DJ-060  Key Shift / Key Sync
DJ-061  PFL/Cue bus
DJ-062  Cue/Master mix
DJ-063  Split Cue
DJ-064  USB multichannel routing
DJ-065  Sampler engine
DJ-066  Sampler UI y bancos
DJ-067  Sampler quantize / choke groups
DJ-068  Master recorder ring buffer
DJ-069  Recorder writer y recovery
DJ-070  Export recording con SAF
DJ-071  MIDI input subsystem
DJ-072  Controller profile abstraction
DJ-073  Soft takeover y feedback
DJ-074  MediaSession integration
DJ-075  PreparationJob checkpoints
DJ-076  mediaProcessing timeout handling
DJ-077  Track MISSING/OUTDATED detection
DJ-078  SAF permission recovery
DJ-079  Adaptive compact/expanded layout
DJ-080  Accessibility y high contrast
DJ-081  Multi-touch y command coalescing
DJ-082  Soak test 8 horas
DJ-083  Route-change stress test
DJ-084  Recorder stress test
DJ-085  Stem blind listening benchmark
DJ-086  Release license manifest
DJ-087  Database migrations
DJ-088  Crash-safe session snapshots
DJ-089  Onboarding básico/stems/avanzado
DJ-090  V1 release candidate QA
```

`DJ-026` se interpreta como gestión del **PersistentStemStore**, no como almacenamiento en `cacheDir`.

---

# 67. Criterios de aceptación principales

Antes de considerar V1 usable deben cumplirse como mínimo:

## Audio

- Dos decks simultáneos sin glitches perceptibles.
- soak de 4-8 horas en release candidate.
- Crossfader sin clicks.
- Seek estable.
- Loops sample-accurate en condiciones normales.
- Sync estable en tracks correctamente analizados.

## Stems

- Cuatro stems perfectamente alineados.
- DRUMS SOLO en una interacción.
- INSTRUMENTAL y ACAPELLA en una interacción desde preset rápido.
- Instrumental A + acapella B reproducibles simultáneamente.
- Cambios Mute/Solo sin clicks.
- Macros de transición cancelables y sin clicks.
- Preparación de stems recuperable ante errores.
- Stems disponibles offline una vez procesados.

## Rendimiento

- UI fluida durante reproducción.
- Procesamiento de stems nunca provoca cortes de audio.
- Sin crecimiento sostenido de RAM.
- Thermal handling funcional.
- Sampler y recorder no rompen los gates del callback.

## Datos

- Biblioteca persiste correctamente.
- Stems y waveforms asociados mediante hash/versiones.
- Recuperación de sesión funcional.
- Persistencia atómica y recuperación de corrupción.
- Permisos SAF perdidos tratados sin crash.

## UX

- Cargar una canción en A/B requiere muy pocas acciones.
- Aislar drums requiere una acción clara.
- Obtener instrumental o acapella requiere una acción clara.
- Mixer usable sin abrir menús secundarios.
- controles táctiles esenciales cómodos en landscape compacto;
- panel lateral EQ/FX disponible solo cuando el ancho lo permita;
- ninguna función esencial depende exclusivamente de long press.

---

# 68. Estrategia recomendada de ejecución

La secuencia más segura es:

```text
0. Spike corto de stems, runtime, licencias y routing
1. Reproducir una canción original con Oboe + resampler
2. Dos decks + crossfader + limiter
3. Biblioteca mínima + waveforms
4. Cargar stems externos sample-locked
5. Instrumental + Acapella + Drums + Rhythm
6. Stems UI y transiciones creativas
7. BPM / Beatgrid / Time Stretch / Sync
8. Hot Cues / Quantize / Loops / Slip
9. PREP + PersistentStemStore + recovery
10. Inferencia móvil solo si supera gates
11. Library completa
12. EQ y FX
13. Sampler y Recording
14. PFL / Routing / Controller support
15. Hardening continuo + QA final
```

La **IA no debe ser la primera integración compleja**, pero sí debe evaluarse pronto mediante un spike barato para evitar construir el producto alrededor de una hipótesis no comprobada.

El primer gran objetivo es demostrar:

> Dos canciones pueden reproducirse, sincronizarse y mezclarse correctamente.

El segundo gran objetivo es demostrar:

> Una canción preparada puede reproducirse como cuatro stems sample-locked y es posible dejar únicamente `DRUMS` mientras entra la siguiente canción.

Y, con la prioridad corregida:

> La instrumental de una canción puede combinarse con la voz de otra, y el usuario puede pasar entre ALL, INSTRUMENTAL, ACAPELLA, RHYTHM y DRUMS sin clicks ni pérdida de sincronía.

Solo después se sustituye el proceso externo de stems por inferencia dentro del móvil.

Esta estrategia reduce el riesgo porque desacopla la parte experimental de ML de la parte determinista de audio en tiempo real.

---

# 69. Especificación completa del Sampler

## 69.1 Objetivo

El sampler añade elementos cortos sin convertir la app en un DAW. Casos:

- sirenas, impacts y risers;
- vocal chops;
- percusión adicional;
- drops o tags;
- captura de un fragmento memorable de un deck.

## 69.2 Modos de pad

- `ONE_SHOT`: reproduce completo tras el toque.
- `GATE`: reproduce mientras se mantiene pulsado.
- `TOGGLE`: primer toque inicia, segundo detiene.
- `LOOP`: repite un rango cuantizado.

## 69.3 Parámetros

- gain;
- pan futuro;
- trim start/end;
- fade-in/out;
- choke group;
- quantize Off/1/4/1/2/1 beat;
- color y nombre;
- salida Master/A/B;
- PFL cuando exista.

## 69.4 Motor

- Samples cortos predecodificados en PCM cuando el presupuesto de RAM lo permita.
- Samples largos mediante streaming y ring buffer.
- Polyphony limit definida.
- Voice stealing predecible.
- Cero file I/O en el callback.
- Disparo con timestamp del transport para quantize sample-accurate.

## 69.5 Captura desde Deck

La captura escribe desde un tap preseleccionado a un buffer fuera del callback. El usuario elige 1/2/4/8 beats o un rango manual. El resultado se valida, se recorta en beat boundaries y se guarda en el banco sin detener la reproducción.

---

# 70. Grabación, exportación y metadatos de sesión

## 70.1 Qué se graba

- Master estéreo.
- Opción pre-limiter solo para debug; usuario normal recibe señal protegida.
- Tracklist con timestamps si se conocen las cargas y crossfades.
- BPM master y fecha.
- No se guardan stems individuales en V1.

## 70.2 Estados

```text
IDLE → ARMING → RECORDING → FINALIZING → READY
                          ↘ FAILED_RECOVERABLE
```

## 70.3 Seguridad de datos

- Escribir primero en almacenamiento privado.
- Reservar margen mínimo de espacio.
- Finalizar o recuperar cabecera si la app termina inesperadamente.
- Exportar solo tras cerrar correctamente el writer.
- Eliminar temporales únicamente tras confirmación de exportación o descarte.

## 70.4 UX

- Indicador rojo persistente.
- Duración y tamaño estimado.
- Acción Stop suficientemente separada de controles de actuación.
- Confirmación al abandonar una grabación no finalizada.
- Share/Save mediante mecanismos del sistema, sin permisos amplios innecesarios.

---

# 71. Controladores MIDI y hardware DJ

Los mockups muestran un controlador tipo DDJ conectado. La arquitectura debe admitirlo aunque el soporte completo llegue por fases.

## 71.1 Abstracción

```kotlin
interface ControllerInput {
    val deviceId: String
    fun events(): Flow<ControllerEvent>
}

interface ControllerProfile {
    fun map(event: ControllerEvent): DjCommand?
    fun feedback(state: DjState): List<ControllerOutput>
}
```

## 71.2 Controles mapeables

- Play/Pause, Cue y Sync.
- Channel faders y crossfader.
- Gain y EQ.
- Pitch y nudge.
- Hot Cues.
- Loop size/active.
- Stem toggles y presets.
- FX on/off y amount.
- Sampler pads.
- PFL.

## 71.3 Soft takeover

Un knob físico no cambia bruscamente el valor de la app al conectar. En modo Pickup, el control empieza a afectar cuando cruza el valor actual.

## 71.4 Conexión y errores

- Descubrir USB MIDI y Bluetooth MIDI compatibles.
- Solicitar permiso USB cuando proceda.
- Hot-plug sin reiniciar el AudioEngine.
- Mostrar dispositivo y perfil activo.
- Desconexión no detiene la mezcla.
- Perfiles versionados y testeados por modelo exacto.

## 71.5 Límite explícito

El nombre o aspecto de un controlador en un mockup no implica compatibilidad automática. Cada dispositivo necesita un perfil o mapping genérico validado; el audio multicanal del controlador se trata aparte de sus mensajes MIDI.

---

# 72. Permisos, privacidad y seguridad

## 72.1 Permisos mínimos

- MediaStore: permiso granular de audio cuando sea necesario.
- SAF: acceso a archivos elegidos por el usuario y permiso persistente si el proveedor lo permite.
- Foreground services: tipos declarados para playback y media processing.
- Notificaciones según versión de Android.
- USB/MIDI solo cuando el usuario conecta un dispositivo.
- No solicitar acceso general a todos los archivos.

## 72.2 Privacidad

- Offline-first.
- Sin cuenta obligatoria.
- Sin subida de canciones por defecto.
- Telemetría técnica local en V1.
- Exportación manual de diagnóstico, redactando URIs/nombres si se comparte.

## 72.3 Contenido y formatos no confiables

- Tratar cualquier archivo importado como entrada no confiable.
- Límites de duración, canales, sample rate y tamaño.
- Capturar excepciones de MediaExtractor/MediaCodec por track.
- No construir rutas a partir del título o artista.
- Nombres de archivos exportados sanitizados.
- Dependencias nativas actualizadas y auditadas.

## 72.4 Integridad

- Checksums de stems.
- Versionado de schema y análisis.
- Migraciones Room probadas.
- Atomic writes.
- Nunca marcar READY antes de validar todos los outputs.

---

# 73. Especificación UX basada en los mockups

## 73.1 Navegación global

La barra inferior conserva acceso directo a:

```text
MIXER | STEMS | FX | LIBRARY | PREP | EQ | SAMPLER
```

En teléfonos compactos puede existir `MORE`, pero MIXER, STEMS y LIBRARY nunca deben quedar ocultos simultáneamente.

La barra superior muestra solo estado global útil:

- hora/sistema si se mantiene visible;
- controlador conectado;
- auriculares/CUE;
- salida activa;
- Bluetooth;
- batería;
- estado de grabación.

## 73.2 MIXER

Los mockups de dos decks son la base. Ajustes necesarios:

- añadir Gain y medidores sin reducir excesivamente Play/Cue;
- hacer visibles Instrumental/Acapella mediante dos slots de preset configurables;
- mostrar PFL cuando la ruta lo admita;
- separar pitch fader de waveform para evitar toques accidentales;
- hot cues pueden abrir un pad inferior en vez de ocupar permanentemente espacio;
- panel EQ lateral solo en ancho `Expanded`.

## 73.3 STEMS

La vista doble de ocho faders se mantiene para pantallas amplias. En compact landscape:

- selector A/B;
- cuatro faders grandes del deck elegido;
- miniestado del otro deck;
- presets persistentes arriba;
- instrumental/acapella siempre identificables por texto, no solo iconos.

## 73.4 PREP

La cola izquierda + detalle derecho del mockup es adecuada. Debe mostrar:

- tipo solicitado: análisis, 2-stem, 4-stem o ambos;
- progreso real por etapas;
- tiempo aproximado solo tras obtener suficiente historial;
- almacenamiento estimado;
- calidad/modelo;
- temperatura y motivo de pausa;
- preview de cada stem y validación;
- Retry, Pause, Cancel y Delete temporal.

## 73.5 LIBRARY

La tabla del mockup se mantiene con:

- búsqueda;
- filtros;
- playlists;
- waveform mini;
- BPM, key, duración y estado;
- Load A/B;
- Preview/PFL;
- Stem quality/status;
- menú de Prep, Pin y Delete Prepared Audio.

## 73.6 EQ

La pantalla dedicada de seis faders es válida. El panel lateral del mockup combinado se usa solo si cada fader conserva ancho táctil suficiente. Reset requiere protección contra toque accidental durante actuación.

## 73.7 FX

La pantalla del mockup se mantiene como rack visual:

- asignación A/B clara;
- tres efectos visibles por columna;
- FX Pad central;
- dry/wet master;
- beat division;
- orden de cadena visible;
- tail/post-fader indicado.

Los loops pueden aparecer como acceso auxiliar en FX, pero su estado principal pertenece al deck para evitar dos fuentes de verdad.

## 73.8 SAMPLER

Pantalla nueva coherente con los mockups:

- matriz 2×4 en móvil y 4×4 en tablet si se amplía;
- color por pad;
- banco activo;
- modo y quantize;
- master gain;
- edición mediante long press, con botón Edit visible alternativo.

## 73.9 Estados globales

- Nunca usar solo color azul/violeta para identificar deck; añadir A/B textual.
- Loading, Missing, Processing, Reconfiguring Output y Recording deben ser explícitos.
- Los controles temporalmente bloqueados muestran motivo.
- Si no hay stems, los botones abren PREP o explican `Play original`, no fallan en silencio.

---

# 74. Accesibilidad y ergonomía

- Targets táctiles mínimos consistentes con Android.
- Contraste suficiente en fondos negros.
- Texto A/B además de colores.
- Escalado de fuente sin cortar BPM o tiempos.
- TalkBack para botones, estados y sliders.
- Valor numérico accesible para faders y knobs.
- Haptic feedback opcional en center detent, cue y activación.
- Opción reducir animaciones.
- Wake lock solo durante sesión y configurable.
- Confirmación o undo para Delete Prepared Audio, Reset EQ y overwrite Hot Cue.

---

# 75. CI, calidad y estrategia de release

## 75.1 Pipeline

1. Build Kotlin/NDK para ABI objetivo.
2. Lint, ktfmt/detekt y análisis C++.
3. Unit tests Kotlin.
4. Unit tests DSP nativos.
5. Instrumented tests de Room/SAF/Services.
6. Golden tests de waveforms y estados UI.
7. Benchmarks en dispositivos dedicados para builds candidatas.
8. License manifest y SBOM.
9. Firma y distribución interna.

## 75.2 Sanitizers y diagnósticos

- ASan/UBSan en builds de prueba compatibles.
- ThreadSanitizer en componentes que puedan ejecutarse en host.
- StrictMode en debug Kotlin.
- Crash report opcional solo si se introduce más adelante con consentimiento.
- Botón para exportar diagnóstico local.

## 75.3 Canales

- Developer build.
- Internal alpha.
- Device beta.
- Release candidate.
- Production.

No se promociona una build si empeora los performance gates del AudioEngine.

---

# 76. Registro de riesgos

| Riesgo | Probabilidad | Impacto | Mitigación |
|---|---:|---:|---|
| Modelo móvil demasiado lento o grande | Alta | Crítico | Spike temprano, backends intercambiables, stems externos |
| Calidad insuficiente de instrumental/acapella | Media-alta | Crítico | Benchmark 2-stem/4-stem y prueba ciega |
| Glitches con ocho fuentes | Media | Crítico | Coordinators, prefill, gates, device matrix |
| Routing/PFL no disponible en cierto hardware | Alta | Alto | Capabilities UI, split cue/USB, no prometer rutas imposibles |
| Licencia incompatible | Media | Alto | License gate antes de integración |
| Almacenamiento excesivo | Alta | Medio-alto | Estimación, FLAC, límites, pin/LRU controlado |
| Thermal throttling | Alta | Alto | Pausa IA, checkpoints, playback prioritario |
| SAF pierde acceso | Media | Medio | Availability state y Locate |
| UI demasiado densa | Media | Alto | Compact/Expanded, jerarquía táctil y tests reales |
| Time stretch degrada audio | Media | Alto | Benchmark, rango seguro y backend reemplazable |
| Scope creep | Alta | Alto | Releases con gates y backlog priorizado |

---

# 77. Estimación y equipo

Estimación orientativa para una persona con experiencia Android pero aprendizaje parcial de audio/DSP:

| Resultado | Esfuerzo aproximado |
|---|---:|
| Risk spikes + POC de un deck | 1-2 meses |
| Mixer manual de dos decks | 2-4 meses acumulados |
| Core diferencial con stems externos | 4-7 meses acumulados |
| DJ MVP con sync, hot cues, EQ y library | 7-12 meses acumulados |
| PREP móvil, sampler, recording y routing | 10-16 meses acumulados |
| Producto completo y pulido descrito | 14-24+ meses acumulados |

Con un equipo pequeño ideal:

- 1 Android/Compose.
- 1 C++/DSP/audio.
- 1 ML/audio separation parcial o por proyecto.
- QA de dispositivos y diseño/UX compartidos.

Los plazos dependen especialmente de la experiencia en realtime audio y de la calidad exigida al separador.

---

# 78. Decisiones que deben cerrarse antes de producción

1. `minSdk` definitivo y matriz de dispositivos.
2. Modelo 2-stem y 4-stem seleccionado.
3. Backend ONNX/LiteRT/vendor y fallback.
4. Licencia del time stretcher.
5. Formato/bit depth persistente.
6. Comportamiento al cambiar Original↔Stems.
7. PFL garantizado o feature dependiente de hardware.
8. Primeros controladores soportados.
9. Presupuesto máximo de RAM, almacenamiento y temperatura.
10. Criterios auditivos para instrumental, acapella, drums y bass.
11. Formato de grabación.
12. Alcance exacto de V1 pública frente a V1 completa.

---

# 79. Referencias técnicas útiles

- Android Oboe / audio de baja latencia: https://developer.android.com/games/sdk/oboe
- Android NDK audio: https://developer.android.com/ndk/guides/audio
- MediaExtractor: https://developer.android.com/reference/android/media/MediaExtractor
- MediaStore: https://developer.android.com/training/data-storage/shared/media
- Storage Access Framework: https://developer.android.com/guide/topics/providers/document-provider
- Audio focus: https://developer.android.com/media/optimize/audio-focus
- Foreground service timeouts: https://developer.android.com/develop/background-work/services/fgs/timeout
- Background playback con MediaSessionService: https://developer.android.com/media/media3/session/background-playback
- Android MIDI: https://developer.android.com/media/audio/midi
- ONNX Runtime Mobile: https://onnxruntime.ai/docs/get-started/with-mobile.html
- ONNX Runtime XNNPACK: https://onnxruntime.ai/docs/execution-providers/Xnnpack-ExecutionProvider.html
- LiteRT Android: https://ai.google.dev/edge/litert/android
- python-audio-separator: https://github.com/nomadkaraoke/python-audio-separator
- SoundTouch: https://www.surina.net/soundtouch/
- Rubber Band: https://breakfastquay.com/rubberband/

---

# 80. Resumen ejecutivo

El producto debe construirse alrededor de cinco capas desacopladas:

1. **Realtime Audio Engine** - estable, determinista y con prioridad absoluta.
2. **Track Preparation** - análisis, beatgrid, waveform y stems fuera del realtime path.
3. **Persistent Media Store** - URIs, metadatos, stems validados, session snapshots y recovery.
4. **Mobile UI** - controles grandes, rápidos y centrados en mezclar y aislar stems.
5. **Platform Integration** - MediaSession, routing, audio focus, MIDI y foreground services.

La funcionalidad distintiva de V1 será:

```text
DECK A -> INSTRUMENTAL
           +
DECK B -> ACAPELLA / VOCALS
           ↓
      REMIX / TRANSICIÓN DJ
```

También debe poder reducir una canción a `RHYTHM` o `DRUMS` para introducir el siguiente track. Si estas interacciones son rápidas, estables y suenan bien, el núcleo diferencial del producto está validado.
