# Hitos y tareas de implementación

**Estado:** plan ejecutable previo a implementación
**Arquitectura normativa:** `docs/architecture.md`

## 1. Reglas del roadmap

- Los hitos se completan en orden salvo prototipos explícitamente paralelizables.
- Un hito termina únicamente con evidencia automática y de dispositivo; “funciona en mi emulador” no es aceptación.
- Un gate fallido activa el fallback indicado, no una expansión silenciosa de alcance.
- Hardening, métricas, accesibilidad y documentación forman parte de cada hito.
- El Core Release acaba en M12. M13-M18 son capacidades standalone/avanzadas y M19 es el release gate público.

## 2. Evidencia común por hito

Cada hito debe adjuntar:

- build/commit identificable y configuración de dispositivo;
- tests ejecutados y resultados;
- métricas antes/después cuando toque audio, UI o memoria;
- actualización de ADR si cambia una decisión;
- actualización de schema/contratos/documentación cuando corresponda;
- lista de licencias de cualquier dependencia, modelo o peso añadido.

## 3. Matriz de entregas

```text
R0 Riesgos          M00-M01
R1 Audio base       M02-M05
R2 Stems Core       M06-M09
R3 DJ Core          M10-M12
R4 Standalone       M13
R5 Performance      M14-M18
R6 Public release   M19
```

## M00 — Cierre de riesgos de producto y tecnología

**Objetivo:** resolver las decisiones capaces de invalidar el producto antes del scaffolding completo.

Tareas:

- P01 Oboe/routing/sample-rate en un Pixel, Samsung y gama media candidata.
- P02 decode/seek desde MediaStore y al menos dos proveedores SAF.
- P03 bake-off y auditoría de licencia de time stretch.
- P04 benchmark ciego 2/4-stem en dataset versionado.
- P05 spike ONNX Runtime vs LiteRT en tres dispositivos.
- P06 FLAC 16/24 bit y round-trip de alineación.
- P07 Split Cue y una interfaz USB multicanal candidata.
- P08 wireframes funcionales en tamaños reales.
- P09 mismo proceso vs `:prep` si la inferencia ya puede ejecutarse.
- P10 baseline BPM/beatgrid.
- Escribir ADRs y una matriz de licencia/modelos/dispositivos.

Aceptación verificable:

- Cada P01-P10 tiene resultado, datos, comando/protocolo reproducible y decisión/fallback.
- Existe una lista cerrada de formatos Core, dispositivo mínimo y presupuesto inicial de RAM/callback.
- Se elige time stretcher o se declara explícitamente “pitch sin key lock” para el primer build.
- Se elige runtime/modelo móvil o se declara `ExternalStemsOnly` sin bloquear M01.
- UX demuestra Play/Cue/Sync/presets/crossfader a >=48 dp en 360 dp de alto.

## M01 — Scaffold reproducible y fronteras de módulos

**Objetivo:** crear el proyecto compilable sin implementar producto.

Tareas:

- Crear los módulos definidos en arquitectura y version catalog.
- Configurar Kotlin, Compose, Room, CMake, NDK y ABI `arm64-v8a`.
- Integrar Oboe sin abrir todavía audio de producto.
- Configurar DI en `:app` y fakes de `AudioEngine`/repositorios.
- Añadir lint, formato Kotlin/C++, unit tests JVM/native e instrumented test vacío.
- Añadir license inventory y SBOM task.

Aceptación verificable:

- `assembleDebug`, `assembleRelease`, tests JVM y tests C++ host pasan desde checkout limpio.
- El grafo Gradle no contiene ciclos y cumple las reglas de dependencia.
- `:feature:*` compila usando `FakeAudioEngine`, sin depender de `:audio:engine`.
- El APK contiene solo `arm64-v8a` en el flavor de dispositivo inicial.
- CI reproduce los mismos comandos.

## M02 — Oboe output y supervisor de stream

**Objetivo:** validar el realtime path mínimo con una señal sintética.

Tareas:

- Implementar `OboeAudioSink`, callback, `StreamSupervisor` y métricas.
- Generar tono/impulso desde buffer preasignado.
- Implementar open/start/stop y error/disconnect callback.
- Registrar configuración solicitada y efectiva.
- Añadir diagnóstico de xrun y callback p50/p95/p99/peak.

Aceptación verificable:

