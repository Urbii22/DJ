# ADR-0002: transporte nativo basado en SourceFrame

- **Estado:** aceptado para el vertical slice M03/M07; pendiente de completar la matriz de formatos y los gates de soak de M03.
- **Fecha:** 2026-08-23
- **Alcance:** posición temporal del deck, transporte original, waveform y frontera JNI v1.

## Contexto

El mixer necesita reproducir una fuente real, mostrar una waveform que corresponda al archivo y permitir Play/Pause/Cue/Seek sin que el sample rate de salida cambie la posición musical. La arquitectura ya fija que Kotlin posee las URIs y permisos, C++ posee decodificación/transportes y JNI solo transporta control.

## Decisiones

1. `SourceFrame` es la posición canónica del deck y `sourceFrameCount` es la duración de la fuente. La UI no convierte posiciones a frames de salida.
2. El worker C++ decodifica mediante NDK Media, resamplea a la salida Oboe y rellena rings preasignados. El callback solo consume esos rings, actualiza atomics de posición y escribe el buffer de salida.
3. Seek y `SetCue` son comandos discretos con `commandId`; los parámetros continuos siguen usando slots atómicos con `sequence`.
4. El worker completa el decode y el análisis de la fuente antes de publicar `READY`, reduce la waveform fuera del callback a 1024 niveles de pico y la publica mediante un buffer directo de solo lectura. La UI mantiene el cursor blanco centrado y desplaza los niveles según `SourceFrame`.
5. La frontera binaria JNI usa `abiVersion`, `structSize`, little-endian y tamaños fijos: `SourceWire=24`, `CommandWire=40`, snapshot de engine `96` y waveform `24 + 1024 * 4` bytes. El padding de alineación del struct de snapshot forma parte de su tamaño fijo y no se cuenta dos veces en Kotlin.
6. El descriptor recibido desde Kotlin se duplica en C++ antes de que Kotlin cierre su `ParcelFileDescriptor`; C++ no persiste enteros de FD como identidad del recurso.

## Consecuencias

- Un cambio de sample rate de salida no reescribe cues ni la posición de la fuente.
- La UI puede buscar directamente sobre el contenido analizado sin transportar PCM por JNI.
- La metadata de biblioteca se asocia en UI mediante el `trackId` confirmado del snapshot; no se duplica como estado optimista dentro del motor.
- La implementación actual es un vertical slice de fuente original: no declara todavía soporte aceptado para todos los formatos Core, persistencia Room, dos cargas desde Library ni soak release de 60 minutos.
- El límite de 1024 niveles mantiene acotados memoria y coste de publicación; M10 podrá añadir niveles persistentes sin alterar la semántica temporal.

## Verificación requerida

- Tests host para ring/resampler y auditoría estática del callback sin asignación, bloqueo, I/O, logs ni JNI.
- Prueba en dispositivo de importación SAF, Play/Pause, SetCue y Seek sobre fixture legal; registrar sample rate, duración, xrun y métricas de callback.
- Completar la matriz MP3/AAC/M4A/WAV/FLAC y el soak definido por M03 antes de marcar el hito como completado.
