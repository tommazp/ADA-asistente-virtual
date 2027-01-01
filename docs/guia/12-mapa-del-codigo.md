# 12. Mapa del código

Cada archivo de la app y para qué está. Las rutas salen de `app/src/main/java/app/ada/movil/`.

## Android: servicio, pantallas y acciones (102)

| Archivo | Para qué |
|---|---|
| `Actividad.kt` | La pantalla con el registro de lo que hizo. |
| `AdaService.kt` | El servicio permanente: une micrófono, llamada, IA y voz. |
| `Agent.kt` | Deja que los otros equipos vinculados le pidan cosas sencillas a este teléfono. |
| `Ajustes.kt` | Los grupos plegables de Ajustes, y secciones como Mi día y la copia en un archivo. |
| `Apps.kt` | Las otras apps conectadas por MCP y el correo. |
| `Arte.kt` | Los dibujos de ADA: los que hizo ella, guardados como texto en el teléfono, y los que vienen con la app. |
| `Asoma.kt` | Esconde los botones de las secciones mientras se lee lo viejo, y baja el cuadro del mensaje a ese lugar. |
| `Assistant.kt` | ADA como asistente del teléfono. |
| `Auris.kt` | Los auriculares por los que suena. |
| `Barra.kt` | La barra de abajo y la textura de los botones. |
| `Bienvenida.kt` | La primera vez: usuario, frase, copia, nombre y cómo tiene que ser. |
| `Book.kt` | Los hábitos guardados en el teléfono. |
| `Bubble.kt` | La ventana flotante: burbuja chica, de charla y panel grande. |
| `Buscar.kt` | La pantalla de buscar en todo. |
| `Butler.kt` | Lo que resuelve sola en el teléfono: recordatorios, listas, notas, agenda, clima y modos. |
| `Cancion.kt` | Lo que se puede hacer con una canción que ADA encontró. |
| `Carga.kt` | Los dibujos animados de lo que está haciendo. |
| `Charla.kt` | Las llamadas que están plegadas. |
| `Collage.kt` | Un collage de cuatro columnas: cada pieza ocupa los lugares que pide y cae en el primer hueco donde entra. |
| `Comparar.kt` | La pantalla de comparar productos. |
| `Conexiones.kt` | Lo que se está conectando ahora entrando con la cuenta. |
| `Connections.kt` | Todo lo que se le puede conectar a ADA, en un solo lugar: qué falta, cómo se consigue, guardar, probar y sacar. |
| `Copiado.kt` | Lee una sola vez lo copiado, a pedido. |
| `Copias.kt` | La copia de los datos, siempre cifrada antes de salir. |
| `Courier.kt` | Lleva pedidos a las apps de Duet y Claude. |
| `Cuadros.kt` | Los gráficos dibujados a mano. |
| `Cuenta.kt` | El usuario del teléfono, cerrar sesión, entrar y borrar. |
| `Datos.kt` | Lee contactos, llamadas, SMS, fotos, ubicación y señal en el momento, y agenda eventos. |
| `DatosVista.kt` | La pantalla Mis datos y permisos, y la limpieza de fotos. |
| `Dia.kt` | La pantalla Mi día. |
| `Dormida.kt` | Espera el desbloqueo después de reiniciar, sin escuchar. |
| `Drawer.kt` | La raíz de la app: debajo la pantalla, y a la izquierda un panel que se abre y se cierra arrastrándolo con el dedo. |
| `DuetVoice.kt` | Entra a la charla de voz de Duet por las puertas que su app deja abiertas para otras. |
| `Extras.kt` | Personalidad, voces e imágenes de la charla. |
| `Eyes.kt` | Mira la pantalla cuando se lo piden. |
| `Filas.kt` | Las tarjetas con atajos del chat vacío. |
| `Files.kt` | Los archivos de la charla: los que manda la persona y los que arma ADA. Quedan adentro de la app. |
| `Fotos.kt` | Las fotos de la app: una por mes, una por cada cielo y una de calma. |
| `Fuentes.kt` | Las fuentes y las vistas previas de los enlaces. |
| `Guias.kt` | Las skills que instaló la persona, guardadas en el teléfono, y los catálogos públicos de donde salen. |
| `Habitos.kt` | La pantalla de hábitos. |
| `Halo.kt` | La luz y el anillo de la llamada fuera de la app. |
| `Hands.kt` | Las manos de ADA: con el permiso de Accesibilidad puede leer la pantalla y tocar. |
| `Health.kt` | Pasos y sueño de Health Connect, que viene con Android 14 en adelante. |
| `HistoryDb.kt` | La base de datos de las charlas. |
| `Iconos.kt` | El ícono y la vista previa de cada enlace. |
| `Indice.kt` | El índice para buscar en todo lo de ADA. Se arma con lo que ya está guardado y se puede borrar y rehacer sin perder nada. |
| `Isla.kt` | La pestaña del costado. |
| `Llamada.kt` | La llamada adentro de la app. |
| `Look.kt` | Degradés, mapas de días, caritas y festejos. |
| `Lupa.kt` | Lo que se está buscando en «Todo a mano». |
| `MainActivity.kt` | La pantalla principal, el chat y la mayor parte de Ajustes. |
| `Mando.kt` | Cambia brillo, pantalla, rotación, No molestar y sonido. |
| `Mapa.kt` | El buscador de lugares que trae el teléfono: no lleva clave ni permiso, y le llega solo lo que se busca. |
| `Marca.kt` | La letra y el logo. |
| `MiCuenta.kt` | Mi cuenta, Mi copia, Mis datos y el final de Ajustes. |
| `Micro.kt` | Entiende los pedidos de las microfunciones y los resuelve con lo que ya hay. |
| `Mind.kt` | Junta lo que ADA necesita para pensar: las IA cargadas, la charla y su copia. |
| `Muda.kt` | La barra de abajo mientras pasa de escribir a buscar, o al revés. |
| `Navegador.kt` | Por qué no se ve la página. |
| `Nivel.kt` | Cuánto aprendió: junta lo guardado en el teléfono y lleva la cuenta. |
| `Notices.kt` | Avisa cuando contesta Duet. |
| `Nueva.kt` | Las actualizaciones chicas. |
| `Numeros.kt` | La pantalla de números: semana, mes y año. |
| `Origen.kt` | De qué app sale lo que suena. |
| `Paseo.kt` | El recorrido para conocer la app: todo a oscuras menos lo que se explica, y lo hace la persona. |
| `Paso.kt` | Las animaciones al cambiar de pantalla. |
| `Perfil.kt` | La foto, el nombre y la descripción del perfil, y cómo se editan. |
| `Perfiles.kt` | El perfil puesto y lo que cambia con él. |
| `Phone.kt` | Lo que ADA puede hacer en el teléfono. |
| `Photos.kt` | Las imágenes de la charla. |
| `Planes.kt` | Lleva adelante los planes, de a un paso. |
| `Plugins.kt` | Lo que estaba mirando en Plugins, para que volver a la pantalla no lo pierda. |
| `Post.kt` | El correo con Duet: guarda lo último que dejó, para que se vea sin conexión, y le lleva lo que la persona confirmó. |
| `Puerta.kt` | La única puerta por la que sale un enlace: decide si va a su app, al navegador de ADA o al del teléfono. |
| `Pulso.kt` | Lo que se puede saber del teléfono sin permisos especiales, y las apps que quedaron abiertas. |
| `Recognizer.kt` | Reconocimiento de voz en español, dentro del teléfono (sherpa-onnx + NVIDIA FastConformer). |
| `Recorrido.kt` | Después de actualizarse recorre la app a la vista y prueba lo suyo. |
| `Report.kt` | Anota lo que sale mal aunque la persona no lo note, para bajarlo en un documento. |
| `Respuesta.kt` | Dibuja las respuestas según lo que son. |
| `Reuniones.kt` | Las reuniones resumidas, cada una en su archivo adentro de la app. |
| `Revisar.kt` | Revisa sin cambiar nada: solo mira. |
| `Rich.kt` | Negritas, listas y enlaces de una respuesta, en un solo texto para poder dibujarlo mientras llega. |
| `Salas.kt` | El dibujo y el color de un canal. |
| `Shelf.kt` | Recordatorios, rutinas, listas, notas y metas, guardados en el teléfono. |
| `Speaker.kt` | Habla con una voz bajada, sin salir del teléfono. |
| `State.kt` | El estado que leen todas las pantallas. |
| `Store.kt` | Ajustes. |
| `Suena.kt` | Sabe qué está sonando y lo controla. |
| `Sync.kt` | Mantiene en el Supabase de la persona una copia de la charla y la memoria. |
| `Tableros.kt` | Los widgets que son un gráfico, y los de la pantalla de bloqueo. |
| `Todo.kt` | Mi día y Hábitos comparten botón: arriba se elige cuál. |
| `Traducir.kt` | El traductor que trae Android. |
| `TrailDb.kt` | El registro de lo que hace, los planes y el índice de búsqueda. |
| `UnlockActivity.kt` | Prende la pantalla y acompaña la llamada encima del bloqueo, con el mismo reborde. |
| `Uso.kt` | Mide el teléfono: uso, espacio, datos, batería, velocidad y límites por app. |
| `Vida.kt` | Las respuestas de la interfaz: el toque, los números que ruedan, las tildes, los avisos y las medallas que giran. |
| `Visor.kt` | Los archivos de la charla se leen acá mismo, sin bajarlos ni salir de la app. |
| `Vista.kt` | La pantalla Estado del celular y sus cinco partes. |
| `Vivo.kt` | La llamada con Gemini en vivo. |
| `Voice.kt` | La cola de frases, la reproducción y el volumen de las otras apps. |
| `Widgets.kt` | Lo que ADA pone en la pantalla de inicio. |

