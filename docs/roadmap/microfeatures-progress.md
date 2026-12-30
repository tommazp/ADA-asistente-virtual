# Avance de las microfunciones

Solo se anota como probado lo que se corrió. No hay un teléfono conectado a este entorno: las pruebas de pantalla usan un teléfono simulado (Robolectric, API 34).

| Fase | Estado | Pruebas corridas |
| --- | --- | --- |
| Base (6.1) | Entregada | Pantallas: 214, 0 fallas, 8 salteadas. Salto 6.0 → 6.1 y vuelta: bien. |
| 0 Auditoría y diseño | Lista | No lleva código. |
| 1 Registro de herramientas y actividad | Lista | `CapsTest` (8) y `RastroPantallaTest` (2): 0 fallas. |
| 2 Portapapeles inteligente | Lista | `ClipTest` (5) y `CopiadoPantallaTest` (2): 0 fallas. |
| 3 Traducción contextual | Lista | `LingoTest` (4) y `TraducirPantallaTest` (3): 0 fallas. El traductor de Android no se pudo probar acá. |
| 4 Perfiles de contexto | Lista | `ProfileTest` (4) y `PerfilesPantallaTest` (3): 0 fallas. |
| 5 Búsqueda universal | Lista | `SeekTest` (4) y `BuscarPantallaTest` (3): 0 fallas. En 18 preguntas marcadas a mano: precisión en 5 de 0,97, recuperación en 5 de 1,00. |
| 6 Diagnóstico | Lista | `DoctorTest` (6) y `RevisarPantallaTest` (2): 0 fallas. |
| 7 Reuniones | Lista | `MeetTest` (8), `ReunionesPantallaTest` (2) y `MedirReunionTest` (1, con el oído real y dos voces sintéticas): 0 fallas. |
| 8 Comparar | Lista | `ShopTest` (6) y `CompararPantallaTest` (2): 0 fallas. Probado con páginas inventadas, no con tiendas de verdad. |
| 9 Planes | Lista | `BossTest` (11) y `PlanesPantallaTest` (4): 0 fallas. El correo se probó hasta el pedido del sí; no se mandó ninguno. |
| 10 Integración | Lista | `CombinadosPantallaTest` (3): 0 fallas. Regresión entera: ver la fase 11. |
| 11 Cierre (7.0) | Lista, sin teléfono real | Núcleo: 472, 0 fallas, 3 salteadas. Pantallas: 241, 0 fallas, 10 salteadas. Salto 6.1 → 7.0 y vuelta: bien. Mini de ida y de vuelta: bien. `pruebas/scripts-dev.sh`: 16, todo bien. |

## Notas por fase

**1.** `Caps` describe cada herramienta y `CapsTest`/`RastroPantallaTest` comprueban que ninguna quede sin registrar. La actividad vive en `actividad.db`, aparte de `charla.db`. Lo interrumpido queda como «no se sabe», nunca como hecho.

**2.** Se lee lo copiado una sola vez, con ADA adelante y a pedido. No hay lectura de fondo ni accesibilidad. Una clave no se muestra, no se guarda y no se le pasa a la IA aunque haya permiso. El juicio de un enlace mira solo la dirección: por eso nunca dice que es seguro.
Cambio visible: compartir texto con ADA ahora abre una hoja con opciones, en lugar de escribirlo directo en el chat. «Preguntarme algo» hace lo de antes.

**3.** `TranslationProvider` tiene dos motores: el de Android, que trabaja en el teléfono (desde Android 12, y no todos los equipos lo traen), y la IA del chat, con aviso y permiso. ML Kit no se agregó: su licencia es propietaria y hay que aprobarla antes. Código, enlaces, huecos y nombres de funciones se sacan antes de traducir y se reponen después; si se pierde uno, la traducción se descarta.

**4.** Un perfil va encima de los modos que ya había; «modo trabajo» sigue igual y pone el perfil que le corresponde. Orden cuando chocan: lo pedido por un rato, lo elegido a mano, los horarios (gana el de más arriba). «Qué perfil tengo» cuenta por qué quedó ese. Solo resta: puede apagar herramientas, callar avisos y bajar la autonomía. Los recordatorios que pidió la persona suenan siempre. El puesto se ve en Mi día y en Perfiles.

