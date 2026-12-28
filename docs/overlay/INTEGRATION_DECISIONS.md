# Qué se decidió y por qué

| Tema | Decisión | Lo que se descartó |
|---|---|---|
| Ventana flotante | Una sola ventana de `WindowManager` con vistas comunes (`Bubble.kt`) | Sumar JetOverlay: traía Compose, Lifecycle y SavedState |
| Posición, bordes y rotación | Adaptar los cálculos de JetOverlay (`Place`, en `core/Bubbles.kt`) | Escribirlos de cero |
| Arrastre, imán y X | Seguir a `BubbleView` de expo-floating-bubble-overlay | Usar el módulo entero: es de React Native |
| Texto mientras se habla | El mismo reconocedor que ya usaba ADA, llamado más seguido | Un segundo reconocedor o uno en la nube |
| Texto que se corrige | Cada vuelta reemplaza a la anterior; lo que coincide se marca firme | Ir sumando pedazos, que duplica |
| Tarjetas | Una lista cerrada de tipos (`Card`) armada con datos con forma | Interpretar botones escritos por la IA |
| Permisos | Los botones contestan por el mismo camino que la voz (`typed`) | Un permiso nuevo solo para la ventana |
| Dejar pasar los toques | Ventana chica: lo de afuera nunca la toca | Pantalla completa transparente con zonas |
| Costo en dependencias | Ninguna nueva | — |

## Desvíos del pedido

- **Orden de las fases.** El pedido decía esperar aprobación después de la investigación. Se hizo todo seguido porque así se pidió en el mensaje.
- **Prototipo aparte.** No hubo una app de prueba separada: la ventana se probó sola, con acciones de mentira, antes de conectarla al servicio (`BubbleTest`).
- **Tarjeta de progreso.** Hay progreso en los botones que tardan y en el estado («Buscando…»). No hay barra con porcentaje: ninguna acción de ADA informa uno, y mostrarlo sería inventarlo.