- Tono estéreo continuo 60 min en dispositivo mínimo sin incremento de xrun.
- Callback p99 <50 % del deadline y peak <80 %.
- Auditoría/instrumentación confirma cero allocation, I/O, log y bloqueo en callback.
- Cincuenta ciclos open/start/stop no crashean ni aumentan memoria sostenidamente.
- Desconexión simulada produce DISCONNECTED/RECONFIGURING, nunca uso de stream liberado.

## M03 — Una fuente original y transporte

**Objetivo:** reproducir un archivo real con posición canónica estable.

**Estado 2026-08-23:** en curso. Existe un vertical slice NDK Media + Oboe para fuente original, descriptor SAF/FD duplicable, SourceFrame, prefill, Play/Pause/SetCue/Seek y waveform derivada. Quedan la matriz completa de formatos Core, fixtures DSP host y el soak/benchmark de aceptación.

Tareas:

- Implementar `NdkMediaDecoder`, resampler, ring buffer y decoder worker.
- Implementar `DeckTimeline` en source frames.
- Load asíncrono en dos fases, play/pause/seek y prefill.
- Probar MP3, AAC/M4A, WAV y FLAC seleccionados en M00.
- Añadir fixtures sintéticos con impulsos conocidos.

Aceptación verificable:

- Cada formato Core reproduce 60 min o su duración completa sin starvation nominal.
- Play/pause conserva source frame; seek aterriza dentro de la tolerancia ADR-P02.
- Archivo 44.1 kHz reproduce en salida 48 kHz sin cambio de duración fuera de tolerancia.
- El callback no abre/lee archivos directamente.
- Fuente corrupta o no seekable devuelve error tipado o activa staging; no crashea.

## M04 — Reapertura de ruta, focus y servicio

**Objetivo:** hacer que el motor sobreviva al lifecycle real de Android.

Tareas:

- Crear `DJPlaybackService` dueño del engine.
- Integrar audio focus, notificación y MediaSession master.
- Implementar cambio altavoz/Bluetooth/USB, reopen, prefill y fade-in.
- Separar output preferido/activo.
- Conectar/desconectar Activity sin destruir sesión.

Aceptación verificable:

- Cien recreaciones de Activity no duplican engine/service ni pierden posición.
- Veinte cambios de ruta de la matriz P01 recuperan o terminan en error explícito sin crash.
- Un cambio de sample rate conserva source position dentro de un frame canónico.
- Pérdida de focus aplica la política aprobada y nunca reanuda inesperadamente.
- Playback con pantalla apagada funciona con notificación correcta.

## M05 — Dos decks, crossfader y master seguro

**Objetivo:** primera mezcla manual completa sin stems.

Tareas:

- Instanciar Deck A/B y coordinadores independientes.
- Implementar gain, channel fader, crossfader equal-power, meters y limiter.
- Coalescer de parámetros continuos y snapshots a 20-30 Hz.
- Tests DSP de curvas, suma, headroom y limiter.
- Stress load/seek/play simultáneo.

Aceptación verificable:

- Dos pistas reproducen 60 min sin xrun/starvation en dispositivo mínimo.
- Crossfader cumple extremos y centro equal-power con tolerancia DSP documentada.
- Barridos de fader/gain no producen clicks en fixture ni escucha.
- Señal por encima de 0 dBFS no genera NaN/overflow y el master queda dentro del ceiling.
- Saturar gestos no llena la command queue; se observa coalescing y último valor correcto.

## M06 — Identidad de tracks, Room y biblioteca mínima

**Objetivo:** cargar música de forma persistente y segura.

**Estado 2026-08-23:** completado. El vertical slice incluye schema Room 1, `TrackStore` con mappers/DAO, puerto de repositorio en dominio, identidad SHA-256 + fingerprint rápido en background, deduplicación por hash, estados `AVAILABLE/MISSING/OUTDATED`, filas persistidas y `Load A/B`. Pasan los tests JVM, DAO instrumentados y tests instrumentados de importación, reinicio de contenedor, deduplicación, recuperación mediante una URI nueva, revalidación y apertura del schema 1 exportado con datos fixture. En Samsung SM-G781B se verificaron `MISSING`, recuperación sin duplicado, `OUTDATED` y vuelta a `AVAILABLE` con restauración del hash original.

Tareas:

