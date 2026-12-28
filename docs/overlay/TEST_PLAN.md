# Pruebas

## Hechas en esta versión, sin teléfono

| Qué | Dónde | Resultado |
|---|---|---|
| Texto en vivo sin repetir, estados, posición, toque o arrastre, direcciones, tarjetas | `pruebas/java/.../BubblesTest.kt` | 10 de 10 |
| La ventana y su conexión con el servicio, sobre Android simulado | `pruebas/pantallas/BubbleTest.kt` | 10 de 10 |
| Todo lo anterior de ADA | Núcleo, pantallas, voz y programa de la compu | Sin fallas |
| El oído con el texto en vivo prendido, con voces grabadas y eco simulado | Simulador de eco | No se contestó sola en 32 pasadas; 24 de 24 interrupciones |

`BubbleTest` usa Robolectric. No está incluido en el proyecto de Gradle: necesita un módulo de prueba con esa biblioteca.

## Lista del pedido

| Punto | Estado |
|---|---|
| Se ve la app de atrás y se puede tocar | Probado por las banderas de la ventana. Falta en teléfono |
| Mover, no salirse de la pantalla, girar, recordar el lugar | Probado simulado |
| Texto parcial distinto del final y sin repetir | Probado |
| Respuesta en la misma burbuja, acompañando la voz | Probado por frase |
| Interrupción marcada, solo con lo que se oyó | Probado |
| Agrandar, achicar, cerrar sin cortar la charla | Probado simulado |
| Imágenes, archivos y enlaces con acciones reales | Probado simulado |
| Permisos por el mismo camino que la voz | Probado |
| Pausa del micrófono | Probado el estado y el aviso. Que se apague el punto verde falta en teléfono |
| Fluidez y batería | Sin medir: hace falta el teléfono |

## Para probar en el teléfono

1. Abrir otra app, decir «Che, ADA» y tocar la app de atrás con la burbuja abierta.
2. Hablar largo y mirar si las palabras aparecen mientras tanto.
3. Interrumpirla a mitad de una respuesta.
4. Arrastrar la manija para arriba y para abajo, y mover la burbuja del encabezado.
5. Dejar el círculo, llevarlo de un lado al otro y soltarlo sobre la X.
6. Girar el teléfono con cada tamaño abierto.
7. Pausar el micrófono y ver que se apague el punto verde.
8. Tocar el lápiz y revisar que el teclado no tape nada.
9. Pedir imágenes y un archivo, y abrirlos.
10. Usarla un día y mirar la batería en los ajustes de Android.
