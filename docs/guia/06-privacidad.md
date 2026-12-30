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
| Charla y memoria | El Supabase **de la persona** | Solo con la copia en la nube |

«Transcripción más precisa», «Charla en vivo» y la copia en la nube vienen apagadas. No hay ningún servidor del proyecto ni estadísticas de uso.

## Claves

- Se guardan cifradas con el Android Keystore. No están en el código, en el instalador ni en las copias.
- Si se pega una clave en el chat, la app la reconoce antes de mandarla: no queda en la charla ni le llega a ninguna IA.
- Los registros y el informe de errores nunca las muestran.
- De Supabase se usa solo la clave pública. La `service_role` se rechaza.
- Cada tabla de la base tiene reglas para que solo la dueña de la fila la lea.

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
| Calendario | Leer la agenda | Opcional |
| Acceso a notificaciones | Saber qué suena. En la variante Manos, también «Qué me perdí», solo de las apps elegidas | Opcional |
| Accesibilidad | Manejar otras apps, solo en la variante Manos | Opcional |
| Uso de apps, salud, Bluetooth | Estado del teléfono, pasos y sueño, auriculares | Opcional |
| Instalar apps | Actualizarse con un archivo | Opcional |

## Borrar

Borrar una charla borra sus mensajes, fotos y archivos. «Borrar todo lo que recuerda» también lo saca de la nube. Desinstalar borra lo del teléfono, pero **no** la copia en la nube ni lo guardado en Descargas. El detalle está en [RELEASE.md](../quality/RELEASE.md).