- Crear schema 1, repositories y mappers.
- Importar desde MediaStore y SAF con permiso persistente.
- Calcular fingerprint/hash en background.
- Implementar estados AVAILABLE/MISSING/OUTDATED.
- UI mínima de búsqueda y Load A/B.

Aceptación verificable:

- Importar, cerrar proceso y reabrir conserva tracks y permisos compatibles.
- Mover/borrar/cambiar un archivo produce MISSING/OUTDATED sin crash.
- Dos URIs del mismo contenido se detectan según política ADR.
- Load A/B desde Library alcanza estado confirmado en engine.
- Tests de DAO y apertura compatible del schema 1 pasan con datos fixture; la primera migración real `1→N` será gate del hito que introduzca schema `N`.

## M07 — Mixer UI adaptativa y waveform

**Objetivo:** interfaz operable en teléfono horizontal real.

**Estado 2026-08-23:** en curso. El shell landscape-first, rail lateral, targets accesibles, waveform con cursor fijo y transporte real están probados en Samsung SM-G781B. Faltan screenshot tests automatizados por clase de ventana y macrobenchmark baseline.

Tareas:

- Implementar shell único y destinos MIXER/LIBRARY/PREP.
- Dibujar waveform multiresolución y cursor desde snapshot.
- Añadir Play/Pause, Cue básico, seek, gain, pitch visual y crossfader.
- Layout Compact/Medium/Expanded, insets, multitouch y TalkBack.
- Screenshot y macrobenchmark baseline.

Aceptación verificable:

- P08 matrix no recorta controles críticos ni solapa cutouts/system bars.
- Targets críticos >=48 dp; TalkBack anuncia deck, acción, estado y valor.
- Waveform no asigna buffers grandes por frame ni bloquea transporte.
- Dos dedos pueden mover crossfader y un control de deck sin perder eventos finales.
- Screenshot tests cubren vacío/loading/loaded/error y tres tamaños.

## M08 — Prepared store e importación de stems externos

**Objetivo:** preparar sets fiables sin inferencia móvil.

Tareas:

- Implementar manifest versionado, pending directory y commit atómico.
- Importar cuatro FLAC/WAV externos y normalizar frame count/sample rate.
- Validar checksums, round-trip, priming/padding y suma.
- Añadir LRU/pin y recuperación de temporales huérfanos.
- Implementar `PreparedStemSource` y load en dos fases.

Aceptación verificable:

- Cortar el proceso en cada paso nunca produce READY parcial.
- Corrupción de cualquier asset invalida el set completo y permite Use Original/Rebuild.
- Cuatro impulsos quedan alineados a <=1 source frame tras encode/decode.
- Poco espacio falla antes de sobrescribir datos válidos.
- Un set READY funciona offline y tras reinicio del proceso.

## M09 — Stem mixer y UX diferencial

**Objetivo:** validar la propuesta principal del producto.

Tareas:

- Coordinador de cuatro decoders por deck con índice común.
- Gains, mute, solo y ramps realtime-safe.
- Presets ALL/INSTRUMENTAL/ACAPELLA/RHYTHM/DRUMS.
- Pantalla STEMS y dos accesos configurables en MIXER.
- Original↔Stems mediante transición segura definida por ADR.

Aceptación verificable:

- Instrumental A + acapella B reproduce 60 min sin drift/starvation.
- Test de impulsos conserva <=1 frame tras play, seek y 100 cambios de preset.
- Cada preset principal requiere una interacción desde MIXER.
- Mute/Solo/Preset no produce click según fixture y escucha ciega.
- Si no hay stems, la UI ofrece PREP/Use Original y nunca deja un control muerto.

## M10 — Waveform analítica, BPM y beatgrid editable

**Objetivo:** disponer de tiempo musical verificable antes de sync.

Tareas:

- Generar waveform levels persistentes.
- Implementar/seleccionar detector BPM y beatgrid de tempo constante.
- Añadir confidence, ×2/÷2, tap BPM, downbeat y shift manual.
- Versionar grid e invalidar referencias derivadas de forma explícita.
- Visualizar beats/bars en waveform.

Aceptación verificable:

- Dataset P10 cumple error BPM/grid acordado para el género Core.
- Corrección manual permite alinear todos los casos rechazados del dataset estable.
- Reanálisis con nueva versión marca datos previos OUTDATED sin borrado destructivo.
- Beats se almacenan en source frames y no cambian al cambiar output sample rate.
- UI distingue confianza baja y no activa sync silenciosamente sobre grid inválido.

