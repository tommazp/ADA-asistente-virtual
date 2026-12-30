# Cambios

Lo más nuevo arriba. Lo que cambia en los datos guardados está en [docs/quality/MIGRATIONS.md](docs/quality/MIGRATIONS.md). De la 1.0 a la 2.5 no quedó lista.

## 7.2 · 30/12/2026
El pedido se escribió mirando la 3.9 y proponía llamarla 3.9.1. Se hizo sobre lo último instalado, la 7.1, así que lleva el número que sigue. Vale para los dos modos: Clásica y En vivo.
- **Arregló** que hubiera que hablarle varias veces para interrumpirla. Después de callarse por nada, ADA pedía tres veces más voz para volver a creerle a la persona, y las palabras cortas no llegaban a contar. Ahora esa exigencia sube menos, se va con el tiempo y se junta con otras pistas. En vivo, además, deja de sonar en el momento y no cuando Google avisa.
- **Arregló** que cortara las frases por la mitad. Había un tope fijo de espera. Ahora mira cómo termina lo dicho: alrededor de 1,2 s si parece completo y de 2 a 2,5 s si falta algo («y…», «porque…», una lista).
- **Arregló** que la llamada se cerrara sola. Termina solo al despedirse, agradecer, decir «cortá» o «dejá de escuchar», o tocar cortar. En silencio, En vivo suelta la conexión y la retoma cuando se vuelve a hablar.
- **Arregló** que la música quedara baja mientras ADA escuchaba o pensaba. El permiso se pide cuando su voz empieza a sonar y se devuelve al terminar, al callarla, si la voz falla o si la respuesta se demora.
- **Cambió** las acciones: lo que se ve o se oye solo se hace sin voz ni pitido, y queda escrito en la charla. Habla si algo falló, si falta algo, si la respuesta es el dato o si equivocarse importa (alarmas, recordatorios, mensajes). «Contar lo que hago» sigue estando.
- **Agregó** «Cómo te llamo» en Ajustes. «Siempre atenta» es lo de siempre. Con «Sin micrófono hasta que te llame», fuera de la llamada el micrófono está cerrado de verdad y no hay puntito verde, pero «Che, ADA» no funciona.
- **Cambió** «pará»: la calla y la llamada sigue. Antes, En vivo, cortaba. «Dejá de escuchar» y «no me escuches más» ahora cortan; para silenciar el micrófono, «muteame».
- **Cambió** qué pasa si otra app graba o entra una llamada de teléfono: ADA se calla, suelta el micrófono y sigue la misma charla después.

## 7.1 · 30/12/2026
- **Cambió** «Lo que aprendí», en el perfil: las filas van sin tarjeta de fondo, separadas por una línea fina, y cada ícono lleva su cuadrado gris. El degradé del rango sigue más abajo y se pierde detrás de las primeras filas.

## 7.0 · 30/12/2026
- **Nuevo: Planes.** Un objetivo con varios pasos: preparar un proyecto, repartir la semana, investigar con informe, ordenar los pendientes u otro que se le pida. Hace lo seguro y frena donde hace falta un sí. El sí vale solo para esos datos exactos. Si la app se cierra en el medio, no repite nada que pueda haberse hecho.
- **Nuevo: cuánto hace sola**, en cinco niveles. Arranca en «Preparar»: junta y arma, y pregunta antes de guardar. Mandar, borrar y compartir piden el sí en todos los niveles. Lo que pueda cobrar no entra en un plan.
- **Nuevo: Buscar en todo**, sin internet: charlas, recuerdos, notas, listas, tareas, archivos, reuniones y actividad. Dice de dónde salió cada cosa y abre el original.
- **Nuevo: Reuniones.** De una grabación o un texto saca resumen, decisiones y tareas. El audio no se copia ni sale del teléfono. Lo que no se dijo queda como «sin responsable» o «sin fecha».
- **Nuevo: Comparar productos**, con la fuente y la firmeza de cada dato. No compra ni reserva. Sin la clave gratis de Tavily no hay precios.
- **Nuevo: lo copiado.** Resumir, traducir, guardar o revisar un enlace. Nunca lo lee sola y no lo guarda.
- **Nuevo: Traducir**, también desde compartir. Pide permiso antes de mandar un texto a la IA.
- **Nuevo: Perfiles** con horario, avisos y límites propios. Un perfil solo puede restar permisos.
- **Nuevo: Actividad**, el registro de lo que hizo, con filtros, corregir y borrar. Se guarda 30 días, y se puede cambiar.
- **Nuevo: Revisar qué anda mal**, con lo que midió, qué tan segura está y el arreglo si lo hay.
- **Nuevo** para quien programa: `scripts/dev`, para probar en un teléfono conectado una ADA aparte, sin tocar la de siempre.
- Ningún permiso de Android nuevo, ningún servicio nuevo y ninguna biblioteca nueva.

## 6.1 · 30/12/2026
- **Cambió:** la respuesta en dos partes con el logo de voz sale solo cuando ADA contesta hablando. Lo escrito va entero, en un solo texto. Las respuestas de antes de esta versión también van enteras, porque no había quedado anotado cómo se dijeron.
- **Cambió** la tarjeta del rango: sigue por detrás de «Lo que aprendí», el degradé al negro es más largo y abajo no tiene esquinas.
- **Arreglado:** entre Mi día, Hábitos y Números el título sube de verdad. Antes subía tapado por las solapas y no se veía.

