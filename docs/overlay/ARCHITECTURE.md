# Cómo está hecha la ventana flotante

## Lo que ya había

- `AdaService` es el único dueño del micrófono, el reconocimiento, la IA y la voz.
- `State` es el estado de ADA. La app y las ventanas lo leen; nadie lo consulta por tiempo, avisa cuando cambia.
- `Halo` dibujaba el reborde y el anillo grande, y el botón «Volver».
- `MainActivity` tiene la charla completa. Sigue igual.

## Lo que se sumó

```
micrófono → Listener ──onHeard──┐
IA ────────── partial, reply ───┤
voz → Voice ──onLine────────────┼→ State ──→ Bubble (dibuja)
permisos ─── asking ────────────┘              │ toques
AdaService ←──────── Bubble.Acts ←─────────────┘
```

| Archivo | Qué hace |
|---|---|
| `core/Bubbles.kt` | Lo que se decide sin Android: `Hearing` (texto firme y provisorio), `Stage` (estados), `Place` (posición), `Finger` (toque o arrastre), `Card` (tarjetas y direcciones válidas), `Follow` (por dónde va la voz) |
| `Bubble.kt` | La ventana: tres formas, gestos, tarjetas, visor de imágenes y corrección |
| `core/Listener.kt` | `onHeard`: lo que se entendió hasta ahora, siempre entero |
| `Voice.kt` | `onLine`: qué frase empieza a sonar |
| `State.kt` | El intercambio de ahora: `hearing`, `talking`, `said`, `reply`, `saying`, `muted` |

`Bubble` no abre ninguna sesión de voz ni de IA. Todo lo que puede pedir está en `Bubble.Acts`: hablar, parar, pausar, contestar, repetir y dejar para después.

## Las tres formas

Es una sola ventana de `WindowManager` que cambia de tamaño.

| Forma | Tamaño | Fondo |
|---|---|---|
| Círculo | 72 dp | Igual |
| Burbuja | Hasta 400 dp de ancho, alto según el contenido | Igual |
| Panel | Hasta 560 dp de ancho, cerca de dos tercios de alto | Oscurecido un 35 % |

La posición se cuenta desde abajo, así que al llegar texto crece hacia arriba y no salta.

## Estados

| Pedido | En pantalla | De dónde sale |
|---|---|---|
| IDLE | En reposo | No hay charla |
| CONNECTING | Preparándome | Está cargando el oído |
| LISTENING | Escuchando | `Phase.LISTENING` |
| USER_SPEAKING | Te oigo | El detector de voz oye a alguien |
| PROCESSING | Procesando, o lo que está haciendo | `Phase.THINKING` |
| SPEAKING | Hablando | `Phase.SPEAKING` |
| INTERRUPTED | Me interrumpiste | La respuesta se cortó |
| SHOWING_CONTENT | Listo | Terminó y queda la respuesta |
| ERROR | Algo falló | La respuesta es un error |
| (agregado) | Micrófono en pausa | La persona lo pausó |
| (agregado) | Espero tu respuesta | Hay una pregunta pendiente |