## Núcleo: decide, sin conocer Android (111)

| Archivo | Para qué |
|---|---|
| `core/Archive.kt` | Las referencias a archivos dentro de la charla. |
| `core/Asomo.kt` | Cuándo se esconden los botones de las secciones mientras se lee la charla, para dejarle el lugar al texto. |
| `core/Aura.kt` | Las cuentas de las animaciones de la luz. |
| `core/Balance.kt` | Todo el balance del modo gaming, en un solo lugar. |
| `core/Bond.kt` | La personalidad que ADA va tomando con el uso: cada tanto relee lo último y ajusta cómo es con esa persona. |
| `core/Boss.kt` | Los planes de varios pasos: armar, seguir y frenar. |
| `core/Bubbles.kt` | Posición de la burbuja y texto que se va entendiendo. |
| `core/Bye.kt` | Reconoce cuándo la persona se despide, lo diga como lo diga, y qué pidió antes de despedirse. |
| `core/Calls.kt` | Los llamados que la persona enseña. |
| `core/Canales.kt` | Dónde está una charla en el menú. |
| `core/Caps.kt` | El registro de acciones, con su riesgo, y los niveles de autonomía. |
| `core/Cinturon.kt` | Filas que dan la vuelta sin fin. |
| `core/Claude.kt` | Habla con la API de Claude, que es paga y opcional. |
| `core/Clip.kt` | Reconoce qué es un texto copiado o compartido. |
| `core/Comun.kt` | Common Voice, de Mozilla. |
| `core/Cuenta.kt` | Reglas del usuario, la contraseña y las llaves. |
| `core/Datos.kt` | Entiende las preguntas sobre datos personales y los pedidos de ajustes, y arma las respuestas. |
| `core/Deck.kt` | Los botones propios de cada reproductor. |
| `core/Desk.kt` | Recordatorios, rutinas, listas, notas, metas y modos. |
| `core/Dock.kt` | Dónde se acomoda la pestaña. |
| `core/Docs.kt` | Saca el texto de un archivo. |
| `core/Doctor.kt` | El diagnóstico: de lo medido a una causa probable. |
| `core/Duet.kt` | Los avisos y tareas del puente con Duet. |
| `core/Dyn.kt` | Reconoce tablas, pasos, ingredientes y otras formas en una respuesta. |
| `core/Ear.kt` | El test de transcripción y las palabras aprendidas. |
| `core/Echo.kt` | Le saca al micrófono la voz de la propia ADA. |
| `core/Edades.kt` | La edad que pide cada inteligencia. |
| `core/Edicion.kt` | En qué se diferencia la ADA de todos de la de quien la hizo. |
| `core/Elegidas.kt` | Qué canciones nombra una respuesta. |
| `core/ElevenLabs.kt` | Voz natural (y, si se activa, transcripción más precisa) con ElevenLabs. |
| `core/Enlaces.kt` | Los enlaces de una respuesta: se ve el nombre y nunca la dirección, y al tocarlo se va a donde lleva de verdad. |
| `core/Entrada.kt` | Lo que se inventa para un solo permiso y prueba que la respuesta es de ese pedido (PKCE, S256). |
| `core/Examples.kt` | Cuándo una respuesta con enlaces gana con unas fotos de ejemplo, y qué buscar. |
| `core/Facts.kt` | Lo que ADA sabe de la persona: cómo se suma un dato, cuál reemplaza a otro, cuál se olvida y cuáles vienen al caso. |
| `core/Fast.kt` | Entiende órdenes comunes sin IA. |
| `core/Finder.kt` | Encuentra el enlace exacto de una canción o un video. |
| `core/Gauge.kt` | Números de la voz para el diagnóstico. |
| `core/Glance.kt` | Reconoce cuándo le piden que mire la pantalla. |
| `core/Growth.kt` | Niveles, medallas y prueba. |
| `core/Habits.kt` | Las reglas de los hábitos y las rachas. |
| `core/Hellos.kt` | Los saludos según el momento. |
| `core/Hilo.kt` | Un mensaje, solo con lo que hace falta para acomodarlo. |
| `core/Honest.kt` | Que no diga que hizo algo que ninguna herramienta confirmó. |
| `core/Hushed.kt` | Cómo salió una acción y si se cuenta en voz alta. |
| `core/Juego.kt` | Un premio, o lo que se descontó al deshacerlo. |
| `core/Kit.kt` | Elige qué herramientas mandarle a cada IA. |
| `core/Lanzada.kt` | Una versión publicada en la página de versiones de GitHub. |
| `core/Lingo.kt` | El traductor: idiomas y formas de traducir. |
| `core/Link.kt` | El cifrado y los mensajes entre equipos. |
| `core/Listener.kt` | Detecta voz, final de frase e interrupciones. |
| `core/Live.kt` | Una charla en vivo con Gemini: escucha y habla sin pasar por texto. |
| `core/Llegada.kt` | Los pasos de la bienvenida y la manera de ser. |
| `core/Llevar.kt` | Qué ajustes viajan en la copia. |
| `core/Lugar.kt` | Un lugar para mostrar en la charla con su mapa. |
| `core/Mail.kt` | Leer, buscar y mandar correo. |
| `core/Make.kt` | Arma archivos a partir de texto: Word, Excel, PowerPoint, PDF y cualquier formato de texto. |
| `core/Mcp.kt` | Habla con otras apps por MCP. |
| `core/Meet.kt` | Resumen, decisiones y tareas de una reunión. |
| `core/Memory.kt` | Los recuerdos: origen, fecha y reemplazo. |
| `core/Mini.kt` | Las actualizaciones chicas. |
| `core/Names.kt` | Compara nombres por cómo suenan, para entender «potifi» o «guasap». |
| `core/Near.kt` | Se queda con la voz de quien está cerca. |
| `core/Novedades.kt` | Lo que trae esta versión, en pocas palabras. |
| `core/Orders.kt` | Pedidos para Duet, Claude y Claude Code. |
| `core/Packs.kt` | Voces que se bajan una vez y después hablan adentro del teléfono: gratis, sin límite y sin internet. |
| `core/Palabras.kt` | Las 2048 palabras en español de BIP-39, de la lista de trezor/python-mnemonic (MIT): cortas, comunes y distintas entre sí en las primeras letras. |
| `core/Paquetes.kt` | De dónde se baja: un repositorio público de GitHub, una versión y una carpeta adentro. |
| `core/Pauses.kt` | Empareja las pausas de la voz: las cortas quedan igual y las largas se achican, así no se frena en cada coma ni en cada punto. |
| `core/Pend.kt` | Junta y ordena los pendientes. |
| `core/Phrases.kt` | Lo que ADA contesta sin tener que pensarlo. |
| `core/Pictures.kt` | Busca imágenes para mostrar en la charla: con Tavily si hay clave y, si no, en Wikimedia Commons, que es libre. |
| `core/Piel.kt` | El aspecto elegido: claro, oscuro o el que tenga el teléfono. |
| `core/Pixel.kt` | El pixel art. |
| `core/Played.kt` | Qué salió por el parlante y cuándo. |
| `core/Profile.kt` | Los perfiles de contexto. |
| `core/Prompt.kt` | Las instrucciones que recibe la IA. |
| `core/Puertas.kt` | Algo de la app que se abre o se hace con un toque: una pantalla, un ajuste, una acción, una conexión o un canal. |
| `core/Ranks.kt` | Los 20 rangos y sus colores. |
| `core/Region.kt` | De dónde es el teléfono, y lo que cambia por eso: fechas, estaciones, manera de hablar y voces. |
| `core/Reserva.kt` | Lo privado que se contestó: solo en memoria. |
| `core/Resorte.kt` | Un resorte: va de 0 a 1 en `ms` milésimas. |
| `core/Riel.kt` | El recorrido de la barrita por el borde de la pantalla. |
| `core/Routine.kt` | Arranca una rutina de Claude Code. |
| `core/Runway.kt` | Calcula los tramos para que hable de corrido. |
| `core/Score.kt` | Las cuentas de los gráficos: cuánto se hizo cada día, la semana y el ánimo. |
| `core/Screens.kt` | Interpreta la pantalla de otra app. |
| `core/Seek.kt` | La búsqueda en todo lo propio. |
| `core/Sense.kt` | Buscar por lo que quiere decir y no solo por las letras: «laburo» y «trabaja», «coche» y «auto». |
| `core/Setup.kt` | Reconoce y guarda claves y conexiones. |
| `core/Shop.kt` | Compara productos y pesa las fuentes. |
| `core/Signs.kt` | Lo que ADA dice con palabras se muestra con símbolos: «96 por ciento» es 96%, «23 grados» es 23° y «2 más 2» es 2 + 2. Es solo para la vista: la voz sigue leyendo el texto original. |
| `core/Skills.kt` | Una skill que no se puede usar, con el motivo en palabras. |
| `core/Sordera.kt` | Android puede dejar el micrófono abierto y entregar silencio: otra app lo está usando, o está apagado en el panel rápido. |
| `core/Spark.kt` | Las ganas de charlar: cuándo saca tema ella y con qué, sin volverse pesada. |
| `core/Style.kt` | Qué clase de respuesta pide: de eso depende el largo y la forma, no de una regla fija. |
| `core/Tarea.kt` | Qué dibujo corresponde a cada tarea. |
| `core/Temas.kt` | Un asunto dentro de un canal. |
| `core/Tint.kt` | Los colores de la app. |
| `core/Trail.kt` | El registro de actividad y qué se puede anotar. |
| `core/Tune.kt` | Las canciones y el catálogo. |
| `core/Turno.kt` | Se ajusta al ritmo de cada persona. |
| `core/Umbral.kt` | Por dónde se abre un enlace. |
| `core/Uso.kt` | Las cuentas del uso, las recomendaciones y lo que se pregunta sobre el celular. |
| `core/Vault.kt` | La copia en un archivo, cifrada con una contraseña que solo sabe la persona. |
| `core/Vitals.kt` | El estado del teléfono. |
| `core/VoicePrint.kt` | Reconoce el llamado por cómo suena. |
| `core/Voseo.kt` | Arregla los verbos del voseo que el oído escribe mal. |
| `core/Vuelta.kt` | Pedidos para que se muestre ella misma: el recorrido que prueba sus funciones y los dibujos de carga. |
| `core/Wake.kt` | Decide, a partir de lo que se transcribió, si estaban llamando a ADA. |
| `core/WebSocket.kt` | La conexión permanente que usa la charla en vivo. |
| `core/Who.kt` | Reconoce de quién es una voz. |

