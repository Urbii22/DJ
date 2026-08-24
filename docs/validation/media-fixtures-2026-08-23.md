# Fixtures de audio para M03/M07

- Fecha de descarga: 2026-08-23
- Uso: validación local de decodificación, waveform y seek en dispositivo.
- Ubicación local: `build/test-media/`.
- No se incluyen en el APK ni se versionan como canciones comerciales.

## Pistas

| Archivo | Fuente | Licencia | SHA-256 |
|---|---|---|---|
| `thoughtness.ogg` | [Wikimedia Commons — Thoughtness](https://commons.wikimedia.org/wiki/File:Thoughtness.ogg) | CC0 1.0 | `3DD4396E62A54D8DCE0127D68F1D3D851A6C5B0E8192DA26CE8BC058BB74421D` |
| `arpeggio-dreamer.ogg` | [Wikimedia Commons — Arpeggio Dreamer](https://commons.wikimedia.org/wiki/File:Arpeggio_Dreamer.ogg) | CC0 1.0 | `F79DAD2D56BC3BE910D44724FDE53DFB88BE3D07315ACB44ACA70211A40CFE2C` |

Las descargas se usan únicamente como fixtures reproducibles de desarrollo. El
pipeline debe comprobar MIME, duración, canales, sample rate, seekability y
checksum antes de aceptar una pista.
