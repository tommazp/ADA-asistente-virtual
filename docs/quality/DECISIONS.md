# Decisiones

## Pendientes de aprobación

| # | Decisión | Recomendación |
|---|---|---|
| 3 | Licencia del código público | Dejarlo sin licencia mientras sea personal, o elegir una compatible con GPL 3.0 si se va a repartir el APK |
| 5 | Evitar por defecto las IA que usan los datos | Preguntarlo una vez: apagarlas deja menos IA gratis |
| 6 | Campos nuevos de memoria en Supabase | Decidirlo en la Fase 4, cuando exista el SQL para revisar |

## Tomadas

### ADR-001 · Medir antes de cambiar
La Fase 0 no toca el producto. Las pruebas de medición se corrieron aparte y pasan al repo en la Fase 1.

### ADR-002 · El oído se compara con voz sintética
No hay grabaciones de personas ni se van a subir. El conjunto sintético sirve para comparar versiones; la precisión real se mide en el teléfono, sin guardar audio.

### ADR-003 · No se publica nada en GitHub
Lo pidió la persona: se entrega con instalaciones y actualizaciones, y los cambios quedan guardados solo acá. Las pruebas corren en esta computadora con `pruebas/correr.sh`; no hay integración continua. La subida está bloqueada en esta copia.

### ADR-004 · La IA paga, solo elegida a mano
Claude no entra de reemplazo, no compite cuando otra tarda y no hace tareas de fondo. Si es la única cargada, ADA lo dice y no la usa. Si la elegida falla, sigue una gratis. Costo conocido: con Claude sola no se resumen las charlas largas ni se aprende de fondo.

### ADR-005 · Instrucciones cortas y herramientas elegidas donde entra poco
Con ventanas de hasta 8.000 fichas va `Prompt.brief` y `Kit.pick` elige las herramientas por las palabras del pedido y de lo último que se habló. Si falta una, la IA pide `otras_herramientas` y se le mandan todas. Las demás IA reciben lo mismo que antes. Alternativa descartada: elegir con otra IA, que gasta un pedido más.

### ADR-006 · Un dato nuevo reemplaza al que contradice
`Facts` compara por palabras enteras, distingue el «no» y sabe de lo que hay uno solo (dónde vive, edad). Lo que no puede saber por las palabras lo indica la IA con «reemplaza», copiando el dato viejo tal cual; si no coincide exacto, no se borra nada.

### ADR-007 · El verbo se arregla después de transcribir
`Voseo` corrige el verbo que abre la frase. El infinitivo y «poned» alcanzan solos; el pasado y otras formas que también sirven para contar algo necesitan atrás una cosa del teléfono y un final con forma de orden. Riesgo conocido: un cuento muy corto dicho a ADA, como «Cambió el tema de la reunión», puede pasar a orden escrita; va a la IA con la charla entera, no se ejecuta solo.

Medido y descartado:

| Idea | Resultado |
|---|---|
| Darle al modelo los verbos como palabras clave | De 10,8 % a entre 11,7 % y 13,6 % de palabras mal: empeora |
| Buscar entre 8 caminos en vez de 4 | 11,0 %: igual, y más lento |
| Estirar el habla rápida sin bajar el tono | 28,8 % contra 27,1 % del método de siempre, a 1,25 |
| Volver a escuchar cuando la orden no se entiende | 2 órdenes más de 86, ninguna en el conjunto nuevo, y hace esperar |

### ADR-008 · Se queda el modelo de oído actual
Mismo audio, un hilo, sin contar «30» y «treinta» como distintos:

| Modelo | Ajuste | Segundo conjunto | Tiempo por frase | Memoria pico |
|---|---|---|---|---|
| FastConformer es (actual) | 11,1 % | 10,4 % | 0,2 s | 313 MB |
| Canary 180M Flash | 9,2 % | 9,0 % | 0,55 s | 441 MB |
| Parakeet TDT 0.6B v3 | 6,2 % | 6,1 % | 0,47 s | 880 MB |

