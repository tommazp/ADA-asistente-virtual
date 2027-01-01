# 7. Cómo está hecha

## Con qué

Kotlin nativo, sin AndroidX, sin Compose y sin Room: las pantallas se arman a mano con vistas de Android. La única biblioteca es [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), para el oído y las voces. El programa para la computadora está en Go, sin dependencias.

Menos dependencias significa un instalador que se puede revisar entero y una actualización que pesa cerca de 2 MB.

## Las dos capas

- **`core/`** decide y no conoce Android. Se compila y se prueba en una computadora en segundos.
- **Lo demás** habla con Android: micrófono, ventanas, base de datos, permisos.

```mermaid
flowchart TD
  MIC[Micrófono] --> ECHO[Echo] --> NEAR[Near] --> LIS[Listener] --> REC[Recognizer] --> SVC[AdaService]
  SVC -->|orden conocida| FAST[Fast · Offline · Micro] --> PHONE[Phone: acciones]
  SVC -->|lo demás| ROUTER[Router] --> IA[Las IA]
  ROUTER --> PHONE
  ROUTER --> CUT[SentenceCutter] --> VOICE[Voice] --> OUT[Parlante]
  MIC -->|en vivo, opcional| VIVO[Vivo · Live] --> PHONE
  PHONE --> CAPS[Caps: riesgo y permiso]
  PHONE --> LOG[Rastro: actividad]
  OUT -.-> ECHO
  SVC --> STATE[State] --> UI[App · pestaña · widgets]
```

## Las piezas

### El servicio
| Archivo | Qué hace |
|---|---|
| `AdaService.kt` | Une todo. Único dueño del micrófono, la llamada y la voz |
| `State.kt` | El estado que leen las pantallas; avisa cuando cambia |
| `Assistant.kt` | ADA como asistente del teléfono, y el arranque |
| `Dormida.kt` | Espera el desbloqueo después de reiniciar, sin escuchar |

### Oído y conversación
| Archivo | Qué hace |
|---|---|
| `core/Listener.kt` | Detecta voz, final de frase e interrupciones |
| `core/Echo.kt`, `core/Played.kt` | Restan la voz de ADA de lo que entra |
| `core/Near.kt`, `core/Who.kt` | Cercanía y voz de la persona |
| `core/Wake.kt`, `core/Calls.kt`, `core/VoicePrint.kt` | Reconocer que la llaman |
| `core/Ear.kt`, `core/Voseo.kt` | Corrigen lo que se transcribe mal |
| `core/Bye.kt`, `core/Turno.kt` | Despedidas, silencio y ritmo de cada persona |
| `core/Fast.kt` | Órdenes que no necesitan IA |
| `core/Hushed.kt` | Qué acciones se hacen calladas y cómo salieron |
| `Recognizer.kt` | El reconocimiento con sherpa-onnx |
| `Vivo.kt`, `core/Live.kt`, `core/WebSocket.kt` | La charla con Gemini Live |

### Voz
| Archivo | Qué hace |
|---|---|
| `Voice.kt` | Cola de frases, reproducción y volumen de las otras apps |
| `Speaker.kt`, `core/Packs.kt` | Voces descargadas |
| `core/ElevenLabs.kt` | Voz por internet |
| `core/Pauses.kt`, `core/Runway.kt` | Que hable de corrido |

### Inteligencia
| Archivo | Qué hace |
|---|---|
| `Mind.kt` | Junta las IA, la charla y la memoria |
| `core/llm/Router.kt` | Elige quién contesta y cambia si falla |
| `core/llm/OpenAiCompat.kt`, `Wire.kt`, `core/Claude.kt` | Hablan con cada servicio |
| `core/llm/Cooldowns.kt`, `Quota.kt`, `Speed.kt` | Descansos, cupo y velocidad |
| `core/llm/History.kt` | Recorta y resume la charla |
| `core/Canales.kt`, `core/Temas.kt`, `core/Hilo.kt` | Canales, temas, a qué contesta cada mensaje y fechas |
| `HistoryDb.kt`, `Salas.kt`, `Charla.kt` | La base, el menú de canales y la charla por tramos |
| `core/Prompt.kt`, `core/Style.kt` | Cómo es ADA y qué largo y forma lleva cada respuesta |
| `core/Honest.kt` | Que no afirme lo que no hizo |
| `core/Facts.kt`, `core/Memory.kt`, `core/Bond.kt` | Recuerdos y personalidad |

### Acciones
| Archivo | Qué hace |
|---|---|
| `Phone.kt` | Las herramientas: las define y las ejecuta |
| `core/Caps.kt` | Riesgo, permisos y costo de cada una |
| `core/Boss.kt`, `Planes.kt` | Planes de varios pasos |
| `core/Trail.kt`, `TrailDb.kt` | Registro de actividad |
| `Butler.kt`, `Shelf.kt`, `Book.kt` | Recordatorios, listas, notas y hábitos |
| `Hands.kt`, `Eyes.kt` | Tocar otras apps y mirar la pantalla |
| `core/Docs.kt`, `core/Make.kt` | Leer y crear archivos |
| `core/Mail.kt`, `core/Mcp.kt` | Correo y apps conectadas |

### Pantallas
| Archivo | Qué hace |
|---|---|
| `MainActivity.kt`, `Drawer.kt`, `Ajustes.kt` | La app, el menú y los ajustes |
| `Llamada.kt`, `Halo.kt`, `UnlockActivity.kt` | La llamada, adentro, afuera y con el teléfono bloqueado |
| `Isla.kt`, `Bubble.kt`, `core/Riel.kt` | La pestaña del costado y la burbuja |
| `Respuesta.kt`, `core/Dyn.kt` | Las respuestas que se dibujan |
| `Widgets.kt`, `Tableros.kt` | Los widgets |

### Fuera de la app
| Carpeta | Qué hay |
|---|---|
| `compu/` | El programa para Windows, en Go |
| `supabase/schema.sql` | Las tablas de la copia, los equipos y el puente |
| `pruebas/` | Pruebas y servidor de mentira |
| `herramientas/`, `scripts/dev/` | Modelos, instalador, actualización chica y prueba en un teléfono |

## Dónde se guardan los datos

| Archivo | Qué tiene |
|---|---|
| `charla.db` | Charlas, mensajes y qué se dijo hablando |
| `mesa.json` | Recordatorios, rutinas, listas, notas y metas |
| `actividad.db` | Lo que hizo y los planes |
| `indice.db` | El índice de búsqueda; se puede borrar y se rehace |
| `reuniones/` | Un archivo por reunión, sin el audio |
| Preferencias | Ajustes y, cifradas, las claves |

Una versión nueva no puede romper lo guardado por la anterior. Qué cambió en cada una: [MIGRATIONS.md](../quality/MIGRATIONS.md).

## Los equipos

El teléfono y la computadora no se conectan directo. Se dejan mensajes en el Supabase de la persona, cifrados con AES-256-GCM y un código que Supabase no conoce. La base lleva y trae, pero no puede leer ni inventar una orden.

## Decisiones

El porqué de cada elección está en [DECISIONS.md](../quality/DECISIONS.md). Las que más pesan:

- **El oído va adentro del teléfono**, por privacidad y porque anda sin internet.
- **Router propio** en vez de un servicio intermedio: no suma costo ni otra empresa que vea la charla.
- **Reglas antes que IA** para lo cotidiano: es más rápido, gratis y siempre igual.
- **Los permisos se controlan en el código**, no en las instrucciones a la IA.
- **La llamada la termina la persona**, no el silencio.