## 6.0 · 30/12/2026
- **Cambió** la textura de los botones de color, la sección elegida abajo y los selectores: el color fuerte arriba al medio, los costados claros, una luz abajo y un borde fino. La forma es la de siempre. Al tocarlos, la luz los recorre.
- **Cambió** el micrófono de la llamada, adentro y afuera de la app: usa la misma textura, y en rojo cuando está silenciado.
- **Nuevo:** la letra y los íconos de esos botones van en blanco si el color es oscuro, y oscuros si es claro.
- **Nuevo:** colores planos: Azul, Turquesa, Verde, Naranja, Rojo, Fucsia, Blanco, Azul noche, Bordó y Verde bosque. En Ajustes van separados en Planos y Degradados.
- **Cambió** cuánto cuesta subir de rango: el puntaje va hasta 10.000 y se suma la experiencia (días hablados y pedidos). Antes, un mes de uso fuerte llegaba al nivel 76 de 100; ahora, cerca del 22. **El rango se vuelve a calcular y baja.** Las medallas ganadas no se pierden.
- **Cambió** la tarjeta del rango: abajo se va perdiendo en el fondo.
- **Cambió:** las flores de los rangos giran despacio, cada corona para su lado, con el logo quieto. Con las animaciones del teléfono apagadas quedan quietas.
- **Nuevo:** 17 medallas más, 41 en total, con un grupo «Cómo mejoré».

## 5.9 · 30/12/2026
- **Cambió** el logo del chat: los colores fluyen por adentro sin que se mueva la forma. Quieta va lento; escuchando, hablando y pensando, más rápido. Con las animaciones del teléfono apagadas queda quieto.
- **Seis colores nuevos** que van de un fondo muy oscuro a un tono vivo y uno casi blanco: Vino y hielo, Noche y brasa, Ciruela y durazno, Bosque y lima, Petróleo y rosa, Grafito y plata. El fondo se nota en tus mensajes y en las tarjetas con luces.
- **Cambió:** «Rosa y violeta» y «Violeta» ya no se ofrecen porque se parecían mucho al de ADA. Si tenías uno puesto, sigue.
- **Cambió** la tarjeta del rango: la flor es mucho más grande, se sale por el costado derecho y queda detrás del texto y la barra.

## 5.8 · 29/12/2026
- **Respuestas que se tocan.** Según lo que contesta, adentro del mismo globo: tabla para comparar, pasos y listas para tildar (se acuerda de lo tildado), temporizador en cada paso que tiene minutos, ingredientes a la lista del súper sin los que ya tenés, a favor y en contra, ficha de datos, barras de porcentajes, cronología, código con botón de copiar y colores con su muestra.
- **Fechas y teléfonos.** Si la respuesta trae una fecha completa que todavía no pasó, se abre el calendario con todo puesto y lo guardás vos. Un teléfono abre el marcador, no llama solo.
- **Clima con pronóstico** dibujado en la respuesta, también el de otra ciudad. Sale de Open-Meteo, como el que ya estaba, y no gasta cupo de ninguna IA. Si no encuentra la ciudad, contesta la IA y no se dibuja nada.
- **Respuestas largas escritas:** los pasos en fila con sus tildes, el esqueleto adentro del globo y después el texto de a poco. Las cortas y las habladas siguen igual.
- **Cambió:** las listas numeradas de dos pasos o más se ven como pasos para tildar. Las tablas, que antes la IA tenía prohibidas, ahora se dibujan; en voz alta y en la ventana flotante se leen como lista.

## 5.7 · 29/12/2026
- **Pensar.** Botón al lado del modelo: contesta el modelo gratis más capaz y más desarrollado. Al sacarlo vuelve el automático y rápido. Vale para lo que se escribe; hablando sigue rápido. No usa un modelo pago salvo que ya estuviera elegido.
- **Tokens de hoy** debajo de cada modelo, con porcentaje y barra donde el servicio publica un tope (Groq, Cloudflare, OpenRouter) o donde ya se llegó una vez al límite (Gemini). Donde no hay tope publicado va solo la cuenta. También la voz: Gemini en vivo y créditos de ElevenLabs.
- **20 rangos de 5 niveles**, de Arcilla a Aurora, cada uno con su color y su flor. **Cambió:** la barra es recta y el rango va a la izquierda con su dibujo a la derecha. Tocándolo se ven todos.
- **Las medallas y los rangos avisan adentro de la app** con una pastilla que cae de arriba. Se toca para verlos o se desliza para sacarla.
- **Atajo:** avisa al conectar y desconectar auriculares y otros equipos (se apaga en Ajustes), muestra la cuenta del temporizador que se le pide a ADA, y a la mañana y a la tarde, lo que queda para hoy.
- **Cambió** el menú de música del atajo: más largo y bajo, con los botones a la derecha del tema.
- Arreglado: el panel de abajo del atajo sobresalía hacia el costado. Ahora termina en la misma línea.
- Mientras se dicta, una luz se mueve adentro del mensaje.
- **Cambió:** al lado del mensaje se ve solo el nombre del modelo; el esfuerzo está al tocarlo.

