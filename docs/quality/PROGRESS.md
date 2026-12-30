# Avance

Numeración del plan maestro. Antes se había anotado la fase 1 como terminada sin estarlo, y los urgentes como «fase 2»: son partes de la 3 y la 4.

| Fase | Estado |
|---|---|
| 0 · Diagnóstico | Terminada |
| 1 · Banco de pruebas | Terminada en esta computadora. Batería y consumo real: solo en el teléfono |
| 2 · Oído | Mejorado en la 4.1. Falta probar en teléfonos y con voces de personas |
| 3 · Conversación | Terminada en esta computadora (4.0, 4.3 a 4.6). Falta probar con IA reales y en el teléfono |
| 4 · Memoria | Terminada en esta computadora (4.0 y 4.7). Falta el teléfono y charlas reales |
| 5 · Personalidad | Terminada en esta computadora (4.8). Falta oírla en el teléfono, con IA reales |
| 6 · Todo junto | Sin empezar |
| 7 · Versión final | Sin empezar |

## Fase 1 · Banco de pruebas
`pruebas/correr.sh` corre todo desde el proyecto: `nucleo`, `pantallas`, `compu` y, aparte, `oido`. Cada archivo de prueba levanta su servidor de mentira en un puerto libre, así que corren tres a la vez. La que falla se repite sola una vez y, si pasa, queda dicha como intermitente. La despedida y el saludo de la llamada en vivo fallaban a veces porque la prueba espiaba un estado que dura un instante: ahora anotan por dónde pasó. Intermitente conocida: `CharlasTest.interrumpir`.

## Urgentes (partes de las fases 3 y 4)

| | Antes (3.9) | Ahora (4.0) |
|---|---|---|
| Mensajes anteriores que recibe Groq en una charla de 40 | 0 | 40 |
| Fichas fijas por pedido a Groq (instrucciones y herramientas) | 7.310 a 9.122 | unas 1.560 |
| Pedidos a la IA paga sin elegirla | 1 por cada falla de las gratis | 0 |
| Olvidar «Ana», con cuatro datos guardados | borraba tres | borra uno |
| «No le gusta el mate» después de «Le gusta el mate» | se perdía | reemplaza |
| La misma IA manda dos veces lo mismo | 2 envíos | 1 |
| Pedidos que traen su herramienta de entrada | — | 54 de 54; antes de ajustar, 50 de 54 |

Las frases de la última fila las escribimos nosotros: en el uso real va a haber otras, y para esas está `otras_herramientas`.

## Fase 2 · Oído

540 transcripciones guardadas del reconocedor (`pruebas/muestras/oido.tsv`). Voces de computadora. «Nuevo» se generó con las reglas ya escritas; después se ajustó una vez para no confundir cuentos con órdenes.

| Palabras mal | Antes (4.0) | Ahora (4.1) |
|---|---|---|
| Órdenes, ajuste | 22,5 % | 10,9 % |
| Órdenes, segundo conjunto | 14,9 % | 10,7 % |
| Órdenes, nuevo | 19,1 % | 14,7 % |
| No son órdenes, nuevo | 6,5 % | 6,8 % |
| Órdenes que se cumplen sin IA | 48 de 86 | 69 de 86 |

De 18 cuentos escritos al final, tocó 3; después se agregó «su» a lo que indica un cuento.

La meta del diagnóstico era bajar las órdenes de 15 %: se cumple en limpio. Con ruido siguen en 20,2 %.

| Escucha (`MedirEscuchaTest`, audio grabado) | 4.1 | 4.2 |
|---|---|---|
| La llamaron y contestó, sin aprender la voz | 37 de 48 | 41 de 48 |
| Se despertó sola | 0 de 66 frases | 0 de 66 |
| Se calló al hablarle encima, con el eco sacado | sin medir | 24 de 25 |
| Se calló al hablarle encima, con su voz mezclada | 17 de 25 sin el filtro | 16 de 25 |
| Se calló por su propia voz | sin medir así | 0 de 15 |