Parakeet entiende bastante mejor, pero pide casi el triple de memoria y unos 500 MB más de descarga. No entra cómodo en un teléfono de gama media. Queda como posible motor para la compu. Whisper no se comparó. Son números de esta computadora: ninguno se probó en un teléfono.

### ADR-009 · Contra el ruido, solo un filtro de graves
`Ear.clear` corta debajo de 220 Hz antes de transcribir. No se usa para saber de quién es una voz ni para detectar que alguien habla.

| Errores en 636 palabras | Sin filtro | 150 Hz | 220 Hz |
|---|---|---|---|
| Limpio | 64 | 61 | 61 |
| Ventilador, 3 dB | 96 | 90 | 87 |
| Gente hablando, 12 dB | 214 | 218 | 202 |

Costo conocido: con ruido blanco a 10 dB empeora un 4 % (de 298 a 311 errores en 1.996 palabras, en los tres grupos). Se acepta porque el ruido de una casa o de la calle tiene más graves que ese. Si en el teléfono anda peor, es lo primero para sacar.

Medido y descartado:

| Idea | Resultado |
|---|---|
| Reductor GTCRN | Con ventilador, de 10,3 % a 16,8 %: borra parte de la voz |
| Reductor DPDFNet mezclado a la mitad | Con gente de fondo, 10 % menos de errores; suma 0,5 s por frase en esta computadora y 10 MB |
| Reforzar «Che, ADA» en el reconocedor | De 35 a entre 18 y 34 llamados de 48 |
| Volver a oír solo el comienzo | 5 llamados más de 104, casi todos los mismos que se recuperan leyendo mejor el texto |
| Penalizar el silencio del reconocedor | Igual o peor |

### ADR-010 · Los llamados mal escritos, por lista cerrada
`Wake.blurred` acepta solo formas que no son una frase de verdad. «Che, a qué hora es» se oye igual que «Che, ADA, qué hora es», pero también se dice hablando con otra persona: queda afuera a propósito.

### ADR-011 · Escribir y hablar tienen instrucciones distintas
`Prompt.system` y `Prompt.brief` reciben `written`. Las de voz quedaron idénticas, letra por letra (`HonestoTest.igualQueAntes`, contra `PromptViejo`). Las escritas permiten listas, negrita y respuestas completas. Personalidad, seguridad y herramientas son las mismas. La llamada en vivo siempre usa las de voz.

### ADR-012 · El «listo» falso se revisa con reglas, no con otra IA
`Honest.lies` mira la respuesta final solo si la persona acaba de pedir algo, y la compara con las herramientas que salieron bien en ese pedido. Si no coincide, se le avisa a la IA una vez; si insiste, ADA dice que no pudo. El «listo» falso no queda guardado en la charla.

- Cuesta un pedido más a la IA, solo cuando pasa.
- Se prefirió no acusar de más: si se usó una herramienta que sirve para casi todo (Duet, conexiones, la compu), no se revisa.
- Hablando, la primera frase falsa ya se oyó cuando llega la corrección.
- En la charla en vivo se revisa la transcripción que manda Gemini, cuando termina el turno. El audio llega más rápido de lo que suena, así que se corta lo que falta decir. Si insiste, «Eso al final no lo pude hacer» sale con la voz de siempre y no con la de Gemini. Si la transcripción llega tarde o mal, no lo nota.
- Lo que salió bien en el pedido anterior vale si contesta que «ya» estaba: así el aviso no hace repetir una acción.

### ADR-013 · Lo último que se dijeron llega siempre
- Si no entra entero en la IA, va el principio y el final de la respuesta, no nada. Antes, con una respuesta muy larga, Groq recibía la charla vacía.
- El resumen nunca incluye el último intercambio, y un mensaje enorme ya no lo traba.
- La búsqueda en charlas compara el comienzo de las palabras. Encuentra más y también trae alguna de más («carta» y «cartón»): las exactas van primero, y la IA descarta el resto.
- Las instrucciones no se tocaron: si «no, no era eso» se contesta mejor, solo se puede medir con las IA de verdad.