## Las IA y la charla (14)

| Archivo | Para qué |
|---|---|
| `core/llm/Cloud.kt` | La copia en Supabase de la persona, por HTTP. Cada fila tiene dueño y las reglas de la base impiden ver las ajenas. |
| `core/llm/Cooldowns.kt` | Recuerda hasta cuándo no conviene llamar a cada IA. Sobrevive a que Android reinicie la app. |
| `core/llm/History.kt` | Recorta y resume la charla para cada IA. |
| `core/llm/Models.kt` | Los modelos y cuánto piensan. |
| `core/llm/Msg.kt` | Un mensaje de la charla. |
| `core/llm/Offline.kt` | Órdenes simples que ADA cumple sola cuando ninguna IA puede contestar. |
| `core/llm/OpenAiCompat.kt` | Habla con las IA de formato compatible. |
| `core/llm/Provider.kt` | Los proveedores y sus tipos de falla. |
| `core/llm/Quota.kt` | Cuenta los tokens usados en el día. |
| `core/llm/Router.kt` | Elige qué IA contesta y cambia si falla. |
| `core/llm/Speed.kt` | Recuerda cuánto tarda cada IA en decir la primera palabra y evita empezar por una que viene lenta. |
| `core/llm/Weather.kt` | El clima de Open-Meteo: sin clave y sin decir quién pregunta. |
| `core/llm/WebSearch.kt` | Búsqueda en internet para las IA que no traen una propia (Tavily: 1.000 búsquedas gratis por mes). |
| `core/llm/Wire.kt` | Traduce la charla al formato de cada API. |