## 5.6 · 29/12/2026
- **Niveles.** Hay 20 y salen de cosas comprobables: lo que sabe de vos, cuántas palabras te entiende, cuántas veces usó un recuerdo sin que se lo repitas, cuánto la corregís y cuántas funciones usaste. Cada una muestra su cifra y, si se puede, la de antes.
- **24 medallas** por lo aprendido, la constancia, las funciones descubiertas y los hábitos. Cuentan lo que ya hicieron antes de esta versión.
- **Ponerla a prueba:** muestra hasta ocho cosas que cree saber y las confirmás, corregís o borrás. Lo que no va más se cambia en el momento.
- **Cambió:** la inicial de arriba a la derecha abre el nivel, las medallas y los accesos. Ajustes está ahí, abajo de todo, y sigue en el menú lateral.
- Se puede pedir: «¿en qué nivel estás?», «mostrame las medallas», «ponete a prueba».
- Las cuentas se hacen en el teléfono, sin IA. Se guardan números y fechas, no lo que hablaron, y van en la copia en archivo.

## 5.5 · 29/12/2026
- **Cambió** el dibujo de carga del chat: antes era un cuadro grande; ahora es un renglón, con el dibujo chico y la frase a la derecha. En la charla de voz queda igual.
- **Recorrido después de cada actualización.** Al abrirla por primera vez pasa por el chat, la inteligencia, las canciones, la escucha, la voz, Mi día, Hábitos, Todo a mano, Ajustes y permisos, y al final dice qué anda y qué no. No manda, no llama y no borra nada; le hace una sola consulta corta a la IA gratis. Se salta con la cruz y se repite con «hacé el recorrido».
- **Cambió** el logo de arriba: lleva el degradé de los botones, iluminado solo a la izquierda, y ya no se mueve.
- Arreglado: **el micrófono del mensaje**. No andaba si estaba apagada o con una charla en vivo abierta, y podía ignorar una voz baja sin avisar. Ahora escribe a medida que hablás, aguanta las pausas y, si algo falla, dice qué.
- Arreglado: **la pestaña trabada arriba**. Quedaba debajo de la barra de Android y casi no se podía agarrar. Al actualizar, si está arriba, pasa sola a tres cuartos del lado derecho. También se puede pedir: «poné el atajo a tres cuartos del lado derecho».
- Arreglado: al tocarlo, el logo se volvía plano antes de abrir «Todo a mano».
- **«Mostrame las animaciones de carga»** las muestra todas juntas.

## 5.4 · 29/12/2026
- **Las canciones van con tapa y botón.** Si te recomienda o te habla de una, abajo aparece su tarjeta: Escuchar (abre YouTube Music), Guardar y Contame. Lo arma la app, con cualquier IA.
- **Solo las que existen.** Antes de recomendar de un artista, busca sus canciones en el catálogo de Deezer y se las pasa a la IA. Si igual nombra una inventada, esa no lleva tarjeta.
- **Ajustes por categorías:** ocho grupos con título, cada uno en su tarjeta y con un dibujo por opción. No se sacó ninguna. **Cambió** el orden.
- **Avisos al actualizar:** cuánto falta, cuándo tocar para instalar, si algo falló y, ya instalada, qué trae. El último abre la lista de novedades, que también está en Ajustes.
- Arreglado: los botones «Contame más» y «Más corto» quedaban tapados por el cuadro del mensaje.
- Arreglado: Deezer dejó de aceptar la búsqueda por artista exacto. Ahora se busca de otra forma.

## 5.3 · 29/12/2026
- **Mientras trabaja, un dibujo animado muestra qué está haciendo.** Hay veinte: pensando, buscando, leyendo, planificando, viendo precios, calculando, buscando el lugar, escribiendo, enviando y los demás. Va en el lugar de la respuesta y se va cuando llega el texto.
- **Solo si tarda** más de 0,65 segundos. Cambia cuando pasa de una cosa a otra.
- En la llamada aparece chico, abajo, cuando hace algo concreto. **Cambió:** ya no se repite «Pensando…» arriba del cuadro del mensaje.

## 5.2 · 29/12/2026
- **Pedís una dirección y ves el mapa en el chat.** Mapa de Google con la marca, y encima la ficha con el nombre, la calle y una foto si el buscador da una de ese lugar. Se toca para abrir Google Maps y se agranda con el botón de la esquina. **Cambió:** antes se abría la app de mapas; ahora solo si pedís cómo llegar o que la abra.
- **La dirección se averigua antes de contestar**, con el buscador de lugares del teléfono y, si no lo conoce, con páginas. Si no se confirma, lo dice.
- **Los enlaces que la IA inventa no llegan.** Se cambian por el que corresponde o por una búsqueda, o queda solo el nombre.
- **Lo que cambia se busca siempre**: precios, noticias, resultados, horarios, requisitos. Así la respuesta trae sus fuentes. Sin clave de Tavily, o cuando se acaban las del mes, busca solo en Wikipedia.
- **Las respuestas largas van en dos partes**: la frase que contesta y, abajo de una línea, el detalle, que se guarda con la flecha.
- **Botón para volver a lo último** cuando subís a leer.