### ADR-014 · Lo que salió sin confirmación no se repite
- «No se pudo» y «no sé si salió» son cosas distintas. Lo segundo pasa cuando el correo, la app conectada o la compu recibieron el pedido y se cortó antes de contestar. Ahí ADA no reintenta, ni con otra IA ni con otras palabras: le pide a la persona que se fije.
- Vale para el mismo destino dentro del mismo pedido. Si la persona lo vuelve a pedir después, se hace.
- Contra: si un correo en realidad no salió, hay que pedirlo de nuevo. Se prefirió eso a mandarlo dos veces.
- Los pedidos a apps conectadas avisan su largo de entrada, para que Android no los reenvíe solo.

### ADR-015 · Lo largo va primero a una IA con lugar
- Se decide con una lista de frases («completo», «paso a paso», «escribime un informe»), no con otra IA: no gasta cupo.
- Solo cambia el orden entre las gratuitas. Nunca trae la paga, y la elegida a mano se respeta.
- Contra: puede tardar un poco más en empezar que Groq, y gasta más fichas (unas 8.000 contra 1.300).

### ADR-016 · La historia de los recuerdos va al lado, no en lugar de la lista
- La lista de frases sigue igual y es la que manda. `Ledger` guarda aparte clase, fechas, origen, charla, estado y a cuál reemplazó. Si se borra o se vuelve a una versión anterior, todo sigue andando sin fechas.
- Supabase no se tocó: la nube guarda la frase y su fecha, como antes. La historia y lo que decía antes viven en el teléfono y en la copia cifrada. Para subirlas habría que cambiar las tablas, y eso se pregunta.
- Olvidar borra el recuerdo, sus versiones anteriores y las frases del vínculo que lo cuentan. Lo dicho antes de olvidar no se vuelve a aprender.
- `Bond` sigue: es cómo tratar a la persona, no qué se sabe de ella.

### ADR-017 · Buscar por asuntos, sin otro modelo
- `Sense` junta palabras que hablan de lo mismo con una lista propia, y pesa más las raras. No usa red ni cupo.
- FTS5 no se usó: no está confirmado que el SQLite de todos los Android que ADA admite lo traiga, y no entiende sinónimos. Leer 6.000 mensajes tarda unos 70 ms en esta computadora.
- Vectores: no se probaron. Con 27 de 30 preguntas resueltas, no se justifica sumar un modelo a un APK de 210 MB. Si en el teléfono falla con preguntas reales, se arma la comparación.
- Contra: lo que no está en la lista no lo relaciona. «¿Qué coche tengo?» no encuentra «Tiene un Gol».

### ADR-018 · Aprender releyendo exige que la persona lo haya dicho
- Un dato que propone la IA se guarda solo si al menos la mitad de sus palabras (seis de cada diez si es sensible) están en un mensaje de la persona, o en lo que contestó a una pregunta de ADA.
- Contra: pierde algunos datos ciertos dichos de forma indirecta. Se prefirió eso a inventar.
- No se agregó una pregunta de confirmación para datos sensibles, porque cambia el consentimiento y se consulta antes.

### ADR-019 · La personalidad se separa en tono, forma y largo
- `Prompt.kt` tenía todo en un solo texto, dos veces (voz y escrito). Ahora el tono (`TONE`) es uno solo, y la forma y el largo cambian según se oiga o se lea.
- `Style.kt` mira qué pide cada mensaje (charla, acción, explicación, crear, sí o no) y agrega una nota de una o dos líneas al final. Así «corto» no recorta una explicación.
- Lo que pidió la persona va después de todo lo demás y dice su límite: nunca pasa por encima de la verdad, los permisos y la seguridad.
- La prueba que exigía instrucciones idénticas a las viejas (`igualQueAntes`) se cambió a propósito por `soloCambioElEstilo`: tono, forma y largo pueden cambiar; el resto sigue letra por letra.

