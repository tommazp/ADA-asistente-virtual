# 3. La llamada y la voz

## Dos maneras de conversar

| | Clásica | En vivo |
|---|---|---|
| Cómo funciona | El teléfono pasa la voz a texto, una IA contesta y otra pieza lo dice | El audio va y vuelve directo con Gemini Live |
| Audio que sale del teléfono | Ninguno, salvo una opción apagada de entrada | El de la llamada, solo desde que atiende hasta que corta |
| De entrada | Prendida | Apagada; antes explica qué se manda |
| Si falla | Cambia de IA o de voz | Sigue la Clásica en la misma llamada |

Las acciones, los permisos y las reglas son las mismas en las dos.

## De la voz a la respuesta

```
micrófono → Echo (resta la voz de ADA) → Near (¿está cerca?) → Listener (¿terminó?) → transcripción
          → ¿es una orden conocida? ── sí → se hace al toque, sin IA
                                     └ no → Router elige una IA → frases → voz → parlante
```

1. **Llamarla.** Reconoce los llamados de fábrica y los que se le enseñan. Compara el sonido y también lo que se entendió.
2. **No escucharse a sí misma.** Guarda qué salió por el parlante y a qué hora, y lo resta de lo que entra por el micrófono.
3. **Saber quién habla.** Aprende la voz de la persona y con qué fuerza llega, para dejar afuera canciones, videos y a otra gente.
4. **Órdenes al toque.** Música, volumen, linterna, alarmas, abrir apps y otras no pasan por ninguna IA.
5. **Hablar mientras piensa.** Empieza con la primera frase y sigue armando las demás.

## Dejar terminar

No hay un silencio fijo. ADA mira cómo quedó la frase:

| Cómo quedó | Cuánto espera |
|---|---|
| Orden completa que no puede seguir («pausá») | Casi nada |
| Parece completa | Alrededor de 1,2 s |
| Le falta algo («y…», «porque…», una lista, «poné música de…») | De 2 a 2,5 s |

Se ajusta sola si le contestó y la persona seguía hablando. También hay una opción en Ajustes.

## Interrumpirla

Hablándole encima se calla y escucha. Con un «ajá» o un «sí, claro» sigue de largo. «Pará» y «esperá» la callan sin cortar la llamada. Si se calló por nada, retoma desde la frase que quedó.

En la charla queda guardado hasta dónde se la llegó a oír, así la IA sabe qué parte no escuchó la persona.

## Terminar la llamada

El silencio no la corta. Termina al decir «chau», «gracias, ADA», «cortá» o «dejá de escuchar», o al tocar cortar. En vivo, si nadie habla suelta la conexión para no gastar cupo y la retoma cuando se le vuelve a hablar.

Si entra una llamada de teléfono u otra app graba, ADA se calla, suelta el micrófono y sigue después.

## La música

Lo que suena en otras apps baja solo mientras se oye la voz de ADA y vuelve apenas termina, se la interrumpe o la voz falla. No baja mientras escucha ni mientras piensa.

## Qué dice y qué hace callada

| Situación | Qué hace |
|---|---|
| Se nota solo: música, volumen, linterna, abrir una app | Callada |
| Falló, o quedó por la mitad | Lo dice, corto |
| Necesita permiso o tiene una duda | Pregunta |
| La respuesta es el dato: hora, clima, agenda | Lo dice |
| Equivocarse importa: alarmas, recordatorios, mensajes | Confirma, corto |
| Acción y pregunta juntas | Hace callada y contesta la pregunta |

Esto lo decide la app con el resultado de cada acción, no la IA. Todo queda escrito en la charla.

## El micrófono y el puntito verde

Android muestra un punto verde cuando una app usa el micrófono. No se puede ocultar y ADA no lo intenta. Hay dos maneras de usarla:

- **Siempre atenta**: oye «Che, ADA» todo el tiempo. El punto queda visible.
- **Sin micrófono hasta que te llame**: fuera de la llamada el micrófono está cerrado. «Che, ADA» no funciona y se la llama con un toque desde el botón de asistente, los ajustes rápidos, el widget, la pestaña o el aviso.

Cuando otra app graba o hay una llamada, ADA suelta el micrófono y espera. A veces Android lo deja abierto pero entrega silencio: a los 4 segundos lo pide de nuevo. Si tampoco alcanza, lo dice, y queda en el informe si era otra app o el propio Android. Conviene mirar que el micrófono esté prendido en el panel rápido.

## Voces

- **Descargadas** (de 20 a 126 MB): hablan sin internet ni cupo. Son de Supertonic, Piper y Kokoro.
- **La del teléfono**, que es la de reserva.
- **ElevenLabs**, opcional: se puede crear una voz propia a partir de una descripción.
- **Gemini**, en la charla en vivo.

Las licencias, con lo que falta confirmar, están en [MODELS.md](../quality/MODELS.md).