## 5.1 · 29/12/2026
- **Los enlaces muestran su nombre, no la dirección.** Van dentro de la frase, con el ícono de la app o la web a la izquierda, y al tocarlos se abre el destino. Si un enlace dice una web y lleva a otra, se ve a cuál lleva.
- **Vista previa de los enlaces**, con la imagen y el título de la página, hasta tres por mensaje.
- **Las fuentes van debajo del globo**, con los íconos en escalera. Al tocarlas sube una hoja con todas. Siguen ahí cuando volvés a abrir la charla.
- **Deslizá un mensaje hacia la izquierda para contestarle**, tuyo o de ADA. ADA recibe ese mensaje junto con el nuevo, también en medio de una charla en vivo.
- **Los archivos que te hace se abren dentro de la app** (.md, .txt, .pdf, .docx, .csv y otros) y se bajan con el botón de al lado. **Cambió:** antes se copiaban solos en Descargas; ahora solo si lo tocás o se lo pedís.
- **El chat entra corriéndose de costado y nada más.** Las otras secciones siguen igual.
- **El atajo se acomoda solo en la mitad y en los cuartos de cada borde**, con una vibración corta.
- Una dirección que ADA escribió por su cuenta no se consulta para armar la vista previa: ahí va solo el nombre y el ícono.

## Sin versión: preparación para publicar (fase 7)
- La app no cambia respecto de la 5.0: no hay nada para instalar.
- El instalador es reproducible: el mismo commit da el mismo archivo, byte por byte.
- Hay una forma probada de volver a la versión anterior sin perder datos.

## 5.0 · 29/12/2026
- **Le podés pedir algo en la misma frase que la llamás.** «Che, ADA, poneme esta canción»: va directo al pedido, de corrido o tomando aire después del nombre. Saluda solo si la llamás y te quedás callado casi un segundo.
- **Con «Charla en vivo» prendida, atiende con la voz de Gemini desde el saludo.** Cuando se acaba el uso gratis pasa entera a las voces del teléfono, y vuelve a probar más tarde. Siguen con la voz del teléfono: las preguntas de permiso y, con el teléfono bloqueado, todo menos los saludos ya grabados.
- **La música baja solo mientras habla ella.** Al llamarla y mientras hablás vos sigue igual. Con «Pausar la música mientras charlamos» prendido, se pausa como antes. Con música fuerte por el parlante te puede entender peor.
- **Suelta el micrófono cuando lo usa otra app.** Un audio de WhatsApp, una llamada, otro asistente, una grabación de pantalla con sonido: si estaban hablando se calla, y vuelve a escuchar sola cuando terminan. Mientras tanto no responde al llamado.

## 4.9 · 29/12/2026
- **La copia en un archivo guarda el largo de las respuestas.** Antes se perdía al recuperarla.
- **Recuperar una copia no contradice lo que ya le pediste.** Si acá le pediste humor y la copia decía «sin chistes», queda lo de acá.
- **Cambiar de idea reemplaza también lo que anotó sola.** «Prefiere respuestas cortas» ya no queda al lado de «contestame con más detalle».
- **Lo que le hiciste olvidar no vuelve al entrar de nuevo a la nube.** Guarda solo una marca que no se puede leer. Si se lo contás otra vez, lo recuerda.
- **Sin internet, si le decís cómo hablarte, te lo confirma.** Antes lo guardaba, pero contestaba que no tenía conexión.
- **Si la voz del teléfono no arranca, no se queda callada seis segundos en cada frase.**

## 4.8 · 29/12/2026
- **Le decís cómo hablarte y lo hace desde esa misma respuesta.** «Hablame más corto», «sin chistes», «tratame de usted», «no me digas más campeón», «quiero que me digas Tomás». Se deshace igual: «hablame normal», «tratame de vos», «ya podés decirme campeón».
- **El largo que le pidas hablando mueve el de Ajustes.** El resto queda en «Lo que sé de vos», donde lo podés borrar.
- **Si es solo por ahora, no lo guarda.** «Esta vez contestame más corto» no cambia nada para después.
- **Corto ya no quiere decir a medias.** Si pedís una explicación, la da entera aunque tengas elegidas las respuestas cortas.
- **Suena menos a contestador.** Se sacan el «¡claro!», el «buena pregunta» y el «¿en qué más te ayudo?» cuando sobran. En la charla en vivo se lo pide a la voz, pero ahí no se puede sacar.
- **No fuerza el acento ni los modismos.**

## 4.7 · 28/12/2026
- **Encuentra lo que sabe aunque se lo preguntes de otra forma.** «¿Cómo venía lo de la iluminación?» trae lo que le contaste de las luces. También al buscar en charlas viejas.
- **Sabe desde cuándo sabe cada cosa y qué decía antes.** Lo ves al tocar un recuerdo en «Lo que sé de vos».
- **Lo que vale por unos días se va solo.** «Mañana rindo álgebra» deja de contar cuando pasó.
- **Aprende solo lo que vos dijiste.** No toma como cierto una suposición, una pregunta, un chiste, un texto ajeno ni cómo te sentías ese día. Tampoco guarda claves ni números de tarjeta.
- **Lo que olvidás no vuelve.** Se borra con su historia y también de lo que ella anotó sobre vos. La charla donde lo contaste sigue estando; si querés, borrala aparte.

