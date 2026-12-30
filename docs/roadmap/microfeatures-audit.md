# Auditoría de microfunciones (Fase 0)

Hecha sobre la 6.1, leyendo el código y las pruebas. Kotlin sin AndroidX, sin Compose y sin Room. Una sola dependencia (`sherpa-onnx.aar`, Apache-2.0).

## Mapa de capacidades

| Capacidad | Dónde está | Estado real | Cómo se usa | Guarda en / permisos | Pruebas |
|---|---|---|---|---|---|
| Herramientas del teléfono (unas 55) | `Phone.kt` (`definitions`, `perform`), `core/Kit.kt`, `core/Fast.kt` | Funcional. **No declara riesgo, permisos, red ni coste** | Voz, texto, IA | Según la herramienta | `AccionesTest`, `RouterTest`, `HandsTest` |
| Pregunta antes de actuar | `Phone.consent`, `Courier`, `Mcp` (lo que solo mira y lo que cambia) | Funcional, repartida en cada herramienta | Automática | — | `ConexTest`, `HandsTest` |
| Actividad | `Desk.did` (400 líneas, 30 días), `MainActivity.activity()` | **Parcial:** solo texto y hora. Sin estado, herramienta, riesgo ni fallas | «¿Qué hiciste hoy?», pantalla Actividad | `Shelf` (archivo) | `MesaTest` |
| Portapapeles | `ACTION_SEND`, `ACTION_PROCESS_TEXT`; copiar desde la charla | **Parcial:** lo compartido llega al cuadro de texto. No lee lo copiado ni lo clasifica | Compartir | Nada | — |
| Traducción | La IA, si se le pide en la charla | **Parcial:** no hay función propia, ni camino sin red, ni protección del código | Charla | — | — |
| Modos | `core/Desk.kt` `Mode` (Normal, Casa, Calle, Trabajo, Noche, Auto, Estudio, Cocina), `Butler.use` | Funcional. No se crean, no se editan, no vuelven solos | «Modo estudio», Mi día | `Store.mode` | `MesaTest`, `Dos5Test` |
| Diagnóstico | `core/Vitals.kt`, `Pulso.kt`, `Report.kt`, `core/Faults` | **Parcial:** mide el teléfono y anota fallas. No relaciona, no propone ni comprueba | «¿Cómo está el celular?», Tu celular, Fallas | `fallas.txt` | `VitalsTest`, `RegistroTest` |
| Búsqueda | `HistoryDb.find`, `core/Bond.kt` `Recall`, `Sense`; notas en `Desk.findNotes` | **Parcial:** una fuente por vez, recorriendo todo | Buscar, `buscar_en_charlas` | `charla.db` | `BuscarMemoriaTest` |
| Reuniones | Oído local (`Recognizer`) y archivos de texto | **No existe** | — | — | — |
| Compras | Búsqueda en internet y tabla de la IA | **No existe** como función | Charla | — | — |
| Objetivos en varios pasos | Rutinas (`Plan.steps`), metas (`Goal`) | **Parcial:** rutina fija sin estados, aprobación ni reanudación | «Rutina…» | `Shelf` | `RutinaTest` |
| Memoria | `core/Facts`, `Memory`, `Guard` | Funcional. Se reutiliza tal cual | Voz, Lo que sé de vos | `Store` cifrado y copia opcional | `MemoriaTest`, `RecuerdosTest` |
| Proyectos | — | **No existe.** Se resuelve con una etiqueta en notas, tareas y registro | — | — | — |

Permisos que ya tiene: micrófono, notificaciones, calendario (opcional), uso de apps (opcional), accesibilidad (opcional, solo para manejar otras apps). **No hace falta ninguno nuevo.**

## Punto de partida

| | 6.1 |
|---|---|
| Código | unas 22.200 líneas de Kotlin |
| Pruebas | ver `microfeatures-progress.md`, fila «Base» |
| Teléfono real | No hay ninguno conectado a esta computadora: batería, RAM y consumo solo se pueden medir en el teléfono |

## Lo que se reutiliza y lo que se agrega

- El registro nuevo envuelve a `Phone.run`; ninguna herramienta se vuelve a escribir.
- `Mode` sigue siendo la base de cada perfil. Los perfiles suman reglas encima.
- La búsqueda suma un índice que se puede borrar y rehacer. `charla.db` no cambia.
- Las aprobaciones usan la pregunta que ya existe, más una huella de la acción exacta.
