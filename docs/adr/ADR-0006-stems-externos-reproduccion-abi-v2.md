# ADR-0006: Reproducción de stems externos y ABI JNI v2

**Estado:** aceptado
**Fecha:** 2026-08-25
**Relacionado:** `docs/architecture.md` §6, §9; ADR-0002 (transporte binario source-frame)

## Contexto

El Core Release exige reproducir sets de cuatro stems externos sample-locked
(`ALL/INSTRUMENTAL/ACAPELLA/RHYTHM/DRUMS`). Hasta ahora el motor solo aceptaba
`EngineSource.Original` y los presets de la UI no tenían efecto audible. Los stems se generan
fuera del dispositivo (Demucs `htdemucs` en PC: `vocals/drums/bass/other`) y llegan al
almacenamiento privado de la app vía SAF o `adb push`, sin pipeline de inferencia móvil.

## Decisión

1. **Unidad de deck.** Cada deck pasa de un `DeckDecoder` a un `DeckUnit` con 1 slot (original)
   o 4 slots (stems). El flag de reproducción vive en la unidad: el callback consume un frame de
   **todos** los slots o de ninguno (all-or-nothing), de modo que la desalineación queda acotada
   a las carreras de flush, que el reset del seek realinea. Comandos discretos se entregan con
   verificación previa de capacidad en las cuatro colas (todo-o-nada).
2. **Mezcla por stem.** Ganancias por stem (8 slots atómicos, lineal 0..1, suavizado idéntico al
   de deck/EQ) aplicadas en el callback antes del chain EQ/crossfader. `ApplyStemPreset` se
   resuelve en el nivel de engine escribiendo las cuatro ganancias objetivo; los ordinales
   replican el enum Kotlin `StemPreset`.
3. **Validación de set.** `prepareStems` exige el mismo sample rate en los cuatro stems y
   tolera solo el redondeo de duración del contenedor (≤100 ms); el frame count canónico del
   set es el mínimo. Falla como `UnsupportedFormat` en otro caso.
4. **ABI v2.** `abiVersion` pasa a 2. `DeckSnapshotWire` crece de 40 a 64 bytes añadiendo
   `hasStems`, `presetOrdinal`, `stemGains[4]` y padding. Nuevo entry point
   `nativePrepareStems(handle, deck, fds[4], offsets[4], lengths[4], source)`; `SourceWire` y
   `CommandWire` no cambian. Parámetros continuos 10..17 = ganancia por stem
   (`deck * 4 + {vocals, drums, bass, other}`).
5. **Almacén de stems.** Sets en `filesDir/stems/<nombre>/` (importación SAF con temporales y
   commit por rename) y `getExternalFilesDir("stems")` como root adicional para `adb push`.
   El filesystem es la fuente de verdad (sin tabla Room en esta iteración); identidad
   `TrackId` estable derivada del nombre con bit 40 como namespace, separada de los ids por
   hash de contenido de la biblioteca.
6. **La waveform del set** es el pico por bucket de las cuatro capas, compuesta en el hilo de
   polling, no en el callback.

## Consecuencias

- La UI STEMS opera sobre estado confirmado (`hasStems`, `stemGains`) sin segunda fuente de
  verdad; una pista original muestra el aviso y el fallback de AGENTS §11 se mantiene.
- 8 decodificadores FLAC simultáneos en el peor caso (2 decks × 4 stems); el presupuesto de
  CPU/memoria debe validarse en el soak del hito en dispositivo mínimo.
- Kotlin y C++ comparten el layout v2 por convención verificada con `static_assert` y
  constantes espejo; cualquier cambio posterior del wire requiere nuevo bump y ADR.
- La migración a un prepared store con manifest/checksums (arquitectura §7.2) queda pendiente;
  cuando exista, este almacén por convención de nombres se convierte en su import path.