Pendiente: «Pará» sola cuando su voz se mezcla en el micrófono (0 de 5), gente hablando fuerte cerca (una de cada tres palabras mal) y nombres propios. Falta todo en teléfono y con voces de personas.

## Fase 3 · Conversación

| | Antes (4.2) | Ahora (4.3) |
|---|---|---|
| Instrucciones al escribirle | las de voz: «se lee en voz alta tal cual» | propias |
| «Listo» sin haberlo hecho | pasaba sin control | se corrige o se reconoce |
| Frases nuevas con un «listo» falso que nota | 0 de 15 | 11 de 15 con las reglas recién escritas; 15 de 15 después de ajustarlas con esas mismas |
| Respuestas verdaderas que acusa de más | — | 0 de 15 |
| Fichas de las instrucciones, voz / escrito | 3.187 | 3.187 / 2.961 |

Las frases las escribimos nosotros y la IA de las pruebas es de mentira: cuánto mejora con las IA de verdad se ve en el teléfono.

### El hilo de la charla (4.5)

| | 4.4 | 4.5 |
|---|---|---|
| «Explicame eso» después de 25.000 letras, con Groq | llegaba sin nada de lo anterior | llega el principio y el final |
| El resumen se llevaba lo último que se dijeron | sí, si fue largo | nunca |
| Una respuesta enorme trababa el resumen | sí | no |
| Búsqueda en charlas, frases nuevas: encuentra | 2 de 10 | 8 de 10 |
| Búsqueda en charlas, frases nuevas: trae de más | 2 de 10 | 3 de 10 |

Se mide lo que le llega a la IA, no cómo contesta.

### Qué IA, cuánto gasta y nada dos veces (4.6)

Fichas estimadas por el largo de lo que se manda, con las instrucciones reales y 39 herramientas. Se repite con `CostoTest`.

| Pedido | Pedidos a la IA | Fichas con Groq | Fichas con las demás |
|---|---|---|---|
| Charla corta | 1 | 1.247 | 8.020 |
| Una acción | 2 | 2.791 | 16.102 |
| «Listo» falso que se corrige | 3 | 4.368 | 24.333 |
| Explicación larga | 1 | ya no va a Groq | 8.037 |
| La primera tarda y se le pregunta a otra | 2 | | |
| De fondo, para conocerte | 1 cada 8 mensajes tuyos | | |

| | 4.5 | 4.6 |
|---|---|---|
| Lugar para contestar una explicación larga, con Groq primero | 1.024 | 4.096 |
| Pedidos a la IA paga en 240 combinaciones de fallas sin elegirla | 0 | 0 |
| Correo o app que recibió el pedido y no confirmó | «Probá de nuevo» | «Fijate si salió», y no se repite |
| Se corta después de haber hecho algo | «Pedímelo de nuevo» | avisa que ya lo hizo |
| Interrumpir la charla en vivo mientras hace algo | podía repetirse | se hace una vez |

`UNVERIFIED`: si la cuenta de Google, Groq o Cloudflare tiene un medio de pago activado, ADA no puede saberlo. El cupo gratis de cada una lo decide el servicio y puede cambiar.

Pendiente para cerrar en el teléfono: IA reales, Gemini Live real y voces de personas.

## Fase 4 · Memoria

| | 4.6 | 4.7 |
|---|---|---|
| Recuerdos, preguntados con otras palabras (grupo de ajuste) | 5 de 15 | 14 de 15 |
| Recuerdos, grupo reservado | 4 de 15 | 13 de 15 |
| Charlas viejas, grupo de ajuste | 0 de 15 | 13 de 15 |
| Charlas viejas, grupo reservado | 0 de 15 | 9 de 15 |
| Preguntas sobre algo que nunca se dijo: trae algo igual | sin medir | 0 de 8 |
| Datos buenos que guarda al releer | sin medir | 8 de 8 |
| Datos malos que deja pasar (suposiciones, chistes, textos ajenos) | sin control | 0 de 10 |
| Fecha, origen y versión anterior | no | sí |
| Lo olvidado puede volver al releer la charla | sí | no |
| «Recordar» acepta contraseñas | sí | no |

