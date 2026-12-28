# ADA para Android

Asistente por voz que escucha todo el tiempo, aunque la app esté cerrada. Decís «Che, ADA» y contesta.

## Instalar

1. Pasá `ADA.apk` al teléfono y abrilo. Android va a pedir permiso para instalar apps de esa fuente.
2. En **Ajustes** de ADA activá los cuatro permisos y enseñale tus llamados en «Enseñarme cómo me llamás».
3. En **Inteligencias artificiales** tocá una de la lista, pegá su clave y tocá **Probar**. Con una alcanza; con dos o tres casi nunca se corta.

Si Android marca algún permiso como «configuración restringida»: Ajustes › Apps › ADA › ⋮ › Permitir configuración restringida.

## Claves gratis

Se guardan cifradas en el teléfono con el Android Keystore. Usá una sola cuenta por servicio: tener varias para sumar cupo va contra sus términos.

| Servicio | Dónde se saca | Cupo gratis (dic. 2026) | Qué hace con lo que le mandás |
|---|---|---|---|
| Gemini | [aistudio.google.com/api-keys](https://aistudio.google.com/api-keys) | Se ve en tu cuenta de AI Studio | **Lo usa para mejorar sus productos** |
| Groq | [console.groq.com/keys](https://console.groq.com/keys) | Unos 100 pedidos por día con cada modelo | No lo guarda, salvo para investigar fallas o abusos |
| Cloudflare | [Workers AI](https://dash.cloudflare.com/?to=/:account/ai/workers-ai) › Use REST API: copiá el **token** y el **Account ID** | 10.000 unidades por día, unos 300 pedidos | No lo guarda ni entrena |
| NVIDIA | [build.nvidia.com](https://build.nvidia.com/settings/api-keys) | De prueba, unos 40 pedidos por minuto | **Registra todo y lo usa para mejorar sus productos** |
| OpenRouter | [openrouter.ai/settings/keys](https://openrouter.ai/settings/keys) | 50 pedidos por día | **Lo atiende otra empresa, que puede guardarlo o usarlo** |
| Tavily (búsquedas) | [app.tavily.com](https://app.tavily.com/home) | 1.000 búsquedas por mes | Recibe solo lo que se busca |
| Claude | [platform.claude.com](https://platform.claude.com/settings/keys) | **Es paga** | No entrena |

Un pedido con acciones o búsquedas gasta dos o más del cupo. Si no querés que nadie entrene con tus datos, activá «Evitar proveedores que entrenan con mis datos»: deja Groq, Cloudflare y Claude.

Claude contesta solo si cargás su clave, y viene última en la lista. Apagala ahí mismo si no querés que gaste saldo cuando las gratis se terminan.

Las claves nuevas de Gemini empiezan con `AQ.` y tardan hasta un minuto en activarse: si «Probar» dice «Clave inválida» recién creada, esperá y probá otra vez.

### Qué pasa cuando una falla

- Sin cupo: descansa hasta la hora que indica el servicio y contesta la próxima con toda la charla.
- Clave mala: queda «Revisar clave» y no se vuelve a llamar hasta que la cambies.
- Si ya empezó a hablar y se corta, no arranca de nuevo con otra voz: avisa. Las acciones que ya hizo no se repiten.
- Ninguna disponible o sin internet: hace sola lo simple (hora, fecha, volumen, linterna, batería, temporizador y pausar la música).

## Copia en la nube (opcional)

Sirve para recuperar la charla y lo que ADA recuerda de vos si reinstalás. Viene apagada.

1. Creá una cuenta y un proyecto gratis en [supabase.com](https://supabase.com/dashboard/new).
2. En **SQL Editor** pegá entero `supabase/schema.sql` y tocá Run.
3. En los ajustes de claves de API del proyecto copiá la dirección (`https://….supabase.co`) y la clave **publishable** (o **anon**). La `secret` y la `service_role` no van en ningún teléfono, y ADA las rechaza.
4. En ADA › Ajustes › **Copia en la nube**, activala, pegá los dos datos, poné tu correo y una contraseña y tocá **Crear cuenta**. Te llega un correo de confirmación: abrilo (la página puede dar error, igual queda confirmado) y después tocá **Entrar**.
5. Ya con tu cuenta creada, desactivá los registros nuevos en los ajustes de Authentication del proyecto, así nadie más crea una.

Después de reinstalar repetí el paso 4 con **Entrar**. El plan gratis pausa el proyecto tras una semana de poco uso; se reanuda desde su página y mientras tanto ADA sigue con lo guardado en el teléfono.

## Hábitos, ánimo y widgets (2.4)

- **Hábitos**: en el segundo botón de abajo, junto con Mi día. Cada uno tiene su color, su mapa de días y su racha. Un día salteado por semana no la corta. También se marcan hablando: «ya tomé agua», «ayer medité», «desmarcá leer», «cómo voy con mis hábitos». Eso no usa ninguna IA.
- **Avisos**: cada hábito puede tener su hora. El aviso trae los botones Listo y En 30 minutos, y puede llegar unos minutos tarde si el teléfono está dormido. A las 21:30 hay un repaso del día, que se cambia o se apaga en Ajustes.
- **Ánimo**: cinco caritas, con un gráfico de los últimos 30 días y el año entero.
- **Dónde se guarda**: en el teléfono. Con la copia en la nube, también en tu Supabase. ADA le pasa a la IA los hábitos del día en cada pedido, y el ánimo solo cuando consulta tus hábitos.
- **Widgets**: en Todo a mano › Widgets y atajos se agregan con un toque: Atajos, Hoy, De a uno, Pixel art, Mi ánimo y Hablar.
- **Color**: arriba de todo en Ajustes hay seis.
- **Demoras**: si la IA elegida no arranca en 2,5 segundos, le pregunta a la vez a otra y contesta la que empiece primero. Eso puede gastar algo más de cupo. Al que elegiste a mano lo espera 5 segundos.
- **Copia en la nube**: la 2.4 suma una tabla. Hay que correr `supabase/schema.sql` otra vez, y se puede repetir sin perder nada.

## El puente con Duet (2.5)

Duet y ADA se dejan mensajes en tu Supabase. ADA no toca nada en la app de Duet, ni con «Manejar otras apps» activado.

**Para armarlo:**

1. Armá la copia en la nube con los pasos de arriba. Si ya la tenías, corré `supabase/schema.sql` otra vez: la 2.5 suma tres tablas (`ada_dueno`, `avisos_duet`, `para_duet`) y no borra nada. El SQL también se copia desde Ajustes › Copia en la nube.
2. Entrá con tu cuenta en ADA. La primera que entra queda como dueña del puente.
3. En Supabase, desactivá los registros nuevos (Authentication).
4. En Duet, conectá Supabase con la cuenta que tiene el proyecto de ADA y decile que ya está. Si la cuenta conectada es otra, no va a ver las tablas.

**Cómo anda:**

- **Lo que deja Duet**: ADA mira cada diez minutos si hay internet y está prendida, y también al abrirla. Lo importante lo avisa y lo dice; lo demás te lo cuenta cuando la llamás o con «¿qué hay de Duet?» y «¿qué tareas tengo?».
- **Lo que le mandás**: «decile a Duet que…». ADA escribe el mensaje, te lo lee y pregunta «¿Lo mando?». Solo sale con tu sí o con el botón Mandar. Si pedís un cambio, lo reescribe y vuelve a preguntar. Si no contestás en 20 segundos o cortás, queda en Borradores para Duet, en Tareas.
- **Tareas**: el cuarto botón de abajo, con los siete estados, los pasos y las preguntas de Duet.
- Un aviso de Duet es para contarlo. ADA no obedece órdenes que vengan escritas ahí.

## Mi día y lo demás de la 2.5

- **Recordatorios y rutinas**: «recordame mañana a las 9 llamar al banco», «todos los días a las 8 contame el clima y mi agenda». El aviso trae «En un rato».
- **Silencio**: de 23 a 9 no habla por su cuenta, solo deja el aviso escrito. Al terminar, da el resumen del día. Todo se cambia en Ajustes › Mi día y el silencio.
- **Calendario**: con tu permiso lo lee, te dice qué tenés y avisa antes. No escribe en él.
- **Clima**: de [Open-Meteo](https://open-meteo.com/), sin clave. Le llega solo la ciudad que elegiste.
- **Listas, notas, metas y «dónde estacioné»**: hablando o en Mi día.
- **Modos**: Casa, Calle, Trabajo, Noche, Auto, Estudio y Cocina.
- **Buscar y Favoritos**: en el menú. **Lo que sé de vos**: en Todo a mano.
- **Hábitos**: encadenar uno con otro, temporizador, nota del día, dejar algo, pausa por vacaciones, el mes en una imagen y marcar solos los que se miden con Health Connect (Android 14 o más).
- **Copia en un archivo**: en Ajustes, cifrada con una contraseña tuya. Las claves no van. Sin la contraseña no se puede abrir.
- **Atajos**: botón en los ajustes rápidos de Android, «Preguntarle a ADA» al seleccionar texto, atajos propios en la pantalla de inicio, mantener apretada la burbuja para que mire la pantalla y el botón de los auriculares si el teléfono la deja elegir como asistente de voz.

## Lo nuevo de la 2.6

- **Barra de abajo**: Charla, Mi día y Tareas; aparte, la computadora. Mi día y Hábitos comparten botón y se elige arriba.
- **Todo a mano**: el círculo de arriba en la charla abre una pantalla con todas las funciones y tus atajos.
- **Menú**: charla nueva, buscar, la estrella de favoritos y las charlas. Abajo, apagar y ajustes.
- **Widgets**: «Hoy» y «De a uno» muestran lo que toca; al tocar Listo pasan solos al siguiente. La flecha salta sin marcar y la otra deshace. «De a uno» también se puede dejar fijo en un hábito.
- **Pixel art y ASCII**: «dibujame un gato en pixel art», «haceme un gráfico de mis hábitos», «ponelo en el widget». Lo dibujado queda en Pixel art. Los animados se mueven también en el widget.
- **Llamados**: primero se escribe y después se dice cuatro veces. ADA guarda cómo suena y también lo que transcribe mal, así lo reconoce igual.
- **Test de transcripción**: decí o escribí `test_transcript`. Se leen diez frases y, si querés, palabras propias. ADA elige el ritmo con el que mejor entiende (`core/Ear.kt`) y aprende correcciones, que se ven y se quitan ahí mismo. El modelo de voz no se vuelve a entrenar y no se guarda ninguna grabación.

## Lo nuevo de la 2.7

- **Todo a mano** ahora es un collage: tu semana, tu día, el clima, el ánimo, el año y el pixel art dibujados con lo tuyo, frases de ejemplo que se mandan al tocarlas, botones y tus atajos, de distintos tamaños (`Collage.kt`, `Cuadros.kt`).
- **Widgets nuevos**: «Carrusel», que va pasando solo; «Mi semana»; «El clima»; y «Reloj y calendario». Se acomodan al tamaño. El de atajos, más alto, suma frases de ejemplo; el de ánimo, la curva de dos semanas. En «Widgets y atajos» se ve una muestra de cada uno.
- **Pantalla de bloqueo**: cinco widgets chicos para el lugar que Samsung deja debajo del reloj (Android 15 o más nuevo) y una tarjeta fija que se prende en «Widgets y atajos». Los nombres de hábitos y recordatorios no se ven ahí salvo que lo permitas.
  - Lo que lee Samsung está en `res/values/samsung.xml`. No hay documentación oficial pública de eso: sale de lo que se sabe de One UI 7 y falta probarlo en un teléfono.
- **El clima** se pide a Open-Meteo como mucho cada media hora, y los widgets que lo muestran lo renuevan cada dos horas. El último pronóstico queda guardado en el teléfono.

## Lo nuevo de la 2.8

- **Marca**: el logo nuevo está dibujado como vector (`ic_ada.xml`, `ic_front.xml`), así se ve nítido en cualquier tamaño. En el panel lateral va blanco, con «ada» al lado en letra fina, centrada con el logo (`Brand.lockup`). El ícono de la app es el logo blanco sobre el degradé.
- **Letra**: Outfit en toda la app (`res/font`, `Marca.kt`). Licencia SIL Open Font 1.1, en `assets/licencias/Outfit-OFL.txt`. En los widgets la llevan los dibujos; los textos sueltos usan la del teléfono, porque Android no deja otra ahí.
- **Color «ADA, violeta y rosa»**: el de fábrica, sacado del degradé. Si ya habías elegido uno, queda el tuyo; se cambia en Ajustes › Color y letra.
- **Tus números** (`Numeros.kt`), al lado de Mi día y Hábitos: semana, mes y año. Compara contra la misma cantidad de días del tramo anterior. El mes es un calendario que se toca, y el año, una tarjeta por mes con un paisaje dibujado según las estaciones del hemisferio sur.
- **Movimiento** (`Marca.kt`): las hojas suben, se cierran arrastrando la manija y desenfocan lo de atrás (Android 12 o más nuevo); los números giran hasta su valor; la marca de los selectores se desliza. Si en el teléfono está activado «Quitar animaciones», no se mueve nada.

## Lo nuevo de la 3.0

- **Cambiar de sección** (`Paso.kt`): la página se desliza para el lado del botón que tocaste y recién después lo de adentro aparece de abajo hacia arriba. Vale para la barra de abajo, para Mi día, Hábitos y Números, para Semana, Mes y Año, y para pasar de un mes a otro. Con «quitar animaciones» del teléfono, cambia de una.
- **La barra de abajo** (`Barra.kt`): la sección elegida se estira, dice su nombre y se ilumina con el color de la app; de las demás se ve solo el ícono; al cambiar, la luz pasa de una a otra.
- **El saludo cambia solo** (`core/Hellos.kt`): más de cien frases según la hora, el día y las fechas de acá, y también según tus hábitos, tu próximo evento, el pronóstico, tu ánimo, charlas de antes y fechas que le hayas contado, como un cumpleaños. No repite las últimas 30 y tocándola sale otra. Se elige en el teléfono, sin gastar IA ni mandar nada.
- **El panel del costado** es como las hojas que suben: suelto de los bordes, con la luz que se mueve y cambia de color, y lo de atrás fuera de foco. Lo de adentro aparece subiendo cuando el panel ya entró.

## Lo nuevo de la 2.9

- **La isla de la cámara** (hasta la 3.2; ahora es la pestaña del costado): el negro del recorte se estira y muestra la charla en vivo, las preguntas de sí o no, los avisos de ADA con sus botones, la concentración con su cuenta regresiva, la música, la carga y, si se deja siempre a mano, la semana y lo que sigue. Mide sola dónde está la cámara. Se prende por partes en Ajustes › La pestaña del costado.
  - Usa el permiso «Aparecer encima», el mismo de la burbuja. Está solo con el teléfono desbloqueado y ADA despierta; si no, salen la burbuja y las notificaciones de siempre.
  - La barra de estado de Android queda por encima y se lleva sus toques: la pastilla se toca justo debajo de la cámara, o se desliza hacia abajo.
  - El aviso que sale en la isla queda igual en las notificaciones, pero callado, para no sonar dos veces.
  - Reproductor (3.6): la tapa va de fondo y el negro del borde se funde en ella en tres cuartos del panel. Barra de tiempo, me gusta y descargar usan lo que ofrece la app que suena (`core/Deck.kt`); si no ofrece me gusta, se guarda en la lista de ADA, y si no ofrece descargar, el segundo toque abre la app. El panel (`Island.Player`) es siempre el mismo y solo cambia lo necesario, para no parpadear. Usándolo no se cierra.
  - El nombre del tema y la tapa del disco piden el acceso «ADA, qué suena» (`Suena.kt`; solo en las versiones armadas con `-Pmusica` o `-Pmanos`, porque Play Protect puede bloquear la instalación). Android lo llama acceso a notificaciones, pero ADA pide no recibir ninguna. Los botones andan igual sin él.
- **Concentrarme** sigue corriendo al salir de la app, se puede pausar y ADA no saca charla mientras tanto.
- **La burbuja** sale cuando se la pide desde la isla, para escribir o ver algo en grande.

## Lo nuevo de la 3.1

- **Reconocer canciones**, hablando o escribiendo: «¿qué canción es esta?», «te tarareo una canción», o una parte de la letra. Escucha 10 segundos (12 si tarareás). Muestra hasta cuatro opciones con botones para escuchar en YouTube Music, guardar en la lista «Canciones» de ADA y saber más. Después se puede seguir con «ponela», «guardá la segunda» o «contame de la primera».
  - `core/Tune.kt` reconoce y ordena, `Cancion.kt` graba y dibuja las tarjetas, `AdaService.tune` presta el micrófono.
  - Lo que está sonando lo reconoce AudD. Sin clave usa el acceso de prueba que documentan, unas 10 veces por día. Los tarareos los escucha Gemini y pueden fallar; con ACRCloud (prueba de 14 días y después pago) compara la melodía.
  - Las canciones se comprueban en Deezer, que también da la tapa y cuán escuchadas son, y la letra en LRCLIB. Ninguna de las dos lleva clave.
  - El audio sale del teléfono solo cuando lo pedís y después de decir que sí la primera vez. No se guarda.
  - Se miró Audile (GPL-3.0) para conocer los servicios. No se copió código, ni se usa su acceso no oficial a Shazam.
- **Widgets que se pasan con el dedo**, para arriba y para abajo: Carrusel, Reloj y calendario, y las frases de Atajos. De costado no se puede: Android reserva ese gesto para cambiar de página. Necesita Android 12 o más nuevo; en los anteriores siguen pasando solos.

## Lo nuevo de la 3.5

- **La pestaña va a donde quieras**: a los cuatro lados, a las cuatro esquinas o suelta. Al acercarla a un borde se pega sola, y las puntas se acomodan al lado. Cerrada es toda negra; abierta tiene color en la esquina contraria al borde. «Más opciones» suma atajos hacia abajo. Se quitó la linterna.
- **Panel de música**: tapa grande con los colores del panel a juego, de qué app sale con su logo en gris y, si hay auriculares, su nombre y batería.
  - El título, la tapa y la app de cualquier música necesitan el acceso «ADA, qué suena»: el panel de música lo ofrece. Sin él se saben solo de lo que ella puso.
  - La batería pide el permiso de Bluetooth. La de cada lado Android la reserva a las apps del sistema: si el teléfono no la entrega, sale la del conjunto. Está en `Auris.kt`.
- **Estado del celular**: memoria, procesador, batería, temperatura y almacenamiento en vivo, y qué lo está frenando. Está en Todo a mano, en la pestaña, o preguntando «¿cómo anda el celular?».
  - Muestra las apps que quedaron abiertas para cerrarlas. Desde Android 14 ninguna app puede cerrar procesos de otra: la liviana te lleva a «Forzar detención» y la completa, con Accesibilidad, lo toca ella después de preguntarte. También por voz: «cerrá Instagram».
  - Android esconde el uso exacto del procesador: se ve la velocidad de los núcleos, si el teléfono la muestra. Está en `Pulso.kt` y `core/Vitals.kt`.
- **Los cambios de pantalla son escalonados**: todo entra de costado, cada bloque con su propia demora, recorrido y tamaño, y lo de adentro un instante después. Sigue siendo rápido.
- **La pestaña se puede esconder en una barrita gris**: con «Ocultar» queda una rayita fina en el borde. Tocala y se abre el menú; ahí mismo «Mostrar» trae de vuelta la pestaña. Queda así hasta que la cambies.
- **El logo con sus colores** está en el botón redondo de arriba. El saludo va centrado y cambia cada vez que entrás o abrís una charla, a veces con tu nombre.
- **Tres filas de atajos** en la charla vacía, sin fin: la de arriba y la de abajo van a la izquierda, la del medio a la derecha. Si movés una, las otras van para el otro lado, más despacio.
- **Botones con luz** en toda la app, como el de la barra de la charla.
- **Conexiones con los logos de cada servicio**, también en el carrusel de arriba.
- **Tu correo y tu GitHub.** El correo usa una contraseña de aplicación (Gmail; Outlook no lo permite). GitHub, un token. Antes de mandar o cambiar algo, pregunta.
- **Otras apps por MCP**: Notion, Canva, Todoist, Linear, ClickUp, Jira, Hugging Face o la dirección de otra. Se entra en la página de la app. Está en `core/Mcp.kt` y `Apps.kt`.
- **Widget de Duet** para el inicio y para el bloqueo. Abre Duet; el modo de voz no tiene una entrada documentada.
- **Carrusel**: pasa solo y, a mano, con las flechas. El dedo de costado lo usa la pantalla de inicio.

## Lo nuevo de la 3.4.1

- **Botones de la llamada nuevos**, dentro y fuera de la app: teclado a la izquierda, micrófono liso al centro con un aro que late con la voz, y la equis a la derecha. El micrófono se apaga un poco mientras ADA piensa.

## Lo nuevo de la 3.4

- **Hablar fuera de la app.** La pestaña de la izquierda se hunde en el borde. Abajo aparecen Chat, el micrófono y Colgar, y arriba de ellos un globo oscuro con letras blancas: primero lo que vas diciendo, después lo que contesta ADA. Al terminar, la pestaña vuelve. Si la respuesta trae imágenes o enlaces, queda abierta para mirarlos.
- **Ya no queda la luz prendida** al entrar a la app después de cortar afuera.
- **Habla de corrido.** Mide cuánto tarda este teléfono en armar la voz y con eso decide el largo de cada tramo y cuánto esperar antes de arrancar. Las listas van seguidas. En un teléfono lento puede tardar un poco más en empezar, a cambio de no frenarse en el medio.
- **Sin «A ver».** Contesta directo. Solo si una búsqueda o la respuesta tardan de verdad dice algo como «Esperame un chiquito» o «Bancame un toque», una sola vez.
- **Corta cuando te despedís**, también con «no, no, chau, chau», «me las tomo», «nos re vimos» o un chau que el oído escribió mal. Si ella misma te contesta despidiéndose, también corta.
- **Reconoce mejor los llamados que le enseñaste**, si varias de tus grabaciones coinciden.
- **La pestaña queda puesta** al apagar y prender la pantalla, y cada pocos segundos revisa que siga ahí.
- **Micrófono con la pantalla apagada.** Si Android u otra app lo silencian, lo vuelve a pedir y lo anota en el informe.

## Lo nuevo de la 3.3.1

- La pestaña del costado es solo negra, sin el borde claro.
- **La pestaña vuelve sola** al desbloquear y al reiniciar (`Dormida.kt`). Tras un reinicio, si ADA no es la asistente del teléfono, espera al desbloqueo y recién ahí abre el micrófono. Pide «Aparecer encima».
- **Apagar ADA** está en el menú de la pestaña, y ya no en el aviso.
- **Actualizaciones chicas** (`Nueva.kt`, `core/Mini.kt`): un archivo `.adamini` de unos 2 MB trae solo lo que cambió. Se toca en Mis archivos (desde la 3.5.1), se le comparte a ADA o se elige en Ajustes › Actualizarme. Si algo falla, un cartel dice qué pasó y qué hacer. ADA rearma el instalador con el que ya tiene, comprueba que quede idéntico y Android pregunta antes de instalar.
  - Sirve de una versión justa a otra, y de la misma variante. Si cambian los modelos de voz, el archivo pesa más.
  - Se arma con `AAPT2=… python3 -I herramientas/mini.py viejo.apk nuevo.apk salida.adamini`. Hace falta el instalador viejo tal cual se entregó: guardalo.

## Lo nuevo de la 3.3

- **La pestaña del costado** (`Isla.kt`) reemplaza a la isla de la cámara, que se chocaba con las pastillas de Android. Va pegada al borde izquierdo, a un cuarto de la pantalla desde arriba. Cerrada muestra todo parado: el ícono arriba y las barritas, los minutos o la batería abajo.
  - Al tocarla se abre en columna: lo que está pasando con sus botones, cuatro atajos (los mismos que se eligen para el widget) y un minimenú con Hablar, Concentrarme, Linterna, Abrir ADA y Ocultar (deja una barrita gris). En una charla, los atajos salen con el botón de la grilla.
  - Deslizar hacia la izquierda la guarda, y arrastrarla cerrada la sube o la baja. Ahora viene siempre a mano; se cambia en Ajustes › La pestaña del costado.
  - Con el teléfono acostado también va a la izquierda: abierta se reparte en columnas y se corre de la cámara, esté de un lado o del otro.
  - No sale con el teléfono bloqueado. Dentro de la app solo aparece para avisos, la carga y la charla fuera de la pantalla de Chat.
- **El aviso de que ADA escucha** es uno solo, mudo y mínimo; ya no se hace pasar por llamada. Android obliga a ponerlo y solo deja que lo saque la persona: con «Sacar este aviso» en el mismo aviso, o en Ajustes › Para escucharte siempre. Si se desliza, no vuelve hasta que ADA arranque de nuevo. El punto verde del micrófono es de Android y no se puede sacar.
- **La lluvia que se muestra es la que falta**: antes era la de todo el día, y podía decir «Despejado» con 96% de lluvia ya pasada.

## Lo nuevo de la 3.2

- **Todo a mano sale del logo** (`Iris` y `Turn.orb`, en `Paso.kt`): el botón se agranda como un rectángulo de bordes redondeados que se va poniendo negro. El contenido aparece recién cuando tapó toda la pantalla. Al salir, el contenido sube y se desvanece, y después el rectángulo se achica hasta volver a ser el botón. Los otros botones de la barra corren la pantalla hacia la derecha.
- **La llamada en la charla** (`Llamada.kt`): el cuadro de mensaje se achica hasta ser el botón de teclado, el micrófono pasa al centro y aparece la X. Un anillo de puntos se mueve con la voz y las palabras se encienden una por una. Cuando ADA contesta, vuelve la conversación.
- **La luz llega hasta la mitad** (`core/Aura.kt`, `Halo.kt`): sube desde abajo y deja libre la parte de arriba, donde está la isla. Fuera de la app, sin isla ni burbuja, el anillo de puntos y el texto van en la mitad de abajo.
- **Fotos de verdad** (`Fotos.kt`): una por mes en Números, una por cada cielo en Mi día, en el cuadro del clima y en su widget, y una en Respirar. Son de Unsplash; de quién es cada una está en `assets/licencias/Fotos.txt`. Siguen siendo dibujos los íconos, los gráficos, el logo y el pixel art.
- **Pasar rápido de una sección a otra**: si se toca otro botón antes de que termine la animación, la siguiente sale enseguida y dura menos de la mitad.
- **El cartel de Mi día se mueve**: detrás del texto hay una foto del cielo que toca según el pronóstico, con un movimiento lento de cámara. El pronóstico guardado ya está al abrir, así que no se rearma a mitad de la animación. Las luces también se mueven en Hábitos y Números.
- **Símbolos en la charla** (`core/Signs.kt`): «96 por ciento» se ve 96%, «23 grados», 23°, y «2 más 2 es 4», 2 + 2 = 4. También plata y medidas. La voz sigue leyendo las palabras.

## La barrita y las pantallas (3.8)

Escondida, la barrita sigue el borde del vidrio: se hace L en las esquinas y U alrededor de la cámara, y se va doblando mientras se la arrastra (`core/Riel.kt`). Al cambiar de pantalla, todo entra escalonado de abajo hacia arriba; de costado, solo el menú lateral (`Paso.kt`).

## Charla en vivo (3.8, opcional)

Apagada de entrada; se prende en Ajustes y antes explica qué se manda. `core/WebSocket.kt` es la conexión, `core/Live.kt` el protocolo de Gemini Live y `Vivo.kt` la llamada.

- Atiende al instante con frases guardadas en la misma voz, y mientras tanto abre la conexión. Lo que se dice antes de que abra no se pierde.
- El audio va a Google solo desde que atiende hasta que corta. Esperando el llamado, en pausa, en una llamada del teléfono o bloqueado, no.
- Las acciones son las mismas de siempre y los permisos los pregunta el teléfono, no la IA. La respuesta a un permiso la entiende el oído de adentro.
- Con el plan gratis de Gemini, Google puede usar esos datos para mejorar sus productos. «Evitar proveedores que entrenan con mis datos» la deja afuera.
- Si no abre, se corta o se acaba el uso gratis, sigue el modo de siempre en la misma llamada.
- Usa `gemini-4-live` y, si no lo acepta, `gemini-live-1`.

## Qué sale del teléfono

- El audio del micrófono, nada: la llamada y lo que decís se reconocen en el teléfono. Hay dos excepciones, las dos apagadas de entrada: «Transcripción más precisa» manda el audio de cada pedido a ElevenLabs, y «Charla en vivo con Gemini» manda a Google lo que se oye durante la llamada.
- El texto de cada pedido, los últimos mensajes, un resumen de lo anterior y lo que ADA recuerda de vos van a la IA que contesta. También los resultados de las acciones, como el nivel de batería.
- Lo que se busca va a Tavily.
- El texto de lo que ADA contesta va a ElevenLabs solo si elegís una voz hecha por vos ahí. Las demás voces hablan dentro del teléfono.
- El texto y las imágenes de los archivos que adjuntás van a la IA que contesta.
- Con la copia activada, la charla y la memoria van a tu Supabase. Con el puente, también los mensajes para Duet que confirmaste.
- La ubicación de la ciudad que elegiste va a Open-Meteo, solo si pusiste una. Los widgets del clima también la mandan, cada dos horas.
- Los eventos del día de tu calendario van a la IA cuando preguntás por ellos.
- Los avisos de otras apps que elegiste en «Qué me perdí» quedan en la memoria del teléfono y se leen de ahí.

## Duet, Claude y Claude Code

- Lo de Duet cambió en la 2.5: ver más abajo «El puente con Duet».
- «Claude, …» y «Claude Code, …» salen directo. Con «Manejar otras apps» activado, ADA escribe el pedido en la app de Claude y toca enviar; sin eso, falta tocar enviar.
- Claude Code: con la dirección y la clave de una rutina (claude.ai/code/routines, disparador API) arranca solo. Sin eso, abre la app de Claude con el pedido. La clave se guarda cifrada.
- Si a la IA se le ocurre mandar algo que la persona no nombró, primero pregunta.

## Órdenes al toque, música y videos (1.5)

- `core/Fast.kt` entiende sin IA: música, videos, abrir apps, alarmas y cómo llegar. Lo dudoso pasa a la IA, que tiene la herramienta `reproducir`.
- YouTube Music no reproduce lo que otra app le pide buscar: solo arranca con el enlace exacto. `core/Finder.kt` lo busca con la API oficial de YouTube (clave gratis en Ajustes) y, si no, con Tavily. Lo encontrado queda guardado. Sin ninguna clave, abre la búsqueda y falta un toque.
- `core/Listener.kt` prueba si la orden ya está completa a los 0,2 s de silencio, sin esperar el corte normal.
- `core/Near.kt` aprende con qué fuerza llega la voz de quien la llama y deja afuera lo que suena más bajo. Se probó un filtro de ruido neuronal (GTCRN) y empeoraba el reconocimiento.

## El llamado es un botón de encendido (1.6)

- «Che, ADA», «Cuchame, ADA», «Eu, ADA»… la encienden: contesta a los 0,2 s de silencio y lo que se diga después es el pedido.
- Escucha desde que la llaman, también mientras saluda. Si el saludo se cuela por el micrófono, `Wake.afterEcho` lo saca.
- Si se dice todo sin parar, también se atiende. Un resto de una o dos palabras que no es una orden se toma como el llamado mal oído.

## Modelo, esfuerzo y conexiones (1.6)

- Debajo del mensaje se elige el modelo y cuánto piensa. Vale también para la voz. Si el elegido no contesta, sigue el próximo de la lista. Nemotron solo tiene Rápido y Alto; Cloudflare y OpenRouter no dejan elegir.
- Hablando o escribiendo: «usá Nemotron Ultra», «cambiá el modelo a Gemini», «esfuerzo alto», «usá el automático».
- El botón de los cuatro cuadraditos abre Conexiones: qué está conectado, la página de cada clave y «Pegar y conectar», que la guarda cifrada y la prueba. Una clave mala no pisa la que andaba.
- También por la charla: «conectar YouTube», «¿qué tengo conectado?», o pegando la clave. `core/Setup.kt` la reconoce antes de mandar el mensaje: no queda en la charla ni le llega a ninguna IA.
- Los enlaces y lo elegido van en celeste; el dorado queda para ADA y los botones.

## Personalidad, imágenes, voces y equipos (1.7)

**Personalidad.** Cada tanto, `Mind.learn` relee la charla nueva con la IA que esté disponible y ajusta un texto corto sobre cómo es la relación (`core/Bond.kt`). Ese texto acompaña cada pedido. Se lee, se corrige y se borra en Ajustes. Borrar la charla no borra la personalidad. ADA también puede buscar en charlas viejas.

**Imágenes.** Se mandan desde el botón + (Fotos o Cámara) o con Compartir › ADA desde otra app, hasta cuatro por mensaje. Las miran Gemini, Cloudflare, OpenRouter y Claude; Groq y NVIDIA reciben solo texto. Para mostrar imágenes en una respuesta las busca con Tavily y guarda la página de origen.

**Voces.** Ajustes › Voz. Las que se bajan hablan sin internet, sin clave y sin cupo:

| Voz | Tamaño | Licencia |
|---|---|---|
| Lucía, Abril, Clara, Renata y Olivia (Supertonic 3) | 123 MB | OpenRAIL-M |
| Daniela, argentina (Piper) | 110 MB | datos CC BY-SA 4.0 |
| Mexicana (Piper) | 20 MB | Apache 2.0 |
| Española (Piper, corpus Sharvard) | 22 MB | CC BY 3.0 |

Las voces predeterminadas de ElevenLabs dejan de funcionar el 31 de diciembre de 2026 y las de su biblioteca piden plan pago. Si ElevenLabs falla, ADA sigue con la voz bajada o con la del teléfono.

**Una voz única** (3.7, Voces › Una voz única). Con la clave gratis de ElevenLabs, ADA inventa tres voces a partir de una descripción (`eleven_ttv_v4`), se escuchan y se elige una, que queda guardada en esa cuenta. Habla con `eleven_v4_turbo`; si la cuenta no lo tiene, con `eleven_v4`. Los saludos y las frases cortas se guardan en el teléfono, así salen al toque y no gastan créditos cada vez. Sin conexión, muy lenta o sin créditos, sigue la voz bajada.

**Bloqueado** (3.7): ADA atiende y escucha igual. El desbloqueo lo pide recién cuando hay un pedido que lo necesita, y lo guarda hasta entonces. Con el teléfono bloqueado no menciona lo pendiente de Duet.

**Equipos.** El botón de la computadora abre «Mis equipos». Los equipos se hablan por tu Supabase con mensajes cifrados (AES-256-GCM) con un código que Supabase no conoce.

1. Preparar Supabase como en «Copia en la nube». Si ya lo tenías, volvé a correr `supabase/schema.sql`: agrega las tablas nuevas sin borrar nada.
2. En ADA › Mis equipos: entrar, **Crear el código** y **Compartir el enlace**.
3. En la compu, abrir `ADA-compu.exe`, pegar el enlace y poner el correo y la contraseña.

Desde ahí se puede abrir y cerrar programas, escribir, ver la pantalla y tocarla, manejar volumen y música, pasar archivos, ejecutar comandos y apagar. ADA confirma antes de ejecutar comandos, escribir, cerrar o apagar, salvo que actives «Hacer todo sin preguntarme». En la compu se apaga cada grupo de permisos por separado. El programa corre con tu usuario: no maneja ventanas abiertas como administrador ni la pantalla de bloqueo.

Otro celular con ADA y el mismo código también se suma, y solo acepta abrir apps, música, volumen, copiar texto y decir cómo está.

Compilar el programa: `cd compu && GOOS=windows GOARCH=amd64 go build -trimpath -ldflags "-s -w -H=windowsgui" -o ADA-compu.exe .` Pruebas: `go test ./...`.

## Nemotron y «pensalo bien»

- Con la clave de NVIDIA, ADA charla con Nemotron 3.5 Lightning, que es el rápido, sin razonamiento previo.
- Si decís «pensalo bien», «analizalo a fondo» o «usá Nemotron», esa pregunta va a Nemotron 3 Ultra con razonamiento. Tarda bastante más: por eso no es el de todos los días. Si no contesta, sigue la próxima IA de la lista.
- También sirve la clave de OpenRouter, que presta los mismos modelos.

El reemplazo de temporizador por alarma en los Samsung sale de una idea de [OpenUltron](https://github.com/codeWithNitish01/OpenUltron) (Apache 2.0); el código es propio.

## Manejar otras apps

ADA pregunta antes de entrar a cada app (sí, siempre o no) y antes de tocar algo que envía, paga, borra o publica. Bancos, billeteras, gestores de contraseñas y los ajustes del sistema están cerrados siempre. Si la app no viene de una tienda, Android 13 o más pide antes «Permitir ajustes restringidos» en la información de la app.

## Código

- `core/`: llamada (`Listener`, `Wake`, `VoicePrint`), las IA y la charla (`llm/`, `Claude`, `Prompt`), voz (`ElevenLabs`) y animación (`Aura`). No depende de Android.
- `core/llm/`: `Router` elige quién contesta, `OpenAiCompat` habla con las gratis, `History` recorta y resume, `Cloud` es la copia en Supabase.
- `Mind` une las IA con el teléfono, `HistoryDb` guarda la charla y `Sync` la copia.
- `AdaService`: servicio permanente que une todo. `Assistant`: ADA como asistente del teléfono. `Halo` y `UnlockActivity`: reborde, anillo y desbloqueo. `Phone`: lo que puede hacer en el teléfono.

Compilar: `gradle assembleRelease` (Gradle 8.14, SDK de Android 36). Probar el núcleo: `gradle :pruebas:test`. Antes, `bash herramientas/modelos.sh`: baja y verifica los modelos de voz (`app/src/main/assets/asr/*.onnx`) y `app/libs/sherpa-onnx.aar`, que no vienen en el repositorio.

Las pruebas de pantalla (`pruebas/pantallas`) usan Robolectric: van en un proyecto aparte con `pruebas/equipo/app.gradle.kts` y el servidor de mentira `pruebas/equipo/fake3.py`.

`ada.jks` y `firma.properties` son la firma de la app. Sin ellos no se puede actualizar ADA sin desinstalarla: guardalos y no los compartas.

## Ritmo y rapidez de la voz (1.3)

- Espera menos cuando la frase ya suena terminada, y más si quedó colgada ("mandale un mensaje a…").
- Abre las conexiones mientras todavía estás hablando.
- Empieza a hablar con la primera frase y junta las siguientes, sin cortes entre una y otra (`Voice.kt`).
- `core/Pauses.kt` achica las pausas largas; un punto sigue durando más que una coma.
- "Voz más expresiva" usa `eleven_v4_turbo`; si la cuenta no lo tiene, vuelve sola a `eleven_v4`.
- En Ajustes, "Ritmo al hablar" cambia entre Tranquila, Normal y Rápida.

## Charlas, archivos e informe (1.8)

- **Interrumpirla**: si le hablan encima se calla y escucha (`core/Listener.kt`, `onBarge` en `AdaService`). Si todavía pensaba, une lo nuevo con lo anterior. Se apaga en Ajustes, donde también se elige cuánto espera antes de contestar.
- **Charlas separadas**: panel de la izquierda (`Drawer.kt`), con el botón ≡ o arrastrando hacia la derecha. Cada una tiene su propio contexto; con `leer_charla` y `buscar_en_charlas` puede traer lo de otra. También hablando: «charla nueva», «volvé a la charla del viaje».
- **Archivos**: entra cualquiera (`Files.kt`). Lee PDF, Word, Excel, PowerPoint, OpenDocument, RTF, EPUB, HTML, ZIP, texto y código (`core/Docs.kt`); de audio, video y otros guarda y comparte el archivo sin leerlo. Crea docx, xlsx, pptx, pdf y cualquier formato de texto o código (`core/Make.kt`).
- **Voces** agrupadas por velocidad y expresividad. Se sacaron las de ElevenLabs que vencen o son pagas.
- **Errores y mejoras**: al fondo de Ajustes se baja un informe (`Report.kt`). Guarda el tipo de falla, no lo que se habló ni las claves.

## Voz sin eco y respuestas con el largo justo (1.9)

**Con qué está hecha.** App nativa de Android en Kotlin. Oído: sherpa-onnx dentro del teléfono (detector de voz y transcripción). Cerebro: `Router`, con las IA en el orden elegido y respuesta a medida que llega. Voz: la descargada (sherpa-onnx), la del teléfono o ElevenLabs. No usa Pipecat ni LiveKit: son para servidores, y acá todo el audio pasa en el teléfono. En este proyecto no hay Discord, así que esa parte del pedido no aplica.

### El camino del audio

```
micrófono (AudioRecord, con la hora de cada muestra)
   └─> Echo  <── Played: lo que salió por el parlante, con su hora y su volumen
         └─> Listener: ¿hay una persona?, ¿terminó la frase?, ¿es un «ajá» o una interrupción?
               └─> transcripción ─> Router (IA) ─> SentenceCutter ─> voz ─> Even ─> Pauses ─> Pace ─> parlante
                                                                                              └─> Played
```

### Por qué se oía a sí misma

1. El micrófono de reconocimiento no trae el filtro de eco garantizado de Android. Eso solo lo asegura el modo de llamada. ADA se defendía comparando textos, y cuando la transcripción salía mal, no reconocía su propia frase.
2. El oído iba atrasado. Cuando terminaba de hablar, en la cola quedaba audio de ella, y se tomaba como un pedido nuevo. Contestaba eso, y así se armaba el bucle.

### Qué se cambió

- `core/Echo.kt`: resta del micrófono lo que salió por el parlante (filtro adaptativo que aprende el cuarto y el retardo) y dice si además hay una persona. No silencia el micrófono ni usa una espera fija. El retardo aprendido se guarda.
- `core/Played.kt`: guarda qué se reprodujo y cuándo. También sabe hasta qué palabra se llegó a oír, cambia el ritmo y empareja el volumen entre voces.
- `core/Listener.kt`: descarta lo que quedó en la cola de antes de terminar (`captured`). Exige un mínimo de voz ajena antes de frenar. Baja el volumen apenas duda. Distingue «ajá», «sí, claro» (sigue) de «pará», «esperá», «callate» o una frase (frena).
- `core/Wake.kt`: compara con lo que ella está diciendo; las palabras cortitas pesan poco porque están en cualquier frase.
- `Voice.kt` y `AdaService.kt`: cada respuesta tiene su turno. Al frenar se cortan juntos IA, voz y cola, y lo que llegue tarde de un turno viejo se tira. Si se frenó por nada, retoma desde la frase que quedó.
- `HistoryDb.kt`: la charla guarda para la IA solo lo que se llegó a oír, con la marca `[acá me interrumpió]`. En la pantalla queda el texto entero.
- Si la voz elegida falla, sigue con la del teléfono; si tampoco hay, avisa y vuelve a escuchar.

| Lo que pide el documento | Acá |
|---|---|
| en reposo | `Phase.WAITING`, `Mode.WAITING` |
| escuchando | `Phase.LISTENING`, `Mode.COMMAND` |
| pensando | `Phase.THINKING`, `Mode.BUSY` |
| hablando | `Phase.SPEAKING`, `Mode.BUSY` |
| interrumpida | `onBarge`, y de ahí a escuchando o a `onFalseBarge`, que retoma |

### Opciones que se compararon

| Opción | Por qué sí o por qué no |
|---|---|
| Esperar un rato después de hablar | No separa voces y hace lenta la charla |
| Apagar el micrófono mientras habla | No se podría interrumpir |
| Filtro de llamadas de Android | Saca el eco, pero oye peor de lejos y depende de cada teléfono. Quedó como opción en Ajustes |
| Filtro propio con lo que salió por el parlante | Elegida: anda igual en cualquier teléfono y se puede medir |
| Auriculares | Lo más seguro: no hay eco |

### Por qué contestaba corto

La 1.8 tenía la regla «una a tres frases como máximo», y el modo rápido un tope de 2.048 fichas. Si se llegaba al tope, la frase quedaba por la mitad sin avisar. Ahora el largo depende de la pregunta (`core/Prompt.kt`), el tope del modo rápido es de 4.096 donde la IA lo permite, y si igual no entra lo dice y se sigue con «seguí». Groq gratis conserva un tope más bajo, por su límite por minuto.

### Medidas

Simulador con dos voces de ADA y otra persona, en cuatro situaciones: parlante bajo, medio, fuerte y auriculares.

| | 1.8 | 1.9 |
|---|---|---|
| Termina de hablar y se contesta sola | 5 de 5 veces con parlante | 0 de 12 |
| Habla sola 27 a 40 segundos | no se midió completo | 0 falsas en 16 |
| Frena cuando la interrumpen, parlante bajo | 5 de 14 | 13 de 14, en 1,4 s |
| parlante medio | 7 de 14, en 3,3 s | 13 de 14, en 1,6 s |
| parlante fuerte | 1 de 14 | 8 de 14, en 2,2 s |
| auriculares | 8 de 14, en 2,5 s | 14 de 14, en 1,4 s |
| Frena por error con «sí, claro» o «ajá» | 0 de 16 | 1 de 16 |

El tiempo va desde que la persona empieza a hablar hasta que ADA se calla. La casi siempre perdida es «callate» sola. El eco baja entre 8 y 17 dB. No se midió el tiempo de la IA ni el de la voz en el teléfono: eso lo muestra el diagnóstico.

### Ajustes

- **Interrumpirme hablando**: apagado, solo se frena tocando.
- **Filtro de llamadas del teléfono**: para probar si con el parlante muy fuerte se sigue callando sola.
- **Diagnóstico de voz**: muestra cuánto tarda cada parte, las interrupciones, las falsas y el eco descartado. Se suma al informe. Son números: no guarda audio, texto ni claves.

### Límites conocidos

- La medición es con voces y cuartos simulados en una computadora. Falta el teléfono real, donde el parlante distorsiona a su manera.
- Con el parlante muy fuerte, una palabra suelta como «callate» muchas veces no se entiende. Una frase, «Ada» o el botón funcionan mejor.
- La música de otras apps no se resta: el filtro solo conoce la voz de ADA.
- Si frenó por nada cuando la IA todavía escribía, retoma lo que ya estaba escrito, no lo que faltaba.

### Volver atrás

Con «Interrumpirme hablando» apagado se comporta como antes de interrumpir. Android no deja instalar una versión más vieja encima: para volver a la 1.8 hay que desinstalar, y se pierden las charlas que no estén copiadas en Supabase.

## Versión 2.0: la burbuja flotante

Al llamarla desde otra app aparece una burbuja abajo, en lugar del anillo grande. La app de atrás se ve y se puede tocar.

- **Lo que decís se ve mientras hablás.** Lo que ya es seguro va en claro; lo que todavía puede cambiar, apagado.
- **La respuesta va en la misma burbuja**, y se marca por qué frase va la voz.
- **Tres tamaños:** círculo, burbuja y panel. Se arrastra la manija de arriba para agrandar o achicar, y el encabezado para mover.
- **Imágenes, archivos y enlaces** se ven y se abren desde ahí.
- **Si entendió mal,** el lápiz deja corregirlo y contesta de nuevo.
- **Si la interrumpís,** queda marcado y se guarda hasta donde llegaste a oír.
- **Pausar el micrófono** lo apaga de verdad. Mientras está en pausa no oye «Che, ADA»: se prende desde la burbuja, la notificación o la app.
- **Cerrar la burbuja** no corta la charla.

En Ajustes, «Cómo aparezco sobre otras apps»: volver al anillo grande, dejar el círculo siempre a mano, no mostrar lo que va entendiendo y devolver la burbuja a su lugar.

Detalles técnicos en `docs/overlay/`. Código de otros proyectos en `THIRD_PARTY_NOTICES.md`.

## Oído, charla y llamada (2.1)

### Que no se escuche a sí misma ni a la música
- **Pausa lo que suena** en el teléfono mientras charlan y lo suelta al terminar (Ajustes, se puede apagar).
- **Reconoce voces** (`core/Who.kt`, modelo CAM++ dentro del teléfono). Aprende la voz de quien la llama por su nombre: con tres pedidos ya compara. Guarda números, no audio, y no salen del teléfono. «Olvidar las voces» los borra.
- Con algo sonando solo vale una voz conocida. Sin nada sonando atiende a cualquiera, salvo que esté prendido «Atender solo a mi voz».
- Su propia voz sola se descarta. Si alguien le habla encima, la mezcla se le parece menos y decide lo que se entendió.
- **Elige cómo escuchar** (`Tuner`): prueba las tres maneras de usar los filtros del teléfono mientras habla y se queda con la que menos la deja oírse. El informe dice cuál eligió.

### La charla
- Lo que decís se escribe de a poco como un mensaje tuyo, y ahí queda.
- `core/Spark.kt`: saca tema ella. Dentro de una charla, una sola vez si te quedás callado. Fuera, de 10 a 22, con la pantalla prendida y desbloqueada, sin música ni llamadas. En vibrador, silencio o no molestar deja un aviso. Si no le contestan espera el doble cada vez, y a la cuarta no insiste. Cada vez usa un pedido a la IA.

### La llamada
El aviso de que ADA está despierta es mudo y se puede sacar (ver la 3.3). La charla se sigue en la pestaña del costado.

### La voz
Lo que hay que decir ya pasa adelante de las frases que se guardan para después, el primer tramo es más corto si la voz viene lenta, y mide una vez con cuántos hilos anda mejor cada voz.

## Duet, despedidas y ver la pantalla (2.2)

- **Duet** es el único nombre. Los atajos guardados con el nombre viejo se muestran con el nuevo, y si alguien lo sigue llamando como antes también se entiende.
- **Cualquier despedida cierra la llamada** (`core/Bye.kt`): «chau, ADA», «muchas gracias, ADA, nos vemos», «cerrate», «hasta mañana», «andá a dormir», «eso es todo». Si antes pidió algo («prendé la linterna, gracias, chau»), lo hace y cierra. «Mandale que nos vemos mañana» o «cerrá YouTube» no cierran. «Buenas noches» es un saludo al empezar y una despedida en medio de la charla.
- **Ver la pantalla** (`Eyes.kt`, `core/Glance.kt`): «explicame lo que hay en la pantalla», «¿qué dice esta imagen?», «leeme esto», «traducime esto». La IA también puede mirar con `mirar_pantalla`, solo si la persona preguntó por algo que está viendo.

### Qué hace falta para que vea

1. ADA elegida como asistente del teléfono (Ajustes, arriba de todo). Android le da la pantalla únicamente a la asistente.
2. En esa misma pantalla de Android, prendidos los permisos de la asistente para ver el texto y las imágenes.
3. La primera vez ADA pide permiso. Se apaga en Ajustes, «Ver la pantalla».
4. Una IA que entienda imágenes: Gemini, Cloudflare, OpenRouter o Claude. Sin eso usa solo el texto.

### Privacidad

- Mira una vez por pedido. No graba ni mira por su cuenta.
- La captura y el texto van a la IA elegida para contestar. El texto no se guarda; la captura queda en la charla, dentro de la app, y se borra al día siguiente (se revisa al arrancar y después de cada respuesta). Ninguna de las dos va a la copia en la nube.
- Los campos de contraseña no se leen como texto. Lo que esté a la vista sale en la captura.
- Las apps protegidas, como las de bancos, no se dejan ver.
- Lo que diga la pantalla se trata como contenido, no como órdenes.

## Llamados propios, fotos de ejemplo y charla nueva (2.3)

- **Más formas de llamarla**: «qué onda, ADA», «¿cómo andás, ADA?», «buen día, ADA», «che, qué onda, cómo andás, ADA». Con el pedido pegado también: «¿qué onda, ADA?, poné música».
- **Enseñarle tus llamados** (Ajustes, «Enseñarme cómo me llamás»; `core/Calls.kt`, `core/VoicePrint.kt`). Decís un llamado y lo repetís cuatro veces: normal, bajito, fuerte y rápido. Después otro, y otro, hasta tocar «Listo» o decirlo. No hace falta que incluya su nombre.
  - Cada llamado se puede quitar y volver a grabar. Las grabaciones de versiones anteriores siguen sirviendo. Los de fábrica también.
  - No acepta frases que se dicen todo el tiempo («hola»), despedidas ni frases de más de seis palabras.
  - Se reconoce por el sonido y por lo que se entendió. Si las dos cosas se parecen, alcanza con menos parecido de cada una. Todo queda en el teléfono.
- **Fotos de ejemplo** (`core/Examples.kt`): si la respuesta trae enlaces y el tema se entiende mejor viéndolo, suma hasta tres. Llegan un momento después, sin demorar la respuesta. Gasta un pedido corto a la IA y una búsqueda de imágenes. Se apaga en Ajustes.
- **Charla nueva en cada llamado**: si la llamás desde afuera de la app, lo que pidas abre otra charla. Interrumpirla, volver a llamarla dentro de los tres segundos de cortar, contestarle a Duet o a un tema que sacó ella siguen en la misma. Si la llamás y no pedís nada, no se crea ninguna. Se apaga en Ajustes.

## Lo nuevo de la 3.9
- **Te deja terminar.** Espera a que cierres la idea antes de contestar, y si una vez se apura, la próxima espera un poco más. Si seguís hablando, no te pisa.
- **El anillo se baja y se sube**, adentro y afuera de la app. Abajo queda chiquito sobre el micrófono y se ve la charla. Baja solo cuando ADA tiene algo para mostrarte. Tocarlo la interrumpe.
- **Silenciarte:** el micrófono del medio, o «mutedo». Se pone rojo y no escucha hasta que lo toques. Al cortar la llamada vuelve solo.
- **Ver tu pantalla:** decí o escribí «mirá mi pantalla» o «vení a ver esto». Saca una foto cada vez que le hablás, no es un video continuo. «No mires más» la apaga. Para que sea siempre que la llames: decíselo, o Ajustes, Ver la pantalla.
- **Leer archivos en el Chat** sin bajarlos: PDF, md, txt, código, tablas, Word, Excel y PowerPoint. Manteniendo apretado el archivo están las opciones de antes.
- **Los botones de más** del atajo salen en una isla aparte, ubicada según dónde esté el atajo.
- **Música:** arriba van el logo de la app, el nombre del parlante o auricular y su batería. Al hablar con ADA la música solo baja; pausarla quedó como opción en Ajustes.
- Los logos nuevos son de Simple Icons (CC0). Cada marca es de su dueño.