### ADR-020 · Las preferencias de trato se entienden sin IA
- `Manners` reconoce pedidos explícitos con reglas. No gasta cuota y vale desde esa misma respuesta. Hay una por asunto y la nueva reemplaza a la vieja.
- El largo usa el ajuste que ya existía. El resto son recuerdos comunes, que se ven y se borran donde siempre.
- Contra: lo dicho de una forma rara no lo agarra la regla; ahí sigue estando la IA con `recordar` y el aprendizaje de siempre.

### ADR-021 · Las muletillas se sacan en el teléfono
- `Polish` mira solo el arranque y el final. Si duda, no toca nada: cambiar una respuesta buena es peor que dejar pasar una muletilla.
- «Claro» se saca solo si la pregunta no se contesta con un sí.
- Tampoco quedan en la charla guardada, porque la IA imita lo que lee ahí.
- En la charla en vivo el audio llega hecho y no se puede filtrar.

### ADR-022 · Al juntar dos teléfonos manda el que se está usando
- Una preferencia de la copia o de la nube se descarta si contradice una de acá sobre lo mismo. El largo de la copia entra solo si acá está en normal.
- De lo olvidado se guarda una huella (SHA-256 con una sal propia del teléfono, recortada), no el texto. Son 300 como mucho. Sirve en este teléfono: la sal no viaja, y otro teléfono con la copia vieja puede volver a subirlo.
- Recuperar un archivo a mano sí trae lo olvidado: lo pidió la persona.
- El largo no va a la nube: haría falta cambiar las tablas y eso se pregunta antes.

### ADR-023 · Entre el nombre y el saludo hay una espera
- Al oír su nombre prende enseguida, pero saluda recién a los 0,75 s de silencio. Si en ese rato empieza un pedido, no saluda. Si ya hay sonido y el detector todavía no lo confirmó, espera un poco más, con tope de 1,5 s.
- Contra: el saludo solo llega unos 0,3 s más tarde que antes.
- Un pedido de dos palabras vale si tiene forma de pedido («contame algo», «buscá recetas»). Antes se tomaba por un nombre mal oído.

