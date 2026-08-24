# ADR-0001: Protocolo P01 para Oboe, rutas y sample rate

- **Estado:** Bloqueado; pendiente de ejecución en dispositivos físicos
- **Fecha:** 2026-08-23
- **Tarea:** P01 — Oboe/routing/sample-rate
- **Dependencias:** Ninguna

## Contexto

P01 es el primer prototipo desbloqueado de M00. Debe cerrar la política de
buffer, el dispositivo mínimo y las rutas soportadas antes de iniciar M01.
La arquitectura exige conservar el sample rate efectivo que devuelva la ruta,
mantener separados `preferredOutput` y `activeOutput`, y tratar PFL/USB como
capacidades verificadas, no como promesas.

Este ADR define el protocolo y el registro de evidencia. No convierte la falta
de mediciones en una decisión arquitectónica.

## Protocolo reproducible

### Matriz

Ejecutar el mismo build release `arm64-v8a` en:

1. un Pixel soportado;
2. un Samsung soportado;
3. una gama media candidata.

Para cada dispositivo, probar las rutas que el dispositivo exponga:

- salida integrada;
- Bluetooth;
- USB/DAC, si está disponible.

Registrar por ejecución el modelo anonimizado, API, ABI, ruta solicitada,
ruta efectiva, modo de sharing, performance mode, sample rate, burst,
buffer y versión del build. No registrar URIs, nombres personales ni datos
innecesarios del dispositivo.

### Ejecución

1. Abrir un stream estéreo con Oboe solicitando low latency y exclusive sin
   fijar previamente sample rate ni frames por callback.
2. Reproducir una señal sintética continua preasignada durante 60 minutos por
   ruta.
3. Recoger fuera del callback las métricas de xrun y tiempo de callback
   p50/p95/p99/peak.
4. Confirmar mediante instrumentación que `onAudioReady` no asigna ni libera
   memoria, no hace I/O, logging, JNI, locks bloqueantes ni espera.
5. Repetir 20 cambios controlados entre rutas disponibles y 20 ciclos de
   desconexión/reapertura cuando el hardware permita simularlos. Confirmar que
   la posición y el estado de sesión no se leen desde un stream liberado.
6. Ejecutar el mismo procedimiento en release build y conservar el comando,
   configuración y artefactos de diagnóstico redactados.

### Gates de aceptación

- xrun atribuible a la aplicación: `0` durante cada ejecución nominal;
- callback p99 menor que el 50 % del deadline;
- callback peak menor que el 80 % del deadline;
- cero starvation nominal y cero crecimiento sostenido de RAM;
- cada desconexión entra en `DISCONNECTED`/`RECONFIGURING` y reabre de forma
  segura o termina en un error explícito;
- la posición canónica se conserva al cambiar de ruta o sample rate;
- el informe contiene resultado, datos, comando/protocolo y decisión o
  fallback para cada combinación ejecutada.

## Evidencia parcial de esta ejecución

El 2026-08-23 se ejecutó el probe en un Samsung SM-G781B, API 33,
`arm64-v8a`, usando el altavoz integrado. Oboe abrió en `Exclusive` y
`LowLatency`, con 48 kHz, 2 canales y 96 frames por burst. El soak de 60 s
obtuvo 0 xruns, callback p99 upper bound de 13 µs y peak de 374 µs. Veinte
ciclos de reapertura de 2 s terminaron sin fallos y con `xrun_count=0`.

El detalle reproducible está en
`docs/validation/p01-sm-g781b-speaker-2026-08-23.md`.

Esta evidencia es parcial: no cubre 60 minutos, tres perfiles físicos, rutas
Bluetooth/USB, cambios de ruta, RAM sostenida ni desconexión de hardware. Por
tanto no se declara una ruta publicable, no se cierra P01 y no se fija aún la
política final de buffer.

El repositorio sí contiene ahora el proyecto Gradle y `gradlew.bat` del MVP
offline. Sus comprobaciones locales de compilación no sustituyen las métricas
P01 completas.

El módulo `:audio:engine` incluye además un ejecutable diagnóstico aislado,
`dj_audio_probe_cli`, que abre un stream sintético desde el proceso de prueba.
Su callback solo consume la tabla preasignada y actualiza contadores atómicos;
la espera, parada, lectura de xrun y cálculo de percentiles ocurren fuera del
callback. Este ejecutable no forma parte del engine de producto ni transfiere
PCM a Kotlin.

## Fallback mientras P01 siga pendiente

El producto debe conservar únicamente el fallback ya permitido por la
arquitectura: salida master única cuando una capacidad de ruta no haya sido
verificada, mostrando por separado la ruta preferida y la activa. No se
publican PFL, Split Cue ni USB multicanal hasta contar con una matriz validada.

## Consecuencia

El scaffold y la UI offline pueden evolucionar sin cerrar P01, pero este ADR
no marca P01 ni el realtime de producto como completados. Para cerrar P01 se
necesita ejecutar el protocolo en los tres perfiles físicos y adjuntar sus
métricas.