**5.** `indice.db` se arma con lo que ya está guardado y se puede borrar sin perder nada. Usa FTS5, FTS4 o ninguno, según lo que traiga el SQLite del teléfono; la prueba se hace en una base en memoria, porque un módulo que falta deja la tabla rota a medias. No entran textos que parecen claves. Sin embeddings: con las familias de palabras que ya había y la tolerancia a errores alcanzó. Pendiente y opcional: carpetas elegidas del teléfono.

**6.** Mide sin cambiar nada; cada problema dice el dato medido, la causa y si es un hecho o una suposición. Lo que cambia algo pide confirmar, pasa por `Gate` y después se vuelve a medir. Lo que se arregla en los ajustes de Android solo abre la pantalla. La base de las charlas nunca se toca sola.

**Regresión de las fases 1 a 4.** 224 pruebas, 2 fallas. `Dos5Test.miDia` era real: lo que se anotaba junto con otro cambio de `Shelf` no llegaba al registro nuevo. Se arregló en `Shelf.change`, y además la primera lista de Actividad se dibuja de una para entrar con la animación. `Dos2Test.cualquierDespedidaCierra` es de carrera con el reloj simulado y pasó al repetirla.

**7.** El audio se elige a mano o se comparte con ADA; se lee de donde está, sin copiarlo, y se pasa a texto con el oído que ya estaba adentro. Antes se pregunta si se puede usar. Las voces se separan con el modelo de hablantes que ya había («Voz 1», «Voz 2»): solo la persona les pone nombre. El primer resumen sale en el teléfono y son frases textuales; el de la IA pide permiso y cada decisión, tarea, responsable y fecha se comprueba contra lo dicho. Medido acá: 21 s de charla en 1 s, las 6 frases bien repartidas. En el teléfono falta medirlo. No se agregó grabar en vivo: se usa la grabadora del teléfono.

**8.** Usa el buscador que ya estaba (Tavily gratis o Wikipedia); no entra a las tiendas ni las recorre. Cada dato dice de dónde salió y qué tan firme es: confirmado, lo dice quien vende, una sola fuente, no coinciden o no lo encontré. La IA solo puede sumar datos que estén escritos tal cual en la fuente. La recomendación explica con qué pesos eligió y no elige si faltan datos o si están parejos. No mezcla pesos con dólares ni cuenta cuotas, fundas o publicaciones vencidas. Sin la clave gratis de Tavily no hay precios, y lo dice. No compra, no reserva y no escribe a nadie.

**9.** `core/Boss.kt` arma y juzga; `Planes.kt` ejecuta de a un paso y guarda antes y después en `actividad.db`. Los planes conocidos (preparar un proyecto, repartir la semana, investigar, ordenar pendientes) salen sin IA. Los demás los propone la IA y se descarta todo lo que use una herramienta que no existe, que le falten datos o que pueda cobrar. El nivel arranca en «Preparar». El sí queda atado a la herramienta y a los datos exactos: si cambian, se pide otra vez. Lo que sale del teléfono y falla sin saberse no se repite: frena y pregunta. No se sumó WorkManager: el estado propio alcanza y el plan sigue al volver a abrir ADA. Límites: no lee repositorios ni abre proyectos de la compu desde un plan, y con la app cerrada por Android no avanza.

**10.** «Revisá lo que copié, traducilo y guardá los puntos en el proyecto» y «resumí esta reunión y organizá mis tareas» son planes. Los dos piden el sí antes de guardar, en cualquier nivel. Lo copiado se borra del plan cuando termina. Las reuniones aparecen en la búsqueda. Un texto con órdenes adentro queda como texto; el perfil puesto baja el nivel; la IA no puede aprobar nada.

**Regresión de las fases 1 a 10.** 241 pruebas de pantalla, 1 falla real: `DinamicasTest.conElServicio`. «Compará dos teléfonos y decime cuál conviene» caía en Comparar, que pedía marcas, cuando antes la contestaba la IA. Se arregló en `ShopAsk` y quedó en `ShopTest`.