## 4.6 · 28/12/2026
- **No hace nada dos veces si algo se corta.** Si un correo, un cambio en una app conectada o un pedido a la compu salió y no llegó la confirmación, te dice que te fijes en vez de mandarlo de nuevo. Si ya hizo algo y se cortó la respuesta, te lo avisa.
- **En la charla en vivo tampoco**, aunque la interrumpas mientras lo está haciendo.
- **Lo largo va a una IA donde entra.** Si pedís algo completo, paso a paso o un documento, usa una gratis con lugar para contestarlo entero. Si elegiste una a mano, usa esa.

## 4.5 · 28/12/2026
- **No pierde el hilo después de una respuesta larga.** «Explicame eso más despacio» sirve aunque lo anterior haya sido larguísimo, también si la escribiste y después la llamás.
- **Al resumir una charla larga no toca lo último que se dijeron** y anota qué te recomendó.
- **Encuentra mejor lo que hablaron antes**, aunque lo digas con otra forma de la palabra: «recomendaste» y «te recomiendo».

## 4.4 · 28/12/2026
- **En la charla en vivo tampoco dice «listo» si no lo hizo.** Se corta, lo hace, o te dice que no pudo.
- **No repite lo que ya estaba hecho.** Si le pedís dos veces lo mismo y contesta que ya estaba, vale.

## 4.3 · 28/12/2026
- **Si le escribís, te contesta para leer.** Pasos y opciones van uno por renglón, y si pedís algo completo lo da entero. Hablando sigue igual que antes.
- **No dice «listo» si no lo hizo.** Cuando le pedís algo y contesta que está hecho sin que el teléfono lo confirme, lo hace en ese momento o te dice que no pudo.

## 4.2 · 28/12/2026
- **Te oye más cuando la llamás.** Reconoce «Che, ADA» también cuando el oído lo escribe mal: «C. Ada», «Chef ada», «Hola, haga».
- **Entiende un poco mejor con ruido.** Antes de transcribir saca los graves, donde está el ventilador y la calle, y no tarda más.

## 4.1 · 28/12/2026
- **Entiende mejor las órdenes.** «Apagá la linterna», que le salía «Apagar la linterna», o «Cerrá YouTube», que le salía «Será YouTube», se arreglan en el momento. Solo toca el verbo con el que empieza una orden.
- **Reconoce mejor WhatsApp, bluetooth y pan rallado**, que solía escribir de cualquier manera.
- **Lo que aprende en el test de transcripción ya no puede cambiar un número ni un «no».** Vale también para lo aprendido antes.

## 4.0 · 28/12/2026
- **Olvidar borra solo eso.** Antes, pedirle que olvidara «Ana» también borraba «mañana». Ahora mira palabras enteras, dice qué borró y, si hay más de uno que podría ser, pregunta.
- **Entiende el «no» y los cambios.** «Ya no me gusta el mate» o «me mudé a Córdoba» reemplazan lo viejo en vez de perderse. Recuerda hasta 400 datos (eran 80) y usa los que vienen al caso.
- **Nunca gasta plata sola.** Claude contesta solo si la elegís. Si es la única con clave, te avisa.
- **Groq ya no pierde el hilo.** Contestaba sin ver nada de la charla; ahora le llega, porque recibe instrucciones más cortas y solo las herramientas que hacen falta. Si le falta una, la pide.
- **No hace dos veces lo mismo.** Mandar, guardar, crear o poner una alarma con los mismos datos pasa una sola vez por pedido.

## 3.9 · 28/12/2026
- **Te deja terminar.** Espera a que cierres la idea antes de contestar, y si una vez se apura, la próxima espera un poco más. Si seguís hablando, no te pisa.
- **El anillo se baja y se sube**, adentro y afuera de la app. Abajo queda chiquito sobre el micrófono y se ve la charla. Baja solo cuando ADA tiene algo para mostrarte. Tocarlo la interrumpe.
- **Silenciarte:** el micrófono del medio, o «mutedo». Se pone rojo y no escucha hasta que lo toques. Al cortar la llamada vuelve solo.
- **Ver tu pantalla:** decí o escribí «mirá mi pantalla» o «vení a ver esto». Saca una foto cada vez que le hablás, no es un video continuo. «No mires más» la apaga. Para que sea siempre que la llames: decíselo, o Ajustes, Ver la pantalla.
- **Leer archivos en el Chat** sin bajarlos: PDF, md, txt, código, tablas, Word, Excel y PowerPoint. Manteniendo apretado el archivo están las opciones de antes.
- **Los botones de más** del atajo salen en una isla aparte, ubicada según dónde esté el atajo.
- **Música:** arriba van el logo de la app, el nombre del parlante o auricular y su batería. Al hablar con ADA la música solo baja; pausarla quedó como opción en Ajustes.
- Los logos nuevos son de Simple Icons (CC0). Cada marca es de su dueño.

