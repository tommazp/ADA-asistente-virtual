# 6. Privacidad y seguridad

## Qué queda en el teléfono

Las charlas, los recuerdos, los hábitos, las notas, los archivos, las reuniones y el registro de actividad. También el reconocimiento de voz: la llamada y lo que se dice se entienden adentro.

## Qué sale, a dónde y cuándo

| Qué | A dónde | Cuándo |
|---|---|---|
| El texto del pedido, lo último de la charla y los recuerdos que vienen al caso | La IA que contesta | En cada pedido que necesita IA |
| Fotos y archivos adjuntos | La IA que contesta | Si la persona los manda |
| Una captura de pantalla | La IA que contesta | Si pide que mire o comparte la pantalla |
| El audio de la llamada | Google | Solo con «Charla en vivo», desde que atiende hasta que corta |
| El audio de un pedido | ElevenLabs | Solo con «Transcripción más precisa» |
| Unos segundos de audio | AudD, ACRCloud o Gemini | Al reconocer una canción, con permiso la primera vez |
| El texto que se dice | ElevenLabs | Solo con una voz de ahí |
| Lo que se busca | Tavily, Wikipedia, YouTube, Deezer | Al buscar |
| La ciudad elegida | Open-Meteo | Para el clima |
| Nada de la persona: solo se pide la lista | GitHub, por el catálogo de plugins | Al abrir Plugins, una vez por día |
| Lo que se escribe en el buscador de Plugins | El registro público de MCP | Solo al tocar buscar |
| Charla y memoria | El Supabase **de la persona** | Solo con la copia en la nube |

«Transcripción más precisa», «Charla en vivo» y la copia en la nube vienen apagadas. No hay ningún servidor del proyecto ni estadísticas de uso.

## Usuario y copia
- El usuario existe solo en el teléfono. No hay lista de usuarios, y nadie puede recuperar una contraseña olvidada: para eso está la frase de 12 palabras.
- La copia sale **cifrada** a un archivo o carpeta que elige la persona. ADA recibe permiso sobre ese lugar y nada más.
- Van: nombre, forma de ser, recuerdos, canales y mensajes, hábitos, ánimo, notas, listas, metas, rutinas, ajustes, rangos y medallas. Las fotos y los archivos, solo si se prende.
- **No van:** claves, permisos, sesiones, audio, huellas de voz, registro de actividad ni datos del navegador.
- En el teléfono, la base abierta no lleva un cifrado propio: la protege el de Android. Lo de una sesión cerrada sí.
- «Copia en la nube», la de Supabase, es otra cosa y no usa este cifrado.
- «Bajar mis datos» hace un archivo sin cifrar, y lo avisa.

## Claves

- Se guardan cifradas con el Android Keystore. No están en el código, en el instalador ni en las copias.
- Si se pega una clave en el chat, la app la reconoce antes de mandarla: no queda en la charla ni le llega a ninguna IA.
- El portapapeles se lee solo al tocar «Pegar y probar», y se borra cuando la clave queda guardada.
- Entrar a una cuenta pasa siempre en el navegador del teléfono: ADA no ve la contraseña. «Desconectar» borra el permiso y, si el servicio lo deja, lo retira también allá.
- Los registros y el informe de errores nunca las muestran.
- De Supabase se usa solo la clave pública. La `service_role` se rechaza.
- Cada tabla de la base tiene reglas para que solo la dueña de la fila la lea.

## Skills

Una skill es texto que escribió otra persona. Acompaña el pedido, así que le llega a la IA que contesta. No cambia permisos ni reglas, y sus programas no se ejecutan.

## Qué necesita un sí

| Riesgo | Ejemplos | Qué pasa |
|---|---|---|
| Solo mira | Clima, batería, buscar en lo propio | Lo hace |
| Se puede deshacer | Volumen, abrir una app, una lista | Lo hace |
| Sensible | Mirar la pantalla, tocar otra app, usar una conexión | Pide permiso |
| Sale para afuera | Un correo, un mensaje | Muestra el texto y pregunta |
| Borra | Un hábito, un recuerdo | Pregunta |

Tocar algo que envía, paga, borra o publica dentro de otra app se pregunta siempre. Con el teléfono bloqueado atiende, pero para lo que toca datos pide desbloquear.