## M11 — Time stretch, pitch, nudge y sync

**Objetivo:** mezcla DJ convencional estable.

Tareas:

- Integrar el backend elegido detrás de `ITimeStretchProcessor`.
- Pitch ±8 %, key lock si fue aprobado y latencia compensada.
- Master/follower, BPM-only, phase sync y nudge momentáneo.
- Aplicar cambios suaves y límites por calidad/carga.
- Stress con dos decks y ocho stem decoders.

Aceptación verificable:

- Dos tracks con grids válidos mantienen error de fase bajo el umbral ADR durante 30 min.
- ±8 % cumple evaluación auditiva y presupuesto CPU de P03.
- Nudge no cambia el pitch permanente y converge sin salto.
- Latencia del processor se compensa en cue/beatgrid.
- Cambiar master/desactivar sync no produce click ni salto de source position.

## M12 — Core Release candidate

**Objetivo:** consolidar el producto diferencial sin ML móvil obligatorio.

Tareas:

- Autosave transaccional y restore sin autoplay.
- Empty/error/recovery states completos.
- Soak 4 horas de escenario Core.
- Accessibility, performance y storage audit.
- Manual de importación de stems externos y diagnóstico local.

Aceptación verificable:

- Flujo Import → Load A/B → Mix → Instrumental/Acapella/Drums → Restore completo en dispositivo limpio.
- Soak Core 4 h con xrun atribuible=0, sin drift y sin crecimiento sostenido de RAM.
- Cien track swaps y cincuenta route reopen sin crash/leak.
- Permiso perdido, source corrupta, set corrupto y poco espacio tienen recuperación verificada.
- Licencias/SBOM/notices completos para todo lo distribuido.

## M13 — PREP e inferencia móvil condicionada

**Objetivo:** convertir el Core en standalone solo si P04/P05 lo permiten.

Tareas:

- Pipeline staging/decode/analyze/separate/write/validate/commit.
- WorkManager + foreground service `mediaProcessing` con checkpoints/timeout.
- Thermal/battery/storage policy y pausa por playback.
- Integrar exactamente un backend de producción.
- UI PREP faltante en mockups: cola, detalle, etapas, Retry/Pause/Cancel.

Aceptación verificable:

- Canción objetivo se prepara offline dentro de tiempo/RSS/térmica de P05 en cada dispositivo soportado.
- Cancelación y timeout en cada chunk reanudan sin repetir trabajo ya confirmado ni dejar READY parcial.
- Iniciar playback pausa/throttle PREP y no cambia los gates de M12.
- Modelo/pesos/runtime tienen licencia redistribuible y hashes versionados.
- Si un dispositivo no cumple, capability se oculta/deshabilita con explicación y stems externos siguen funcionando.

## M14 — Cues, loops, quantize y slip

**Objetivo:** herramientas de performance temporal sobre una única fuente de verdad.

Tareas:

- Cue principal y ocho hot cues.
- Loops 1/2/4/8/16/32, halve/double y prefetch.
- Quantize y slip position.
- Persistencia ligada a versión de beatgrid.

Aceptación verificable:

- Fixture de impulsos prueba boundary de loop dentro de tolerancia sample-accurate.
- CUE gate vuelve al source frame exacto acordado.
- Slip vuelve a la posición teórica tras hot cue/loop/roll.
- Editar grid invalida/recalcula cues cuantizados de acuerdo con política visible.
- Cien disparos cuantizados no saturan queue ni desalinean stems.

## M15 — EQ y FX prioritarios

**Objetivo:** añadir color de mezcla sin romper realtime.

**Estado 2026-08-25:** iniciado. DJ EQ LOW/MID/HIGH con kill y trim por deck implementado
end-to-end (DSP one-pole complementario en el engine, parámetros continuos 2..9 vía JNI,
mapeo control→ganancia testeado en JVM, knobs del mixer conectados; ver ADR-0004). Pendiente:
tests C++ host de respuesta de filtro, medición p99/peak en dispositivo mínimo, Filter/Echo
y pantallas FX.

Tareas:

- DJ EQ LOW/MID/HIGH con kill definido.
- Filter y Echo primero; Delay después.
- EQ seis bandas, Beat Roll y Reverb solo si hay presupuesto.
- Automatización/bypass suave, tail y divisiones por beat.
- Pantallas EQ/FX adaptadas desde mockups.

Aceptación verificable:

- Tests de respuesta de biquads, impulso de delay, tail y bypass pasan tolerancias.
- Activar/desactivar cada nodo no hace allocation en callback ni click medible/audible.
- Escenario máximo aprobado mantiene callback p99/peak bajo gates.
- Estado de loop es único aunque se muestre acceso en FX.
- En Compact, controles mantienen 48 dp y no se fuerza panel lateral.

## M16 — Recording y exportación

**Objetivo:** grabar el master sin I/O realtime.

Tareas:

- Record ring buffer, writer WAV y estados ARMING/RECORDING/FINALIZING.
- Control de espacio, recuperación de temporal y metadata de sesión.
- Export SAF/Share tras cierre correcto.

Aceptación verificable:

- Grabación de 2 h no pierde frames ni cambia gates del callback.
- Simular proceso muerto produce archivo recuperable o error explícito, nunca READY corrupto.
- Poco espacio detiene limpiamente antes de corromper header/audio.
- Export no elimina el temporal hasta confirmar destino.
- Restore nunca reanuda grabación automáticamente.

## M17 — Sampler

**Objetivo:** ocho pads previsibles sin convertir el producto en DAW.

Tareas:

- One-shot/Gate/Toggle, voice limit/stealing y samples cortos predecodificados.
- Gain, trim, fades, choke groups, quantize y bancos Room.
- Pantalla 2×4 Compact / adaptativa.
- Captura desde deck solo tras spike específico.

Aceptación verificable:

- Ocho pads simultáneos respetan voice policy y gates de callback.
- Quantize cae dentro de la tolerancia de beat aprobada.
- Samples largos nunca hacen I/O en callback.
- Reinicio restaura banco pero no dispara audio.
- Captura, si se habilita, no pierde frames del master ni deck.

## M18 — Routing profesional y controladores

**Objetivo:** capacidades de hardware honestas y verificadas.

Tareas:

- Capabilities UI, preferred/active route y Split Cue.
- USB multicanal solo para perfiles P07.
- MIDI input, profile mapping, soft takeover y hot-plug.
- Publicar lista exacta de dispositivos/controladores probados.

Aceptación verificable:

- UI nunca ofrece una ruta no detectada ni afirma que preferred=active sin verificar.
- Split Cue tiene asignación L/R, nivel y crosstalk dentro del umbral del perfil.
- Cada interfaz USB soportada pasa 60 min y 20 hot-plugs.
- Desconectar MIDI no detiene audio; reconectar no salta parámetros gracias a pickup.
- Un nombre mostrado en mockup no aparece como “compatible” sin perfil y prueba.

## M19 — Release público y hardening

**Objetivo:** release verificable, recuperable y legalmente distribuible.

Tareas:

- Soak 8 h del escenario máximo incluido.
- Device/route matrix, migraciones Room y upgrade desde versión anterior.
- ASan/UBSan compatibles, StrictMode, leak/race audit.
- Accessibility, onboarding, high contrast y reduced motion.
- Security/input fuzzing razonable para contenedores soportados.
- SBOM, notices, privacy, Play compliance y release checklist.

Aceptación verificable:

- Cero crash, deadline miss, xrun atribuible, desalineación o pérdida de recorder en soak.
- Sin crecimiento sostenido de RAM tras 100 cargas, 50 reopen y sesión de 8 h.
- Todas las migraciones preservan biblioteca, cues, prepared sets y snapshots.
- Matriz de errores crítica pasa en dispositivo real.
- Todos los gates incluidos en release tienen evidencia archivada; capabilities fallidas permanecen fuera.

## 4. Backlog deliberadamente posterior

- Scratch/jog wheel complejo.
- Cuatro decks.
- Streaming/DRM.
- Cloud/account sync.
- Video y grabación multipista.
- Editor genérico de mappings MIDI.
- Tempo maps arbitrarios para material en vivo.
- Separación realtime durante playback.
- FX Pad avanzado, cadena libre y secuenciador de sampler.

Estas tareas requieren un nuevo documento de alcance; no se incorporan “aprovechando” otro hito.