## 3.8 · 27/12/2026
- Charla en vivo con Gemini, la barra de abajo que se dobla y el contenido que sube escalonado. Detalle en [LEEME.md](LEEME.md).

## 3.7 · 27/12/2026
- Una voz única creada con ElevenLabs y atender con el teléfono bloqueado. Detalle en [LEEME.md](LEEME.md).

## 3.6 · 27/12/2026
- El reproductor de música nuevo.

## 3.5 · 27/12/2026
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

## 3.4.1 · 27/12/2026
- **Botones de la llamada nuevos**, dentro y fuera de la app: teclado a la izquierda, micrófono liso al centro con un aro que late con la voz, y la equis a la derecha. El micrófono se apaga un poco mientras ADA piensa.

## 3.4 · 27/12/2026
- **Hablar fuera de la app.** La pestaña de la izquierda se hunde en el borde. Abajo aparecen Chat, el micrófono y Colgar, y arriba de ellos un globo oscuro con letras blancas: primero lo que vas diciendo, después lo que contesta ADA. Al terminar, la pestaña vuelve. Si la respuesta trae imágenes o enlaces, queda abierta para mirarlos.
- **Ya no queda la luz prendida** al entrar a la app después de cortar afuera.
- **Habla de corrido.** Mide cuánto tarda este teléfono en armar la voz y con eso decide el largo de cada tramo y cuánto esperar antes de arrancar. Las listas van seguidas. En un teléfono lento puede tardar un poco más en empezar, a cambio de no frenarse en el medio.
- **Sin «A ver».** Contesta directo. Solo si una búsqueda o la respuesta tardan de verdad dice algo como «Esperame un chiquito» o «Bancame un toque», una sola vez.
- **Corta cuando te despedís**, también con «no, no, chau, chau», «me las tomo», «nos re vimos» o un chau que el oído escribió mal. Si ella misma te contesta despidiéndose, también corta.
- **Reconoce mejor los llamados que le enseñaste**, si varias de tus grabaciones coinciden.
- **La pestaña queda puesta** al apagar y prender la pantalla, y cada pocos segundos revisa que siga ahí.
- **Micrófono con la pantalla apagada.** Si Android u otra app lo silencian, lo vuelve a pedir y lo anota en el informe.

## 3.3.1 · 27/12/2026
- La pestaña del costado es solo negra, sin el borde claro.
- **La pestaña vuelve sola** al desbloquear y al reiniciar (`Dormida.kt`). Tras un reinicio, si ADA no es la asistente del teléfono, espera al desbloqueo y recién ahí abre el micrófono. Pide «Aparecer encima».
- **Apagar ADA** está en el menú de la pestaña, y ya no en el aviso.
- **Actualizaciones chicas** (`Nueva.kt`, `core/Mini.kt`): un archivo `.adamini` de unos 2 MB trae solo lo que cambió. Se toca en Mis archivos (desde la 3.5.1), se le comparte a ADA o se elige en Ajustes › Actualizarme. Si algo falla, un cartel dice qué pasó y qué hacer. ADA rearma el instalador con el que ya tiene, comprueba que quede idéntico y Android pregunta antes de instalar.
  - Sirve de una versión justa a otra, y de la misma variante. Si cambian los modelos de voz, el archivo pesa más.
  - Se arma con `AAPT2=… python3 -I herramientas/mini.py viejo.apk nuevo.apk salida.adamini`. Hace falta el instalador viejo tal cual se entregó: guardalo.

## 3.3 · 27/12/2026
- **La pestaña del costado** (`Isla.kt`) reemplaza a la isla de la cámara, que se chocaba con las pastillas de Android. Va pegada al borde izquierdo, a un cuarto de la pantalla desde arriba. Cerrada muestra todo parado: el ícono arriba y las barritas, los minutos o la batería abajo.
  - Al tocarla se abre en columna: lo que está pasando con sus botones, cuatro atajos (los mismos que se eligen para el widget) y un minimenú con Hablar, Concentrarme, Linterna, Abrir ADA y Ocultar (deja una barrita gris). En una charla, los atajos salen con el botón de la grilla.
  - Deslizar hacia la izquierda la guarda, y arrastrarla cerrada la sube o la baja. Ahora viene siempre a mano; se cambia en Ajustes › La pestaña del costado.
  - Con el teléfono acostado también va a la izquierda: abierta se reparte en columnas y se corre de la cámara, esté de un lado o del otro.
  - No sale con el teléfono bloqueado. Dentro de la app solo aparece para avisos, la carga y la charla fuera de la pantalla de Chat.
- **El aviso de que ADA escucha** es uno solo, mudo y mínimo; ya no se hace pasar por llamada. Android obliga a ponerlo y solo deja que lo saque la persona: con «Sacar este aviso» en el mismo aviso, o en Ajustes › Para escucharte siempre. Si se desliza, no vuelve hasta que ADA arranque de nuevo. El punto verde del micrófono es de Android y no se puede sacar.
- **La lluvia que se muestra es la que falta**: antes era la de todo el día, y podía decir «Despejado» con 96% de lluvia ya pasada.