### ADR-024 · El micrófono es de quien lo esté usando
- Android le da silencio a las demás apps cuando una graba con el origen de llamadas. ADA lo usaba con el filtro del teléfono, y además lo volvía a pedir si se lo sacaban. Ver [Sharing audio input](https://developer.android.com/media/platform/sharing-audio-input).
- Ahora se declara no sensible y lo suelta del todo si graba otra app o hay una llamada. No hace falta ningún permiso nuevo.
- No cuentan los que esperan un «Hey Google» (origen HOTWORD): están siempre.
- Si se lo sacan sin que haya otra app grabando (pantalla apagada), lo vuelve a pedir, como antes.
- Contra: si una app graba todo el tiempo, ADA no escucha hasta que termine. El botón lo avisa.

### ADR-025 · Una sola voz por llamada en vivo
- El primer saludo lo dice Gemini: uno grabado si existe o uno en el momento. Si no abre en 4 s, o no hay cupo, atiende la voz del teléfono, y no se mezclan hasta que se vuelva a probar.
- El saludo dicho en el momento gasta del cupo de Gemini y no se guarda en la charla.

### ADR-026 · Volver atrás es instalar para adelante
- Android no baja el número de versión y desinstalar borra todo. La versión anterior se arma de nuevo con un número más alto y se instala como una actualización.
- Se arma antes de mandar cada versión nueva y no se entrega salvo que haga falta.
- Contra: solo sirve mientras la base de las charlas no cambie de número. `herramientas/armar.sh` lo revisa.

### ADR-027 · Instalador reproducible, sin datos de la compilación
- Se apagaron la nota del commit (`vcsInfo`) y la lista para Google Play (`dependenciesInfo`). ADA no va a la tienda.
- Contra: el archivo ya no dice de qué commit salió. Se sabe armándolo de nuevo y comparando.

### ADR-028 · Las vistas previas no abren direcciones inventadas
- Un texto ajeno puede convencer a la IA de escribir un enlace con un dato privado adentro. Abrirlo solo para armar la vista previa ya mandaría ese dato.
- Se consulta la dirección completa solo si salió de una búsqueda, la escribió la persona o es de un sitio conocido. Del resto se pide el ícono de la portada, sin la ruta ni el subdominio.
- Solo https, nunca direcciones de la red de casa, y cada redirección se revisa de nuevo.
- Límite: un sitio conocido igual recibe la dirección que haya escrito la IA.

### ADR-029 · Contestar a un mensaje viaja dentro del texto
- La IA recibe el mensaje citado y el nuevo en el mismo turno, así sirve con todas las IA y queda en las copias sin cambiar el formato.
- En la charla en vivo se le avisa al elegirlo, con el pedido de esperar. Si contesta igual, no se oye ni se guarda.

### ADR-030 · El mapa es la página de Google, metida en la charla
- El mapa para insertar de Google no lleva clave ni cobra. Las alternativas con clave piden una cuenta de facturación.
- Es la única página que ADA muestra adentro: sin archivos, sin ubicación y sin poder ir a otro sitio. Quedan cargados los dos últimos mapas; los demás muestran solo la ficha.
- A Google le llega el lugar buscado. No se pide el permiso de ubicación.
- Contra: no trae puntaje ni categoría, así que no se muestran. Depende de que Google mantenga esa página.

### ADR-031 · Lo que no se sabe de memoria se busca antes de preguntarle a la IA
- Los modelos gratis contestaban direcciones y precios de memoria, con enlaces inventados. Ahora la app reconoce esos pedidos, busca y le pasa el resultado.
- Se reconoce por palabras: alguno se va a escapar y otro se va a buscar de más. Gasta búsquedas de las 1.000 del mes.
- La búsqueda y el mapa de Google dentro de Gemini se descartaron: no están en el uso gratis.

### ADR-032 · Un enlace llega solo si alguien lo dio
- Vale el que salió de una búsqueda, de una herramienta o de la persona, y las portadas y búsquedas. El resto se reemplaza por una búsqueda con su nombre.
- Contra: una dirección correcta que la IA sabía de memoria también termina en una búsqueda.

### ADR-033 · El dibujo de espera sale de lo que está pasando
- Primero se elige por lo que pidió la persona (`Work.guess`) y, en cuanto hay una herramienta en marcha, manda la herramienta (`Work.doing`). Lo que no dice nada nuevo no cambia el dibujo.
- Se dibujan en el momento, con código propio (`Carga.kt`). El estilo está inspirado en un diseño que mandó la persona; no se copió ningún archivo.
- Los números de «Viendo precios» y «Calculando» son decorado, no datos.
- Sin animaciones en el teléfono, queda el dibujo quieto. Fuera de la pantalla no gasta.

### ADR-034 · Las tarjetas las agrega la app, no la IA
- Los modelos gratis se olvidan de llamar a la herramienta. Ahora, terminada la respuesta, la app saca del texto los títulos (`Picks`), los comprueba en el catálogo (`Tune.told`) y agrega las tarjetas. Es el camino para otros tipos de respuesta.
- El título y el artista tienen que coincidir los dos. Sin artista no se busca.
- Al catálogo, que ya se usaba, le llegan el título y el artista.
- Contra: la tarjeta llega un momento después del texto, y un disco no tiene tarjeta.

### ADR-035 · ADA no puede avisar que hay una versión nueva
- No se publica nada, así que no hay dónde mirar. Los avisos empiezan cuando se le da el archivo.

### ADR-036 · El recorrido prueba sin tocar nada
- Tras actualizarse, la app se recorre sola una vez por versión (`Round`). Solo lee, abre pantallas, consulta el catálogo y le hace un pedido mínimo a una IA gratis (`Router.quiet`, nunca una paga).
- No prueba mandar mensajes, llamadas, alarmas ni borrar: esas quedan sin probar y no se dice que andan.
- Un toque no pasa a la pantalla de abajo. La cruz, «atrás» o salir de la app lo cortan.

### ADR-037 · El dictado va por su cuenta
- El micrófono del mensaje usaba el camino de grabar el llamado: un solo tramo, después del filtro de voces lejanas. Con ella apagada solo decía que se estaba despertando, y si no llegaba nada no avisaba.
- `Listener.Dictation` toma el audio antes de los filtros, junta los tramos, muestra lo que va y siempre termina: por silencio, por un toque o avisando que el micrófono no llega. Si estaba apagada, se prende y vuelve a apagarse.
- Contra: mientras se dicta no se la puede llamar por su nombre, y lo que estuviera haciendo se corta.

### ADR-038 · El nivel mide lo aprendido, no el uso
- Sale de cinco cifras (`Growth`): recuerdos vigentes, resultado del test de transcripción, recuerdos usados en respuestas, correcciones cada 100 pedidos y funciones usadas. Charlar mucho sin que aprenda nada alcanza para muy poco.
- «Usó un recuerdo» es una regla de palabras: la respuesta nombra al menos la mitad del recuerdo y el pedido no lo nombraba. Puede contar de menos o de más; es una estimación, igual que las correcciones, que se reconocen por frases como «te equivocaste».
- El nivel usa la mejor marca de cada parte: olvidar algo no castiga. Las cifras sí muestran lo de hoy.
- Se lee cada mensaje una sola vez y quedan solo cuentas por día. Sin IA, sin red y sin cambiar la base.
- Lo que pide otro equipo por la conexión no cuenta como función usada.

### ADR-039 · Pensar es el camino a fondo que ya existía
- Usa `deep` del `Router`, con esfuerzo alto y un pedido de respuesta desarrollada. El orden sale de una lista propia (`Deep.rank`), no de una medición: cuando aparezca un modelo nuevo hay que ubicarlo.
- Hablando no se aplica: esos modelos tardan demasiado para una charla. Elegir un modelo a mano lo saca, menos con Claude, que sigue siendo el elegido.

### ADR-040 · Los tokens se cuentan en el teléfono
- `Quota` suma lo que cada servicio informa (`usage`). No ve lo gastado con la misma clave desde otro lado, así que puede quedar corto.
- Topes por día publicados: Groq 200.000 tokens o 100 pedidos por modelo, OpenRouter 50 pedidos, Cloudflare 10.000 unidades. Gemini y NVIDIA no publican uno: el de Gemini se aprende cuando avisa que se terminó, y el de NVIDIA no se inventa.
- Si un servicio rechaza `stream_options`, se le pregunta de nuevo sin eso y no se le vuelve a pedir hasta reiniciar.

### ADR-041 · Rangos sobre los mismos puntos
- 100 pasos en vez de 20 niveles, con la misma cuenta. El nivel de la 5.6 se conserva en `level` y el paso va en `step`. Pasar a esta versión no avisa ninguna subida.

### ADR-042 · Qué muestra el atajo por su cuenta
- El temporizador es del reloj de Android: el atajo solo muestra la cuenta. Si se cancela en el reloj, hay que sacarlo también del atajo. Los puestos directo en el reloj no se ven.
- Los equipos por Bluetooth usan el permiso que ya estaba. Lo que Android informa como conectado al arrancar no se anuncia.

### ADR-043 · La forma de una respuesta sale del texto
- `Dyn` reconoce tablas, pasos y demás en el texto común que escribe la IA. No hay un formato propio ni una segunda consulta: si algo no se reconoce, se ve como texto, y lo guardado se entiende en cualquier versión.
- La IA no decide botones. Agendar, llamar y el temporizador los arma la app, y siempre los toca la persona.
- Solo se ofrece agendar una fecha con día y mes que no pasó. «El martes que viene» no, porque puede estar mal entendida.

### ADR-044 · Los pasos en fila se marcan cuando pasan
- `Course` arranca con los pasos previstos (preparar, buscar, leer, pensar, escribir) y avanza con lo que el servicio informa. Si se saltea uno, salta con él. No es un porcentaje ni estima cuánto falta.
- El esqueleto se elige por lo que se pidió, así que puede no coincidir con lo que al final llega.

### ADR-045 · Escribir de a poco casi no demora
- Lo que ya llegó se muestra como mucho 1,2 s después. Con las animaciones del teléfono apagadas aparece entero.

### ADR-046 · El fondo de cada color es suyo
- `Tint` suma `night` y `base`. Los de antes conservan los que estaban escritos a mano, así que se ven igual. Los nuevos traen el suyo, y el blanco sobre los mensajes propios queda siempre con contraste mayor a 4,5.

### ADR-047 · Un solo reloj para el logo líquido
- El botón y el paso a «Todo a mano» dibujan con el mismo `Tide`, para que al tocarlo no cambie de dibujo. Va a 25 cuadros por segundo y solo mientras se ve.

### ADR-048 · La letra de los botones la decide el color
- `Tint.ink` sale del contraste de `Tint.face` con el blanco. Una prueba dibuja cada color y mide la zona de la letra: tiene que dar 4,5 o más. En los oscuros, los costados aclaran poco para que el blanco se siga leyendo.

### ADR-049 · El rango se recalcula, no se arrastra
- Dejar el rango viejo con la vara nueva mostraba una barra trabada por meses. Se recalcula con los mismos datos, en silencio. Las marcas y el paso de la 5.9 quedan intactos en `best` y `step`; los nuevos van en `marks` y `stage`.

### ADR-051 · Un mensaje sabe si se dijo hablando
- `Message.voiced` se decide al crearlo, según si hay una llamada en ese momento, y se guarda aparte del mensaje para no cambiar su tabla.

### ADR-050 · La flor gira como imagen
- Los pétalos se dibujan una vez en una imagen de hasta 640 px por corona y lo que gira es esa imagen, a 25 cuadros por segundo y solo mientras se ve.

### ADR-052 · Los planes los lleva un motor propio
- `core/Boss.kt` decide y no toca Android; `Planes.kt` ejecuta de a un paso y guarda antes y después. Sin WorkManager ni un framework de agentes: harían falta AndroidX o un servidor y no agregan nada que el estado propio no cubra. Costo: con la app cerrada el plan espera.

### ADR-053 · El sí se ata a los datos exactos
- Al pedirlo se guardan los datos ya completos; al hacerlo se vuelven a calcular y se compara la huella SHA-256. Si algo cambió, se pide de nuevo. Lo que sale del teléfono y no se sabe si salió queda en «No se sabe» y no se repite.

### ADR-054 · Lo que no se sabe se dice
- Comparar, Reuniones y los informes muestran lo que falta en vez de completarlo. Lo que agrega una IA pasa solo si está en la fuente; en los informes, lo que no tiene fuente válida va a Hipótesis.

### ADR-055 · La versión de prueba es otra app
- La firma de prueba no puede actualizar a la de siempre sin desinstalarla, y eso borraría los datos. Con `-Pprueba` lleva `.prueba` en el nombre y convive.

### ADR-056 · La llamada la termina la persona
- El silencio dejó de cerrar la charla en los dos modos. En vivo se suelta la conexión con Google cuando nadie habla y se vuelve a abrir al oír algo, para no gastar cupo ni datos.

### ADR-057 · Una acción dice cómo salió
- `Upshot` lo informa la herramienta. Decidir por cómo empezaba el texto hacía hablar de más o callar una falla. Mientras no se sabe si una acción se nota sola, lo que diga la IA espera.

### ADR-058 · Sin micrófono es no crearlo
- Con «Sin micrófono hasta que te llame» no existe ningún `AudioRecord` fuera de la llamada. Se separó de «silenciada», que es algo que la persona pide adentro de una charla. ADA tampoco lo abre sola: si saca un tema, lo dice y descansa.
