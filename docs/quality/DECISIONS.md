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

### ADR-059 · Los canales van en tablas al lado
- Subir el número de la base impediría volver a la 7.2. Las tablas nuevas se crean si faltan y una versión anterior las ignora.

### ADR-060 · A qué contesta lo pone el código
- La IA no elige la marca: cada respuesta guarda el id del pedido que la originó. Se muestra solo si había algo en el medio, si pasó más de dos minutos o si retoma un tema.

### ADR-061 · El tema se decide con reglas
- Usar una IA para clasificar gastaría cupo en cada mensaje. Ante la duda, sigue el tema de ahora.

### ADR-062 · Un informe abre un subcanal vacío
- Un plan o una reunión no se llevan lo que se está hablando: abren un subcanal donde va cayendo lo que traen, y en el canal queda una línea. Los mensajes se mueven solo cuando un tema largo ya quedó atrás o lo pide la persona.

### ADR-063 · La charla se dibuja por tramos
- Se redibujan los últimos 14 a 28 mensajes con cada cambio y los demás quedan quietos. Lo anterior se lee de a 30 y nunca hay más de 150 armados. Abrir uno de 5.000 mensajes pasó de unos 275 ms a unos 100 en la prueba de esta computadora.

### ADR-064 · Esconder los botones es mover el muelle, no reacomodar la pantalla
- `core/Asomo` decide (24 dp hacia lo viejo, 12 dp hacia lo nuevo, la cuenta empieza de nuevo al cambiar de sentido) y `Asoma` mueve. Todo sale de un solo número, así que no puede quedar a medias. La charla no cambia de tamaño.

### ADR-065 · La barra que se transforma es un dibujo de las dos
- La página del chat y la de «Todo a mano» se arman de nuevo cada vez, así que la barra no puede ser la misma vista. `Muda` dibuja la que se va y la que llega como una sola, con la misma animación que `Iris`, y las verdaderas quedan escondidas hasta el final. Si algo la corta, `Turn.finish` deja visible la verdadera.

### ADR-066 · Buscar es una sola lista de puertas
- Cada cosa que se abre o se hace es una `Door` con nombre, lugar y otras formas de decirla; `Doors` las ordena, tolera errores de tipeo y no sabe nada de Android. Un ajuste nuevo se suma a `TUNES` o `INSIDE`; una prueba revisa que lo que se ofrece exista.
- Una búsqueda no se guarda en la charla. Al preguntarle a ADA, la pregunta no se cuelga del mensaje que se estaba por contestar.