## Fuera de la app

| Carpeta | Qué hay |
|---|---|
| `app/src/main/res`, `assets` | Dibujos, letra, fotos, licencias y el modelo de voz (este último no está en el repositorio) |
| `app/src/manos`, `app/src/musica` | Variantes del instalador: con control de otras apps, o solo con lo necesario para saber qué suena |
| `compu/` | El programa para Windows: `main.go` (ventana y configuración), `agent.go` (órdenes), `link.go` (cifrado), `cloud.go` (Supabase), `files.go` (archivos), `sys_windows.go` (Windows) |
| `supabase/schema.sql` | Las tablas y sus reglas de acceso |
| `pruebas/java` | Pruebas del núcleo |
| `pruebas/pantallas` | Pruebas de pantalla y del servicio |
| `pruebas/equipo` | El servidor de mentira y la configuración de las pruebas |
| `herramientas/` | `modelos.sh` baja los modelos, `armar.sh` hace el instalador, `mini.py` la actualización chica y `salto.sh` prueba el paso entre versiones |
| `scripts/dev/` | Instalar y revisar una versión de prueba en un teléfono conectado |
| `docs/` | Esta guía, decisiones, calidad, licencias y planes |

## Las tablas de Supabase

| Tabla | Qué guarda |
|---|---|
| `mensajes`, `resumenes` | La charla y sus resúmenes |
| `memoria`, `vinculo` | Los recuerdos y la personalidad |
| `habitos` | Hábitos y ánimo |
| `dispositivos`, `ordenes` | Los equipos y sus mensajes, ya cifrados |
| `ada_dueno`, `avisos_duet`, `para_duet` | El puente con Duet |

Todas tienen reglas por fila: cada cuenta ve solo lo suyo.
