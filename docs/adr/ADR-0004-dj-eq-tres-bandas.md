# ADR-0004 — DJ EQ de tres bandas por deck con kill

**Estado:** aceptado (2026-08-25)

## Contexto

M15 exige un DJ EQ LOW/MID/HIGH con kill definido por deck, la herramienta de frecuencias
básica para transiciones. El callback Oboe prohíbe allocation, bloqueo y trabajo no acotado,
y los parámetros continuos deben coalescer con atomics y smoothing (AGENTS.md §4).

## Decisión

1. **Topología:** split complementario de primer orden en dos cruces (250 Hz y 2.5 kHz):
   `low = LP250(x)`, `rest = x - low`, `mid = LP2500(rest)`, `high = rest - mid`.
   Con ganancias unitarias `low + mid + high == x` exacto (bypass perfectamente plano, sin
   coloración de fase audible). Pendientes de 6 dB/oct: suficientes para el MVP; un upgrade a
   Linkwitz-Riley requerirá un ADR que lo sustituya.
2. **Kill:** ganancia de banda 0.0 → silencio real de la banda. El extremo inferior del control
   (valor normalizado <= 0.01) mapea a kill; el resto del recorrido sigue la curva ±12 dB que
   muestra la UI. El trim (GAIN) no tiene kill: rango -12..+12 dB.
3. **Contrato:** `ContinuousParameter` gana 8 entradas (gain + 3 bandas × 2 decks) con ids JNI
   2..9. El valor que cruza JNI es **ganancia lineal** ya mapeada en Kotlin (testeable en JVM);
   el engine solo acota [0, 4] y suaviza. `nativeSetParameter` no cambia de firma: sin cambio
   de ABI de structs.
4. **Realtime:** targets en `std::atomic<float>`; el callback aplica smoothing exponencial de
   ~5 ms por frame y procesa 4 filtros one-pole por deck (estado solo tocado por el callback).
   Sin allocation, sin locks, coste O(1) por frame.

## Consecuencias

- Los knobs LOW/MID/HIGH/GAIN del mixer actúan sobre la señal por deck antes del crossfader.
- El estado de knobs sigue siendo local a la UI (no viaja en el snapshot); llevarlo al snapshot
  confirmado requerirá ampliar `SnapshotHeaderWire`/`DeckSnapshotWire` y un ADR de ABI.
- Los tests JVM cubren la curva control→ganancia y el mapeo de parámetros; la respuesta del
  filtro nativo queda pendiente de un harness C++ host (gate antes de cerrar M15).
