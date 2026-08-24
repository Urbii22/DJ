# Reglas de desarrollo del proyecto DJ

## 1. Documentos normativos

Antes de cambiar código, leer:

1. `docs/architecture.md`.
2. El hito activo de `docs/implementation_tasks.md`.
3. Los ADR relacionados cuando exista `docs/adr/`.

`docs/plan_implementacion_app_dj.md` expresa la visión; si contradice una decisión cerrada en `docs/architecture.md`, prevalece la arquitectura hasta que un ADR la modifique.

## 2. Alcance

- Implementar solo el hito activo y sus prerrequisitos directos.
- No convertir capacidades condicionadas —ML móvil, PFL, USB, controladores— en promesas o dependencias obligatorias sin superar su prototipo.
- No añadir una dependencia, modelo, formato o ABI sin licencia, tamaño, motivo y pruebas registrados.
- Toda modificación de frontera de módulos, dominio temporal, señal o ABI JNI requiere ADR y actualización de arquitectura.
- No implementar features completas a partir de mockups: son referencia visual, no especificación de estado, accesibilidad o medidas.

## 3. Dependencias y módulos

- Respetar el grafo de `docs/architecture.md`.
- Features dependen de contratos (`:domain`, `:audio:api`, `:prep:api`), nunca de Room, JNI, Oboe ni runtimes ML.
- `:audio:engine` no depende de Compose, Room, WorkManager ni UI.
- `:core:database` no expone entities; mapear a modelos de dominio.
- Solo `:app` ensambla implementaciones concretas.
- No crear un módulo Gradle nuevo sin una frontera testeable y un ADR breve.
- Mantener versiones en version catalog; no dispersar números de versión.

## 4. Realtime audio: reglas absolutas

En el callback Oboe está prohibido:

- asignar o liberar memoria;
- usar mutex/condition variable, esperar, dormir o bloquear;
- abrir, leer, escribir o cerrar archivos/red/codecs/streams;
- invocar JNI, Kotlin/Java, logging o lanzar excepciones;
- crear/destruir objetos o reconstruir el graph;
- ejecutar inferencia, Room o cualquier trabajo de duración no acotada.

El callback solo consume buffers preasignados, procesa DSP acotado y escribe output. Los comandos usan queues acotadas; parámetros continuos usan atomics/coalescing y smoothing. Toda función nueva del graph debe aportar test DSP, coste p99/peak y memoria máxima.

No aceptar un cambio que empeore estos gates en el dispositivo mínimo:

- callback p99 <50 % del deadline;
- peak <80 % del deadline;
- xrun atribuible a la app = 0 en el soak del hito;
- cero starvation nominal y cero crecimiento sostenido de RAM.

## 5. Kotlin, JNI y C++

- Kotlin posee URI/permisos, Room, jobs, lifecycle, navegación y estado de producto.
- C++ posee transporte activo, source frames, decoders, resampling, DSP, buses y Oboe.
- No transferir PCM por JNI ni hacer callbacks Java desde threads nativos.
- JNI usa handles validados, errores tipados y buffers directos versionados con `abiVersion`/`structSize`.
- Duplicar FDs en C++ antes de retornar éxito; no persistir integers de FD.
- No guardar `JNIEnv*`, Activity, Context o referencias locales JNI entre llamadas.
- Comandos discretos tienen `commandId`; parámetros continuos tienen `sequence` y conservan el último valor.
- La UI muestra snapshots confirmados, no estados optimistas que creen una segunda fuente de verdad.
- Código C++ usa RAII, ownership explícito, `noexcept` en realtime y tipos fuertes para `SourceFrame`/`EngineFrame`.

## 6. Media, datos y PREP

- No convertir `content://` a rutas físicas. Usar ContentResolver/FD o staging privado seguro.
- Considerar todo archivo importado no confiable; validar MIME, tamaño, duración, canales, sample rate y decode.
- Cues y beatgrid se guardan en source frames, nunca en frames del output actual.
- Un prepared set solo pasa a READY tras validar todos los assets, frame count, alineación y checksums.
- Escribir mediante temporales y commit atómico en el mismo filesystem.
- `cacheDir` contiene solo material regenerable; stems READY van a storage persistente.
- Un fallo/cancelación/timeout debe dejar checkpoint recuperable y nunca READY parcial.
- Playback tiene prioridad sobre UI secundaria, análisis e inferencia.
- Migraciones Room son obligatorias y testeadas; no usar destructive migration en builds publicables.

## 7. Kotlin y concurrencia

- Usar coroutines estructuradas; prohibido `GlobalScope`.
- Inyectar dispatchers/clocks en código testeable.
- No hacer I/O, hashing, decode ni DB en Main.
- Exponer estado con `StateFlow` y eventos no reejecutables con `Flow`/canal apropiado.
- Los errores cruzan capas como tipos/códigos, no mediante matching de mensajes.
- Cancelación debe ser cooperativa y probada en cada stage de PREP.

## 8. Compose y UX

- Diseñar landscape-first pero adaptable a tamaño de ventana, rotación, multi-window e insets.
- No asumir 1536×864, relación de aspecto fija ni `screenOrientation` efectiva en tablets/foldables.
- Targets esenciales >=48 dp; A/B siempre textual además de color.
- Play, Cue, Sync, presets principales y crossfader tienen semántica TalkBack y valor accesible.
- Ninguna acción esencial existe solo como long press, color o gesto oculto.
- Mantener un shell de navegación único; no copiar barras inconsistentes de los mockups.
- Añadir estados Empty/Loading/Error/Disabled/Recovering junto con el happy path.
- Evitar animaciones o redraws que compitan con transporte; waveform se limita y perfila.

## 9. Pruebas y definición de terminado

Todo cambio incluye pruebas proporcionales:

- modelos/casos de uso: unit tests JVM;
- Room/SAF/services: instrumented tests;
- DSP/transporte/queues: tests C++ host con fixtures sintéticos;
- JNI: contract/instrumented tests, incluidos inputs inválidos y handles destruidos;
- Compose: semantics y screenshot tests por clase de ventana;
- audio/routing/thermal: dispositivo real, no solo emulador.

Antes de marcar un hito terminado:

1. Ejecutar build, lint y tests afectados.
2. Ejecutar el soak/benchmark exigido por el hito en release build.
3. Registrar dispositivo, ruta, sample rate y métricas.
4. Comprobar licencias/SBOM.
5. Actualizar tareas, ADR y documentación pública afectada.

No relajar una tolerancia para hacer pasar un test sin justificarla mediante ADR y evidencia auditiva/técnica.

## 10. Repositorio y seguridad

- No versionar canciones comerciales, pesos sin licencia, APKs, keystores, secretos ni dumps con URIs/nombres personales.
- Usar fixtures sintéticos, cortos y con licencia documentada.
- Sanitizar nombres de export y redactar diagnósticos compartibles.
- No solicitar `MANAGE_EXTERNAL_STORAGE`.
- No hacer cambios destructivos de datos o schema sin migración y prueba de recuperación.
- Mantener commits/cambios enfocados; no reformatear archivos no relacionados.

## 11. Fallbacks obligatorios

- Sin stems válidos: reproducir original y ofrecer PREP/importación.
- Sin inferencia móvil: stems externos siguen soportados.
- Sin PFL compatible: salida master única o Split Cue si fue validado.
- Ruta rechazada: mostrar preferred/active, reabrir de forma segura o pausar.
- Grid con baja confianza: edición manual; no sync silencioso.
- Tiempo/temperatura/storage insuficiente: checkpoint y pausa recuperable.