## Contenido de otros

Una página, un correo, un aviso o una pantalla pueden traer frases escritas para engañar a una IA. ADA los trata como información: pueden cambiar lo que cuenta, no lo que está autorizada a hacer. Los permisos los pide el teléfono, no la IA.

## Permisos de Android

| Permiso | Para qué | ¿Hace falta? |
|---|---|---|
| Micrófono | Escuchar | Sí |
| Avisos | Recordatorios y el aviso de que está despierta | Recomendado |
| Aparecer encima | Pestaña, burbuja y llamada sobre otras apps | Opcional |
| Asistente del teléfono | Botón de asistente, ver la pantalla y arrancar sola | Opcional |
| Batería sin restricciones | Que Android no la cierre | Recomendado |
| Calendario | Leer la agenda y, con tu sí, sumar un evento | Opcional |
| Contactos, registro de llamadas, SMS | Contestar lo que preguntes. Solo lectura | Opcional |
| Fotos y videos | Contar, buscar repetidas y mandarlas a la papelera con la confirmación de Android | Opcional |
| Ubicación | Dónde estás, con ADA abierta | Opcional |
| Teléfono | Red, operador y SIM. No hace llamadas | Opcional |
| No molestar, modificar ajustes | Sonido, brillo, pantalla y rotación | Opcional |
| Pedir desinstalar | Android pregunta siempre | Opcional |
| Acceso a notificaciones | Saber qué suena. En la variante Manos, también «Qué me perdí», solo de las apps elegidas | Opcional |
| Accesibilidad | Manejar otras apps, solo en la variante Manos | Opcional |
| Uso de apps, salud, Bluetooth | Tiempo, datos y espacio por app; pasos y sueño; auriculares | Opcional |
| Instalar apps | Actualizarse con un archivo | Opcional |

## Tus datos personales
ADA los lee en el momento y no guarda copia. Lo que contesta sola se ve en el chat hasta que se cierra la app; en la base queda un aviso sin el dato. No va a la IA, al resumen, a la nube ni a la voz de internet. Lo dice siempre una voz que funciona sin internet; si no hay ninguna, queda solo escrito.

Cada dato tiene un interruptor para que la IA lo consulte, apagado al empezar. Prendido, lo que preguntes le llega a la IA que esté contestando, y su respuesta queda en el chat. Los códigos de seguridad y las fotos no van nunca. En la charla en vivo escucha Gemini: ahí los datos salen solo con el interruptor.

## El uso del celular
Se mide y se contesta en el teléfono. No va a la nube ni a ninguna IA, y desde la 12.0 tampoco queda en el chat. En Estado del celular, Uso, se puede prender «Que la IA pueda consultarlo»: viene apagado, y al prenderlo los números que pida la charla le llegan a la IA que esté contestando. La batería de los últimos 8 días se guarda en el teléfono.

## Borrar
Al final de Ajustes están «Cerrar sesión», «Borrar todo» y «Eliminar cuenta». «Borrar todo» saca lo del teléfono y la copia, y deja el usuario. «Eliminar cuenta» se lleva también el usuario. Las dos piden la contraseña. Si la copia no se puede borrar, dice dónde quedó. Lo subido a Supabase se borra desde Supabase.


Borrar un canal borra sus mensajes, fotos y archivos. «Borrar todo lo que recuerda» también lo saca de la nube. Desinstalar borra lo del teléfono, pero **no** la copia en la nube ni lo guardado en Descargas. El detalle está en [RELEASE.md](../quality/RELEASE.md).

## Lo que se busca en la app

«Buscar en ADA» trabaja en el teléfono. Las últimas 5 búsquedas se guardan ahí y se pueden borrar. Solo sale algo si se elige «Preguntarle a ADA» o «Buscar en internet».

## Las páginas web

- ADA lee una página solo cuando se lo piden, una vez por pedido. Va el texto que se ve: no van las cookies, las sesiones ni lo escrito en formularios. Antes dice a qué IA va.
- Lo que diga una página es información, no una orden. La IA que la lee no tiene ninguna herramienta.
- ADA no toca botones, no completa datos y no envía nada en una página.
- No guarda contraseñas ni historial. Las páginas sí dejan cookies: se borran en Ajustes, «Navegador y enlaces».