## 3.2
- **Todo a mano sale del logo** (`Iris` y `Turn.orb`, en `Paso.kt`): el botón se agranda como un rectángulo de bordes redondeados que se va poniendo negro. El contenido aparece recién cuando tapó toda la pantalla. Al salir, el contenido sube y se desvanece, y después el rectángulo se achica hasta volver a ser el botón. Los otros botones de la barra corren la pantalla hacia la derecha.
- **La llamada en la charla** (`Llamada.kt`): el cuadro de mensaje se achica hasta ser el botón de teclado, el micrófono pasa al centro y aparece la X. Un anillo de puntos se mueve con la voz y las palabras se encienden una por una. Cuando ADA contesta, vuelve la conversación.
- **La luz llega hasta la mitad** (`core/Aura.kt`, `Halo.kt`): sube desde abajo y deja libre la parte de arriba, donde está la isla. Fuera de la app, sin isla ni burbuja, el anillo de puntos y el texto van en la mitad de abajo.
- **Fotos de verdad** (`Fotos.kt`): una por mes en Números, una por cada cielo en Mi día, en el cuadro del clima y en su widget, y una en Respirar. Son de Unsplash; de quién es cada una está en `assets/licencias/Fotos.txt`. Siguen siendo dibujos los íconos, los gráficos, el logo y el pixel art.
- **Pasar rápido de una sección a otra**: si se toca otro botón antes de que termine la animación, la siguiente sale enseguida y dura menos de la mitad.
- **El cartel de Mi día se mueve**: detrás del texto hay una foto del cielo que toca según el pronóstico, con un movimiento lento de cámara. El pronóstico guardado ya está al abrir, así que no se rearma a mitad de la animación. Las luces también se mueven en Hábitos y Números.
- **Símbolos en la charla** (`core/Signs.kt`): «96 por ciento» se ve 96%, «23 grados», 23°, y «2 más 2 es 4», 2 + 2 = 4. También plata y medidas. La voz sigue leyendo las palabras.

## 3.1
- **Reconocer canciones**, hablando o escribiendo: «¿qué canción es esta?», «te tarareo una canción», o una parte de la letra. Escucha 10 segundos (12 si tarareás). Muestra hasta cuatro opciones con botones para escuchar en YouTube Music, guardar en la lista «Canciones» de ADA y saber más. Después se puede seguir con «ponela», «guardá la segunda» o «contame de la primera».
  - `core/Tune.kt` reconoce y ordena, `Cancion.kt` graba y dibuja las tarjetas, `AdaService.tune` presta el micrófono.
  - Lo que está sonando lo reconoce AudD. Sin clave usa el acceso de prueba que documentan, unas 10 veces por día. Los tarareos los escucha Gemini y pueden fallar; con ACRCloud (prueba de 14 días y después pago) compara la melodía.
  - Las canciones se comprueban en Deezer, que también da la tapa y cuán escuchadas son, y la letra en LRCLIB. Ninguna de las dos lleva clave.
  - El audio sale del teléfono solo cuando lo pedís y después de decir que sí la primera vez. No se guarda.
  - Se miró Audile (GPL-3.0) para conocer los servicios. No se copió código, ni se usa su acceso no oficial a Shazam.
- **Widgets que se pasan con el dedo**, para arriba y para abajo: Carrusel, Reloj y calendario, y las frases de Atajos. De costado no se puede: Android reserva ese gesto para cambiar de página. Necesita Android 12 o más nuevo; en los anteriores siguen pasando solos.

## 3.0
- **Cambiar de sección** (`Paso.kt`): la página se desliza para el lado del botón que tocaste y recién después lo de adentro aparece de abajo hacia arriba. Vale para la barra de abajo, para Mi día, Hábitos y Números, para Semana, Mes y Año, y para pasar de un mes a otro. Con «quitar animaciones» del teléfono, cambia de una.
- **La barra de abajo** (`Barra.kt`): la sección elegida se estira, dice su nombre y se ilumina con el color de la app; de las demás se ve solo el ícono; al cambiar, la luz pasa de una a otra.
- **El saludo cambia solo** (`core/Hellos.kt`): más de cien frases según la hora, el día y las fechas de acá, y también según tus hábitos, tu próximo evento, el pronóstico, tu ánimo, charlas de antes y fechas que le hayas contado, como un cumpleaños. No repite las últimas 30 y tocándola sale otra. Se elige en el teléfono, sin gastar IA ni mandar nada.
- **El panel del costado** es como las hojas que suben: suelto de los bordes, con la luz que se mueve y cambia de color, y lo de atrás fuera de foco. Lo de adentro aparece subiendo cuando el panel ya entró.

