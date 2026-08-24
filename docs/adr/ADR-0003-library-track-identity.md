# ADR-0003: identidad y disponibilidad de pistas de biblioteca

- **Estado:** aceptado para M06; la política de análisis persistente se ampliará en M10.
- **Fecha:** 2026-08-23
- **Alcance:** importación SAF/MediaStore, deduplicación y revalidación de `tracks`.

## Contexto

La biblioteca necesita sobrevivir al reinicio del proceso sin convertir una URI `content://` en una ruta física. Además, el mismo contenido puede aparecer bajo dos URIs y el proveedor puede perder permisos o cambiar el archivo después de la importación.

## Decisiones

1. La URI se conserva como token de acceso y no es la identidad del contenido. Cada importación calcula SHA-256 completo y un fingerprint rápido basado en los primeros/últimos 64 KiB y el tamaño.
2. Dos URIs con el mismo SHA-256 reutilizan un único registro canónico. Mientras la fuente canónica esté `AVAILABLE` se conserva su primera URI persistida; si está `MISSING` u `OUTDATED`, una reimportación explícita con los mismos bytes adopta la nueva URI válida y recupera la misma fila. La carga actual puede usar la URI que el usuario acaba de seleccionar, pero no crea una fila duplicada.
3. Una reimportación explícita de la misma URI actualiza su hash, fingerprint y metadatos después de que el engine confirme la carga.
4. Al abrir la app y al cargar desde Library, la identidad se vuelve a calcular fuera de Main. Si no se puede abrir la URI, el registro pasa a `MISSING`; si el SHA-256 difiere, pasa a `OUTDATED`; si coincide, queda `AVAILABLE`.
5. El límite de lectura de identidad es 512 MiB, igual que el staging privado. MIME, stream vacío y errores de lectura producen errores tipados y no crean un registro READY.

## Consecuencias

- La deduplicación es exacta, no heurística; dos archivos con contenido distinto no se fusionan por nombre, duración o tamaño.
- Revalidar el hash completo es trabajo de background y no se ejecuta durante el callback de audio. En bibliotecas grandes debe evolucionar a un scheduler incremental antes de M12.
- Una URI equivalente no sustituye silenciosamente a la canónica: la recuperación exige una reimportación explícita. Una tabla futura de aliases podrá conservar varias fuentes válidas sin cambiar el hash como identidad.

## Verificación

- Test JVM del hasher para determinismo, cambio de contenido y stream vacío.
- Test instrumentado de Room para mapeo, búsqueda por hash y actualización de disponibilidad.
- Prueba en dispositivo con importación, reinicio de proceso, URI ausente, recuperación explícita y contenido modificado antes de marcar M06 completo.