### ADR-067 · Una puerta para todos los enlaces
- `core/Umbral` decide sin Android y `Puerta` abre. Orden: ¿se puede abrir?, ¿es para entrar a una cuenta?, ¿qué eligió la persona?, ¿hay una app?, y si no, ADA.
- En Android 11 o más, la app se prueba con `FLAG_ACTIVITY_REQUIRE_NON_BROWSER` y, si no hay, Android avisa ([documentación](https://developer.android.com/training/package-visibility/use-cases)). En Android 8 a 10 se compara quién abre el enlace con quiénes abren cualquier web.
- La dirección que se le pasa a la pantalla de ADA va en memoria y no en el `Intent`: esa pantalla la puede llamar cualquier app, y así ninguna la manda a una web.
- Quedan afuera, a propósito: archivos propios (`content://`, en `Buscar`, `Visor` y `Bubble`), un evento del calendario (`Shelf`), los encargos a Claude (`Courier`, con su app o su esquema puesto) y la música cuando la app ya está elegida (`Phone.play`).
- El manifiesto suma una consulta en `<queries>` para saber cuál es el navegador del teléfono. No es un permiso.

### ADR-068 · El navegador corre en el proceso de ADA
- Desde Android 8, la vista web ya dibuja y ejecuta cada página en otro proceso, aislado. Si una página pesada se cae, `onRenderProcessGone` cierra esa pestaña y ADA sigue.
- Un `android:process` propio pondría la hoja en otra pantalla: la charla atenuada, la pastilla y las pestañas tendrían que cruzar entre procesos, y Android puede cerrar ese segundo proceso apenas se achica.
- Para que no pese en una llamada: hay 3 pestañas despiertas como mucho, las que no se ven se pausan, y la prioridad de la página baja cuando no está a la vista (`RENDERER_PRIORITY_BOUND`).
- **Sin medir en un teléfono:** la memoria y la llamada con una página pesada abierta. Si ahí molesta, el paso siguiente es separarlo.

### ADR-069 · La página es ajena
- No hay `addJavascriptInterface`. El texto se saca con `evaluateJavascript`, sin campos donde se escribe ni cosas escondidas.
- La IA que lee la página va **sin ninguna herramienta**. Puede contar mal, pero no puede hacer nada.
- Lo que se guarda en un canal queda como algo que anotó ADA, no como algo que dijo la persona: un título ajeno no se vuelve un pedido.
- Un certificado malo corta la carga y no hay «seguir igual». Google no deja entrar a una cuenta desde una vista web: se explica y se ofrece el navegador del teléfono. El nombre del navegador no se cambia para esquivarlo, tampoco en la versión de escritorio.
- ADA no tiene permiso de cámara ni de ubicación, así que no los puede prestar. El micrófono se presta por sitio y por esa vez, y en una llamada no.

### ADR-070 · Las expresiones se prueban con el motor de Android
Las pruebas corren en Java, que acepta un «detrás de» sin largo máximo; Android usa ICU y lo rechaza al cargar la clase, con lo que se cierra la app. Así salió la 8.0. `AndroidRegexTest` mira todas las expresiones guardadas en el núcleo, y antes de cada entrega `herramientas/expresiones.py` arma con ICU las que aparecen en el código y las que se usaron al correr las pruebas.

### ADR-071 · La respuesta del navegador, por dos caminos
- OpenRouter vuelve a `http://localhost`, en un puerto al azar que escucha solo adentro del teléfono, con un camino secreto y mientras dura el permiso. Es lo que [su documentación](https://openrouter.ai/docs/guides/overview/auth/oauth) dice aceptar; el enlace propio de ADA no está nombrado.
- Las demás vuelven por `app.ada.movil:/conectada`, que ya existía. Todo permiso lleva PKCE con S256 y un sello de un solo uso. Una respuesta con otro sello se rechaza y no corta la que se estaba esperando.
- Nunca se entra a una cuenta dentro de ADA: siempre en el navegador del teléfono.

### ADR-072 · Un servicio visible mientras se espera
Con la persona en el navegador, Android congela a ADA y nadie recibe la respuesta. `Espera` es un servicio con aviso, usa el permiso `specialUse` que ya estaba y se apaga al terminar, al cancelar o a los 10 minutos.

### ADR-073 · La ficha pública queda preparada y apagada
Las apps MCP prefieren una ficha en una dirección pública en vez de anotar el programa cada vez ([especificación](https://modelcontextprotocol.io/specification/latest/basic/authorization/client-registration)). `Ficha.URL` está vacía hasta que la persona diga dónde publicarla. Mientras tanto se usa el registro de antes, que las apps conocidas siguen aceptando. Si con la ficha no se vuelve, la próxima vez se usa el registro.

### ADR-074 · Google sigue con contraseña de aplicación
Entrar con un toque pide una biblioteca de Google en Android, y sin verificar la app el uso personal del correo no está confirmado. Queda como estaba.

### ADR-075 · La guía flotante no tapa permisos
Los pasos se muestran encima solo en las páginas donde se crea una clave. En las de aceptar un permiso no se muestra nada encima, salvo el código de GitHub, que hay que escribir ahí y se puede cerrar o correr.

### ADR-076 · Una skill es texto que acompaña, nunca un permiso
Las skills de Claude ([formato](https://agentskills.io/specification)) son instrucciones de otra persona. Se agregan al pedido con un aviso fijo: nada de lo que digan cambia las reglas, los permisos ni la honestidad. Los permisos siguen en `Caps` y los decide el código. Sus programas no se ejecutan nunca, y tampoco las órdenes entre comillas invertidas. Si una los necesita, se dice antes.

### ADR-077 · El catálogo sale de dos repositorios públicos
Son `knowledge-work-plugins` y `claude-plugins-official`, de Anthropic. Se piden solo al abrir Plugins, se guardan un día y no llevan ningún dato de la persona. Sin internet se muestra lo que ya trae la app. Las skills de Word, PDF, PowerPoint y Excel no están en la lista porque tienen otra licencia.

### ADR-078 · Escribir no busca afuera
El buscador filtra en el teléfono. El registro público de MCP recibe el texto solo cuando la persona toca buscar, y nunca si parece una clave.

### ADR-079 · Las 18 apps nuevas
Se listaron las que anuncian en su dirección pública que aceptan anotar un programa nuevo. Anunciarlo no garantiza que acepten a ADA: eso se ve recién con una cuenta. Las que piden registrar el programa antes (Slack, Asana, HubSpot) no están.

### ADR-080 · Un solo lugar traduce los colores
Los colores se siguen escribiendo como se ven en oscuro y `core/Piel.kt` los pasa a claro. Así no hay dos listas que se desfasen y el oscuro queda idéntico. Lo que va sobre una foto, los widgets y lo que flota sobre otras apps pide el oscuro a propósito.

### ADR-081 · El usuario existe solo en el teléfono
No hay servidor ni lista de usuarios, así que nadie puede recuperar una contraseña ni ver quién usa ADA. Se dice antes de crearlo. Dos personas pueden elegir el mismo nombre en teléfonos distintos y no se cruzan.

### ADR-082 · Una llave al azar, cerrada tres veces
Los datos de la copia se cifran con una llave de 256 bits al azar (AES-GCM). Esa llave se guarda cerrada con la contraseña, con la frase y con el Android Keystore. Cambiar la contraseña no obliga a cifrar todo de nuevo. De la contraseña se llega a la llave con PBKDF2-HMAC-SHA256 y 600.000 vueltas, [lo que recomienda OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html). Argon2 sería mejor, pero pide una biblioteca.

### ADR-083 · La base abierta no se cifra
Android ya cifra el almacenamiento y ninguna otra app puede leer la carpeta de ADA. Cifrar la base además pediría una biblioteca y no protege de quien tiene el teléfono desbloqueado: ahí ADA también está abierta. Lo que sale del teléfono va siempre cifrado, y también lo de una sesión cerrada.

### ADR-084 · La copia la guarda la app de cada nube
Se usa el selector de archivos de Android, con permiso solo sobre ese archivo o carpeta. ADA no entra a ninguna cuenta. Si una nube no deja escribir más tarde, la copia queda a mano y se dice. Primero se escribe entera, se vuelve a leer y se compara; recién entonces reemplaza a la anterior.

### ADR-085 · La copia en Supabase sigue como estaba
Hoy sube las charlas sin este cifrado. Pasarla al nuevo pide cambiar las tablas, y eso se pregunta antes. Por eso la bienvenida no la ofrece.

### ADR-086 · Equivocarse nunca borra
Cada intento fallido hace esperar más. Los datos no se borran por fallar.

### ADR-087 · Lo elegido manda sobre lo deducido
Lo que la persona elige de ADA se guarda aparte y va al final de las instrucciones. Es solo tono: las frases que hablan de permisos, reglas o de actuar sin preguntar se descartan, y los permisos los sigue decidiendo el código.

### ADR-088 · Sin IA todavía, se entiende con reglas
En la bienvenida no hay una IA conectada. Lo que la persona cuenta se ordena con reglas simples y se muestra antes de guardar. Lo delicado pide un sí aparte. Cuando hay una IA, propone un orden mejor y la persona confirma.

### ADR-089 · Dos recorridos distintos
`Round` prueba funciones solo, después de actualizar. `Paseo` enseña la app y lo hace la persona. Nunca salen juntos. `Paseo` anota cómo estaba todo al empezar y lo deja igual al terminar, aunque la app se cierre en el medio.

### ADR-090 · La huella, con la pantalla de bloqueo de Android
La ventana de huella propia de las apps pide un permiso nuevo. Se usa la del bloqueo del teléfono, que no lo pide y acepta huella o PIN. Tapa la pantalla de ADA y no toca el servicio de escucha.

### ADR-091 · La física de las filas, aparte del dibujo
`core/Cinturon.kt` decide cuánto avanza cada fila, para dónde, y cómo frena, dobla o sortea. No conoce Android y tiene sus pruebas. `Cinta` solo dibuja y pasa el dedo. Al arrastrar una fila, las otras van al revés y más despacio, y todas siguen así al soltar.

### ADR-092 · Las animaciones de pantalla llevan su propio reloj
Un cuadro avanza 34 ms como mucho. Con un reloj común, si armar la pantalla nueva demoraba, los primeros cuadros se perdían y el contenido aparecía ya puesto: eso era lo «duro». Pasados 250 ms sin dibujar se toma el tiempo entero, para no alargar la entrada en un teléfono trabado.

### ADR-093 · La foto del perfil se elige sin permiso
Se usa el selector de Android y la cámara que ya usaba el chat. La foto se guarda en `fotos/`, con las demás, y la limpieza de fotos sueltas la saltea. Viaja en la copia solo si se incluyen las fotos. No va a ninguna inteligencia ni a Supabase.

### ADR-094 · Un código, dos formas de armarlo
La versión de siempre y la abierta salen del mismo código. `core/Edicion.kt` dice qué trae cada una, y `-Pid=` y `-Pnombre=` cambian el identificador y el nombre. Tener dos códigos separados obligaba a arreglar todo dos veces.

### ADR-095 · Los otros asistentes se apagan juntos
Un solo interruptor saca Duet, Claude, Claude Code y la compu de los botones, las frases, los atajos y las conexiones. En una instalación nueva viene apagado. A quien ya usaba ADA no se le cambia nada.

### ADR-096 · El país sale del teléfono
`core/Region.kt` decide fechas, estaciones, trato y voz. Para Argentina y Uruguay los textos son letra por letra los anteriores, y una prueba lo comprueba.

### ADR-097 · La copia pública se arma de cero, con un solo commit
Limpiar una historia que ya se publicó no alcanza. `publica.sh` exporta, saca lo personal, busca claves y no sube nada.

### ADR-098 · Common Voice es un enlace y nada más
ADA abre la página en el navegador del teléfono. No pregunta después, no lo recuerda y no hay premio. Grabar para otra organización es una decisión de la persona, fuera de ADA.

### ADR-099 · El oído no se vuelve a entrenar por ahora
El modelo ya aprendió de Common Voice 12, desde entonces casi no hay audio nuevo y del Río de la Plata hay 33 horas grabadas. Lo que más falla son órdenes con voseo, que ahí casi no están. Los números: `docs/entrenar-el-oido.md`.

### ADR-100 · Un solo «General»
La persona tenía «Todo», que era el hilo principal, y un canal propio «General». Se quedó el nombre que usa y se juntaron los dos. Mover los mensajes con la unión que ya existía evita perder algo o tener dos con el mismo nombre. No se puede crear ni renombrar otro «General».

### ADR-101 · La portada muestra la app
Son doce recortes de pantallas de verdad, con datos inventados, en 130 KB. Dibujar las vistas en vivo tardaba más y obligaba a inventar datos dentro de la app. El fondo se apaga justo donde empieza el texto, para que se lea en claro y en oscuro.

### ADR-102 · La contraseña no viaja en el instalador
Se pidió dejar cargados un usuario y su contraseña. El usuario sí: sale de un archivo que Git ignora. La contraseña no, porque cualquiera que abra el instalador podría leerla. Se escribe una vez en el teléfono y ahí queda solo la llave, cerrada por Android.

### ADR-103 · El inicio, en español neutro
Hasta que la persona elige el trato, ADA no sabe de dónde es. La bienvenida, el recorrido y los textos de la cuenta van de tú y sin palabras de un solo país. Una prueba mira cada paso y no deja pasar el voseo. El resto de la app no cambió: quien la usa hoy la eligió así.

### ADR-104 · La portada usa la misma física que Plugins
Las columnas giran con `core/Cinturon.kt`, que ya sabe dar la vuelta sin fin. Se dibuja solo si se ve, y un cuadro demorado no hace saltar las imágenes.

### ADR-105 · El juego vive con los hábitos
El documento propone diez tablas. ADA no usa tablas para los hábitos: es un archivo que se escribe entero y de una vez. Poner ahí los movimientos hace que el hábito y su premio se guarden juntos o no se guarde ninguno, y se copien a la nube sin tablas nuevas.

### ADR-106 · Los premios se deducen, no se piden
Nadie llama a «dar premio». Después de cada cambio se mira qué está hecho hoy y ayer, y se pone o se saca lo que falta. Así da lo mismo marcarlo en la pantalla, en un widget, hablando o con los pasos del teléfono. La clave de cada movimiento impide cobrar dos veces.

### ADR-107 · Dos rachas y dos niveles
La racha de Hábitos y los rangos de ADA (Cobre y los demás) siguen como estaban. El juego tiene los suyos, con sus propias reglas, y se van a ver solo con el modo prendido.

### ADR-108 · El día termina a las 3
Vale también con el modo apagado. Si cambiara con el interruptor, prenderlo a la una de la mañana movería hábitos de un día a otro.

### ADR-109 · La actualización chica reconoce piezas, no versiones
Antes decía «copiá tantos bytes desde tal lugar del instalador viejo», y eso solo vale para un instalador exacto. Pasó: la 8.4 original y la 8.4 de vuelta se llaman igual pero no son iguales, y el archivo de una no servía en la otra. Ahora dice «copiá la pieza con esta huella», esté donde esté. Solo se dan por puestas las que están en todas las versiones entregadas; el resto viaja entero. Pesa unos 3 MB más. La comprobación final no cambia: si el resultado no es idéntico al firmado, no se instala.
La parte vieja sigue adelante del archivo, para que una versión anterior a la 9.4 pueda usarlo si es justo la suya.

### ADR-110 · El personaje es un carpincho, sin estampados
> Sin efecto desde la 10.0: el modo gaming y su personaje se cancelaron (ADR-111).

Lo eligió el autor. La ropa se distingue por corte, costuras y combinación de colores: sin textos, escudos ni dibujos. Vale para todo el catálogo.

### ADR-111 · Se cancela el modo gaming
Lo decidió el autor. No hay interruptor, tienda, misiones ni personaje. La lógica de la 9.4 queda por dentro sin mostrarse: sacarla cambiaría el archivo de hábitos sin ninguna ventaja. «Cuánto cuesta» deja de verse; su valor se conserva.

### ADR-112 · Las respuestas al toque van en un solo lugar
`Vida.kt` mira el toque desde la pantalla y las hojas, sin consumirlo. Así vale para todos los botones, también los que vengan, y ninguno tiene que acordarse. El movimiento sale de un resorte resuelto con la cuenta exacta (`core/Resorte.kt`), igual a 60 o a 120 cuadros. Antes de cambiar de pantalla todo vuelve a su tamaño, porque `Paso.kt` guarda y repone la escala de cada parte.

### ADR-113 · Avisos adentro de la app
El aviso de Android no se puede cerrar, no admite «Deshacer» y su lugar cambia según el teléfono. El propio va arriba de la barra porque arriba tapaba las pestañas. Si hay una hoja abierta quedaría detrás, y ahí se usa el de Android.

### ADR-114 · Medir el teléfono sin permisos nuevos
El tiempo de uso, los datos y el espacio por app salen del «Acceso al uso», que ya estaba declarado. ADA no puede borrar la caché de otra app, forzar su cierre ni saber cuánta batería gastó: Android no lo ofrece. En esos casos abre la pantalla exacta y dice qué tocar. Se descartó pedir espacio de más para que Android borre cachés ajenas, porque es un rodeo.

### ADR-115 · Una recomendación se comprueba
Cada recomendación lleva el número que la justifica. Al volver de Ajustes se mide otra vez y solo se cuenta como resuelto lo que cambió. Lo que no se puede comprobar no se festeja. «Ahora no» la calla por 30 días, salvo lo urgente.

### ADR-116 · El uso del teléfono no va a la IA
Qué apps usa una persona y a qué hora dice mucho de ella. Las preguntas se contestan en el teléfono, sin IA. Que la IA pueda consultarlo es un interruptor apagado por defecto, y sin él la herramienta ni aparece en su lista.

### ADR-117 · Los límites avisan y no cierran
Al llegar al tiempo elegido hay un solo aviso por día. No cierra ni tapa la app. Revisa solo si hay algún límite puesto y mientras ADA está despierta.

### ADR-118 · Lo privado no se guarda en la charla
Lo que está en la charla lo lee todo: la IA, el resumen, la copia y la cita. En vez de filtrar cada salida, el dato no entra: `Reserva` lo tiene en memoria y la base guarda un aviso. La voz de internet tampoco lo recibe; lo dice una voz del teléfono. Con la IA autorizada, lo que trajo la herramienta se reemplaza al guardar, pero lo que la IA contesta sí queda, y la pantalla lo dice.

### ADR-119 · Un interruptor por dato, además del permiso
Lo eligió el autor. El permiso de Android deja que ADA lea; el interruptor deja que la IA reciba. Sin los dos, la herramienta no aparece en la lista de la IA. El interruptor no viaja en la copia: en otro teléfono se decide de nuevo. Los códigos de seguridad no van a la IA nunca.

### ADR-120 · Ubicación solo con la app a la vista
No se pide la ubicación en segundo plano. Para saber la calle se usa el servicio de Android, que es de Google, y la pantalla lo avisa.

### ADR-121 · Las fotos van a la papelera del teléfono
ADA no borra fotos. Arma la lista y Android pregunta. Dos fotos son repetidas solo si el archivo entero es igual. Queda la más vieja.

### ADR-122 · No molestar apaga solo lo suyo
Desde Android 15 una app no puede sacar el No molestar que puso la persona. Si después de apagar el suyo sigue activo, ADA lo dice.

### ADR-123 · SMS y Play Protect
Google puede frenar en algunos países la instalación de apps de afuera de la tienda que leen SMS o notificaciones. La variante Música ya declaraba lo segundo. Android además exige «Permitir ajustes restringidos» para dar SMS. La pantalla explica ese paso.

### ADR-124 · Cada error lleva su versión
El informe del 01/01/2027 mezclaba errores arreglados en la 8.1 con los de ese día. Se agrega la versión como cuarto campo de cada línea. Las líneas viejas no la tienen y se leen como «versiones anteriores». La 12.0 lee las nuevas sin problema. No se borra nada.

### ADR-125 · Micrófono en silencio: pedirlo de nuevo antes de quejarse
Android puede dejar el micrófono abierto y entregar silencio. Con dos controles seguidos en silencio, unos 4 segundos, se suelta y se pide de nuevo. Las esperas son de 0,4, 1, 3 y 10 segundos. Recién el segundo intento fallido se anota y se dice. ADA no le saca el micrófono a otra app.

### ADR-126 · La voz bajada sigue con cinco pasos
Medido con 40 frases, la misma voz y el oído de ADA: con 5 pasos se equivoca en el 5,8 % de las palabras, con 3 en el 18,8 % y con 2 en el 48,3 %. El primer tramo, con 3 pasos, tardaría cerca de un tercio menos. No vale lo que se pierde.

### ADR-127 · Las expresiones se prueban con el motor de Android
Las 618 expresiones fijas de `core/` y las 680 escritas enteras en el código se compilaron con ICU 74, el motor que usa Android. Ninguna falla. Quedan 113 que se arman con piezas en el momento: no entran en la segunda cuenta.