## 2.9
- **La isla de la cámara** (hasta la 3.2; ahora es la pestaña del costado): el negro del recorte se estira y muestra la charla en vivo, las preguntas de sí o no, los avisos de ADA con sus botones, la concentración con su cuenta regresiva, la música, la carga y, si se deja siempre a mano, la semana y lo que sigue. Mide sola dónde está la cámara. Se prende por partes en Ajustes › La pestaña del costado.
  - Usa el permiso «Aparecer encima», el mismo de la burbuja. Está solo con el teléfono desbloqueado y ADA despierta; si no, salen la burbuja y las notificaciones de siempre.
  - La barra de estado de Android queda por encima y se lleva sus toques: la pastilla se toca justo debajo de la cámara, o se desliza hacia abajo.
  - El aviso que sale en la isla queda igual en las notificaciones, pero callado, para no sonar dos veces.
  - Reproductor (3.6): la tapa va de fondo y el negro del borde se funde en ella en tres cuartos del panel. Barra de tiempo, me gusta y descargar usan lo que ofrece la app que suena (`core/Deck.kt`); si no ofrece me gusta, se guarda en la lista de ADA, y si no ofrece descargar, el segundo toque abre la app. El panel (`Island.Player`) es siempre el mismo y solo cambia lo necesario, para no parpadear. Usándolo no se cierra.
  - El nombre del tema y la tapa del disco piden el acceso «ADA, qué suena» (`Suena.kt`; solo en las versiones armadas con `-Pmusica` o `-Pmanos`, porque Play Protect puede bloquear la instalación). Android lo llama acceso a notificaciones, pero ADA pide no recibir ninguna. Los botones andan igual sin él.
- **Concentrarme** sigue corriendo al salir de la app, se puede pausar y ADA no saca charla mientras tanto.
- **La burbuja** sale cuando se la pide desde la isla, para escribir o ver algo en grande.

## 2.8
- **Marca**: el logo nuevo está dibujado como vector (`ic_ada.xml`, `ic_front.xml`), así se ve nítido en cualquier tamaño. En el panel lateral va blanco, con «ada» al lado en letra fina, centrada con el logo (`Brand.lockup`). El ícono de la app es el logo blanco sobre el degradé.
- **Letra**: Outfit en toda la app (`res/font`, `Marca.kt`). Licencia SIL Open Font 1.1, en `assets/licencias/Outfit-OFL.txt`. En los widgets la llevan los dibujos; los textos sueltos usan la del teléfono, porque Android no deja otra ahí.
- **Color «ADA, violeta y rosa»**: el de fábrica, sacado del degradé. Si ya habías elegido uno, queda el tuyo; se cambia en Ajustes › Color y letra.
- **Tus números** (`Numeros.kt`), al lado de Mi día y Hábitos: semana, mes y año. Compara contra la misma cantidad de días del tramo anterior. El mes es un calendario que se toca, y el año, una tarjeta por mes con un paisaje dibujado según las estaciones del hemisferio sur.
- **Movimiento** (`Marca.kt`): las hojas suben, se cierran arrastrando la manija y desenfocan lo de atrás (Android 12 o más nuevo); los números giran hasta su valor; la marca de los selectores se desliza. Si en el teléfono está activado «Quitar animaciones», no se mueve nada.

## 2.7
- **Todo a mano** ahora es un collage: tu semana, tu día, el clima, el ánimo, el año y el pixel art dibujados con lo tuyo, frases de ejemplo que se mandan al tocarlas, botones y tus atajos, de distintos tamaños (`Collage.kt`, `Cuadros.kt`).
- **Widgets nuevos**: «Carrusel», que va pasando solo; «Mi semana»; «El clima»; y «Reloj y calendario». Se acomodan al tamaño. El de atajos, más alto, suma frases de ejemplo; el de ánimo, la curva de dos semanas. En «Widgets y atajos» se ve una muestra de cada uno.
- **Pantalla de bloqueo**: cinco widgets chicos para el lugar que Samsung deja debajo del reloj (Android 15 o más nuevo) y una tarjeta fija que se prende en «Widgets y atajos». Los nombres de hábitos y recordatorios no se ven ahí salvo que lo permitas.
  - Lo que lee Samsung está en `res/values/samsung.xml`. No hay documentación oficial pública de eso: sale de lo que se sabe de One UI 7 y falta probarlo en un teléfono.
- **El clima** se pide a Open-Meteo como mucho cada media hora, y los widgets que lo muestran lo renuevan cada dos horas. El último pronóstico queda guardado en el teléfono.

## 2.6
- **Barra de abajo**: Charla, Mi día y Tareas; aparte, la computadora. Mi día y Hábitos comparten botón y se elige arriba.
- **Todo a mano**: el círculo de arriba en la charla abre una pantalla con todas las funciones y tus atajos.
- **Menú**: charla nueva, buscar, la estrella de favoritos y las charlas. Abajo, apagar y ajustes.
- **Widgets**: «Hoy» y «De a uno» muestran lo que toca; al tocar Listo pasan solos al siguiente. La flecha salta sin marcar y la otra deshace. «De a uno» también se puede dejar fijo en un hábito.
- **Pixel art y ASCII**: «dibujame un gato en pixel art», «haceme un gráfico de mis hábitos», «ponelo en el widget». Lo dibujado queda en Pixel art. Los animados se mueven también en el widget.
- **Llamados**: primero se escribe y después se dice cuatro veces. ADA guarda cómo suena y también lo que transcribe mal, así lo reconoce igual.
- **Test de transcripción**: decí o escribí `test_transcript`. Se leen diez frases y, si querés, palabras propias. ADA elige el ritmo con el que mejor entiende (`core/Ear.kt`) y aprende correcciones, que se ven y se quitan ahí mismo. El modelo de voz no se vuelve a entrenar y no se guarda ninguna grabación.
