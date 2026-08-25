# ADR-0005: persistencia de prepared stem sets (schema 2)

- **Estado:** aceptado como prerrequisito de M08; el pipeline de importación/commit atómico se completa en M08.
- **Fecha:** 2026-08-25
- **Alcance:** tablas `prepared_sets` y `prepared_assets`, migración Room 1→2 y frontera `PreparedStemStore`.

## Contexto

El Core Release admite stems externos sample-locked (M08/M09). Los sets preparados deben sobrevivir al reinicio del proceso: `cacheDir` solo contiene material regenerable y los stems READY van a storage persistente referenciado desde Room. La arquitectura (§12) ya fija `sourceHash + pipelineId` como identidad de un prepared set y exige migraciones no destructivas testeadas.

## Decisiones

1. Schema 2 añade `prepared_sets` (identidad única `source_hash + pipeline_id`, índice por `track_id`) y `prepared_assets` (un asset por stem, FK con `ON DELETE CASCADE`).
2. El estado persistido es `PENDING | READY | INVALID`. `READY` solo se escribe tras validar todos los assets; el modelo de dominio `PreparedStemSet` rechaza un READY sin exactamente un asset por stem, de modo que un READY parcial no puede cruzar la frontera.
3. `directory` y `relative_path` son tokens de storage relativos al prepared store; nunca rutas físicas expuestas a features. Room referencia assets, pero la disponibilidad real se verifica en filesystem antes de usar el set.
4. La frontera pública es `PreparedStemStore` (modelos de dominio + `Result`/`Flow`, sin entities ni DAOs), implementada por `RoomTrackStore` sobre la misma base `dj.db`. Solo `:app` ensambla la implementación.
5. La migración 1→2 es aditiva y no destructiva; queda registrada en `DjDatabaseMigrations` y es la primera migración real del proyecto (gate de este cambio de schema).
6. El upsert de un set reemplaza fila y assets en una única transacción; un estado del pipeline (progreso, cola) sigue perteneciendo a `preparation_jobs`, que se introducirá con el pipeline de M08/M13.

## Consecuencias

- Reimportar o regenerar stems con el mismo `sourceHash + pipelineId` sustituye el set completo en vez de acumular duplicados.
- Borrar un set elimina sus assets por cascada; la limpieza de archivos huérfanos del prepared store es responsabilidad del pipeline M08 (LRU/pin y recuperación de temporales).
- Metadatos del manifest (backend, modelo, licencias, checksums de manifest) viven en `manifest.json` dentro del set; Room solo guarda lo necesario para identidad, estado y localización.

## Verificación

- Test instrumentado de migración 1→2 con fixture de schema 1: los tracks sobreviven y las tablas nuevas aceptan escrituras validadas contra el schema exportado.
- Test instrumentado de DAO: round-trip de modelos sin exponer entities, reemplazo por identidad `sourceHash + pipelineId` y cascada de borrado.
- El schema 2 exportado se versiona en `core/database/schemas/`.