Se buscó entre 300 datos de relleno, con lugar para 700 letras. Las preguntas, los datos y la lista de asuntos los escribimos nosotros: el grupo reservado se escribió antes que la lista y no se usó para ajustarla, pero no reemplaza preguntas reales. Las frases de guardar sí se usaron para ajustar.

## Fase 5 · Personalidad (4.8)

| Qué | Antes | Ahora |
|---|---|---|
| Preferencias dichas con claridad que se cumplen sin depender de la IA | 0 | 13 de 13 (ajuste), 9 de 12 y 10 de 10 (reservados, primera corrida) |
| Frases parecidas que guarda por error | no aplica | 0 de 16 (ajuste), 1 de 12 y 0 de 12 (reservados, primera corrida); después de corregir, 0 |
| Muletillas de arranque y cierre que saca bien | solo «a ver», «mmm», «eh» | 9 de 9 (ajuste), 8 de 8 y 6 de 6 (reservados) |
| Respuestas buenas que toca de más | no aplica | 0 de 15 (ajuste), 1 de 7 y 1 de 11 (reservados, primera corrida); después de corregir, 0 |
| Letras que retiene antes de mostrar | 0 | 4 de media, 8 como mucho |
| Tamaño de las instrucciones (fichas): voz / escrito / corta voz / corta escrito | 3187 / 2961 / 490 / 511 | 3210 / 3092 / 512 / 523 |

- Los dos grupos reservados encontraron errores que se corrigieron, así que ya no son reservados: para medir de nuevo hacen falta frases nuevas.
- Todas las frases las escribimos nosotros. **Cómo suena con las IA de verdad no está medido**: se escucha en el teléfono.

## Fase 6 · Todo junto (4.9)

La lista función por función está en [REGRESSION.md](REGRESSION.md). `IntegraTest` cruza partes que antes se probaban por separado.

| Defecto que apareció al cruzarlas | Antes | Ahora |
|---|---|---|
| El largo pedido hablando, al recuperar la copia | se perdía | vuelve |
| Copia con «sin chistes» sobre un teléfono con «con humor» | quedaban las dos | queda la de acá |
| Preferencia anotada por la IA y después la contraria | quedaban las dos | la nueva reemplaza |
| Algo olvidado, al volver a entrar a la nube | volvía | no vuelve |
| Subir desde la base 1 o 2 (versiones 1.x) | la app no abría | sube con todo |
| Voz de Android que no arranca | 6 s de espera, dos veces por frase | 6 s en total desde que abre |
| Preferencia sin internet | la guardaba y decía «No tengo conexión» | la guarda y lo confirma |

- El oído se volvió a medir entero: con ruido blanco, 17,9 % de palabras mal contra 16,8 % en la fase 0. Es el costo del filtro de graves, ya anotado en la 4.2; no cambió nada desde entonces.
- **Sin medir:** batería, memoria y calor. Las IA, Gemini y Supabase son simulados.
- Suite completa de la 4.9: 349 de núcleo sin fallas (3 salteadas); 152 de pantalla con 1 falla, `NewTest.equipos` («se anota»), que pasó al repetirla sola y 3 de 3 con otras a la vez. Causa sin confirmar: puede ser la espera de 3 y 6 segundos entre intentos contra los 9 que da la prueba. Mini 4.8 → 4.9 comprobada, 3 de 3.

## 5.0 · Cuatro pedidos de uso diario

`MedirLlamadosTest`: el oído de verdad con tres voces de computadora; el pedido va de corrido o con pausas de 0,25, 0,4 y 0,6 s. Antes = 4.9.

| Frases | | Directo al pedido | Saludó antes | No la oyó o entendió mal | Espera después del pedido |
|---|---|---|---|---|---|
| De ajuste (105) | antes | 27 | 40 | 38 | 1,28 s |
| | ahora | 73 | 0 | 32 | 0,93 s |
| Reservadas (90) | antes | 34 | 20 | 36 | 1,28 s |
| | ahora | 59 | 0 | 31 | 0,96 s |

