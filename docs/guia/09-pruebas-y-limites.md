# 9. Pruebas, medidas y límites

## Cómo se prueba

| Tipo | Qué cubre |
|---|---|
| Núcleo, en la computadora | Oído, despedidas, IA, memoria, planes, correo, archivos |
| Pantallas, en un Android simulado (Robolectric) | La app, la llamada, la pestaña, los widgets y el servicio |
| Servidor de mentira | Las IA, la búsqueda, el clima, la música y Supabase, incluidas sus fallas |
| Mediciones con voces sintéticas | Interrupciones, eco y reconocimiento |
| Saltos de versión | Actualizar y volver atrás con datos cargados |
| Programa de la computadora | Pruebas en Go |

En la 12.1 son 682 pruebas del núcleo y 454 de pantalla. De esas, 15 se saltean: necesitan archivos o servicios reales, o son mediciones aparte. Un arreglo lleva primero una prueba que falla y muestra el problema.

El detalle, función por función, está en [TEST_MATRIX.md](../quality/TEST_MATRIX.md).

## Interrupciones en la 7.2

36 interrupciones cortas dichas con tres voces sintéticas, en cada situación:

| Situación | Se calló antes | Se calla ahora | Tiempo típico |
|---|---|---|---|
| Auriculares | 16 | 29 | 0,80 s |
| Parlante bajo | 16 | 30 | 0,84 s |
| Parlante medio | 19 | 31 | 0,84 s |
| Parlante fuerte | 18 | 32 | 0,84 s |

- No se interrumpió sola en ninguna de las situaciones, con 60 segundos hablando en cada una.
- Un «ajá» la calló por error, como mucho, 1 vez de 12.
- La meta era menos de 0,7 s con auriculares y menos de 1 s con parlante. La segunda se cumple; la primera, todavía no.
- Lo que más se le escapa es una sola palabra de menos de 0,3 s.
- Repetida en la 12.1, da lo mismo: 29, 30, 31 y 32 de 36.

## La voz bajada y sus pasos

Con menos pasos la voz se arma antes, pero se entiende peor. Medido en la 12.1 con 40 frases, una voz y el oído de ADA:

| Pasos | Palabras mal entendidas |
|---|---|
| 5, los que usa | 5,8 % |
| 3 | 18,8 % |
| 2 | 48,3 % |

## Lo que no se comprobó

**Las pruebas automáticas no reemplazan un teléfono.** Las medidas salen de una computadora y de voces sintéticas. No están verificados así:

- El parlante, los auriculares Bluetooth y el ruido de un lugar real.
- El consumo de batería de una llamada larga.
- El comportamiento de cada fabricante con las apps en segundo plano.
- Los servicios reales, que pueden cambiar sus modelos, cupos y reglas.

## Límites conocidos

- La música de otras apps no se resta del micrófono. Con volumen alto cuesta más oír a la persona.
- Si Android cierra el servicio y ADA no es la asistente elegida, hace falta un toque para volver a prenderla.
- El botón de los auriculares la llama solo si esos auriculares mandan la orden de asistente.
- En una pantalla protegida, como la de un banco, no puede mirar.
- Los planes avanzan con la app o el servicio en marcha. Si se cierra, esperan.
- Las IA gratis tienen cupo. Sin cupo ni internet, queda lo simple.