- La primera corrida reservada dio 56; después se agregó la regla del nombre entre comas mirando esas frases, así que ya no son reservadas.
- Lo que queda mal es casi todo de una de las tres voces, que pronuncia mal «ADA». Con una persona hay que probarlo en el teléfono.
- Solo el llamado: contesta los mismos que antes, a los 0,76 s en vez de 0,46 s.
- No se despierta sola en 66 frases que no la nombran.
- Al cambiar el volumen apareció un defecto propio: para reconocer una canción empezaba a grabar con la música todavía baja. Corregido.
- Suite de la 5.0: 350 de núcleo (3 salteadas) y 159 de pantalla (5 salteadas), sin fallas. Oído con voces de computadora, sin fallas. Mini 2,12 MB sobre la 4.9.
- **Sin probar:** WhatsApp, llamadas y otros asistentes reales, y la voz real de Gemini. El micrófono compartido está probado con el Android simulado.

## Fase 7 · Release controlado

La app no cambió: sigue siendo la 5.0. Android simulado = Android 14 x86 con emulador, sin micrófono ni servicios de Samsung.

| Punto del plan | Resultado |
|---|---|
| Changelog | `CHANGELOG.md`, con lo que estaba repartido en `LEEME.md` |
| Migraciones | [MIGRATIONS.md](MIGRATIONS.md) |
| Modelos y licencias | [MODELS.md](MODELS.md); quedan puntos `UNVERIFIED` |
| Instalación limpia | Android simulado: instala, abre en los permisos; con permisos, el servicio de escucha queda en primer plano |
| Actualizar | Android simulado, 4.9 → candidata: charlas, resumen, recuerdos y hábitos intactos. Con datos escritos por la 4.0 y la 4.9 (Robolectric): todo se lee y se puede seguir escribiendo |
| Recuperar una copia | archivos cifrados hechos por la 4.0 y la 4.9: vuelve todo; con otra clave o cortados, se rechazan y no cambia nada |
| Borrar datos | `BorradoTest`: lo borrado no aparece en ningún archivo. En el Android simulado, borrar datos y desinstalar no dejan nada |
| Instalador reproducible | mismo commit, carpetas distintas: mismo SHA-256 |
| Volver atrás | 5.0 → 4.9 como mini de 2,11 MB, comprobada byte por byte. En el Android simulado, de la candidata a la 4.9 con los datos intactos |

- La candidata del Android simulado era la 5.0 más un borrado con ceros en la base, que después se sacó: Android ya lo hace (`secure_delete` = 1).
- Había dos causas de que el instalador no fuera reproducible: la nota del commit y una lista de bibliotecas cifrada para Google Play. Se sacaron las dos.
- La 5.0 rearmada tiene el mismo contenido que la entregada, salvo la nota del commit.
- **Sin probar:** nada de esto se hizo en el teléfono de uso. Tampoco la pantalla de Android que confirma la instalación, el Bloqueador automático de Samsung ni un Supabase real.
- Suite completa: 350 de núcleo (3 salteadas) y 165 de pantalla (8 salteadas: las de voz real y las de salto, que corren aparte), sin fallas. El oído no se volvió a medir porque el código de la app no cambió.

## 5.1 · Enlaces, fuentes, archivos y contestar deslizando
- Pedido por la persona después del plan. Detalle en `CHANGELOG.md`.
- Suite: 361 de núcleo (3 salteadas) y 173 de pantalla (8 salteadas), sin fallas. Datos de la 5.0 leídos por la 5.1 y al revés. Mini 2,15 MB sobre la 5.0; vuelta a la 5.0 armada con el número 51.
- Defecto propio encontrado al probar: si Gemini mandaba el audio antes que la transcripción, después de elegir un mensaje se perdía el principio de la respuesta. Corregido.
- **Sin probar:** el teléfono de uso, páginas reales, los íconos de las apps instaladas y Gemini real.
