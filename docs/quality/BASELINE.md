# Línea base de calidad · Fase 0

Diagnóstico de ADA 3.9 antes de cambiar nada. En esta fase no se tocó código del producto.

- **Rama:** `calidad/fase-0-diagnostico`, sobre `d212785` (`main`).
- **Fecha:** 28/12/2026.
- **Dónde se midió:** Linux x86-64, 4 núcleos. **No se probó en un teléfono real, ni contra Gemini Live ni otros servicios reales.** Los tiempos no son los del teléfono.
- **Tokens:** estimados como letras ÷ 3,5, igual que hace la app.

## 1. Compilación y pruebas

| Qué | Resultado |
|---|---|
| `assembleDebug` desde un clon limpio | Bien, 237,8 MB |
| `assembleRelease` desde un clon limpio | Bien, 209,6 MB (firmado con la clave de debug: la real no está en el repo) |
| `lintDebug` | **Falla**: 4 errores, 221 avisos |
| Pruebas del núcleo | 274: 273 pasan, 1 salteada, 0 fallas |
| Pruebas de pantalla (Robolectric) | 124: 123 pasan siempre, **1 intermitente** |
| `compu` (Go) | `go vet` limpio, `go test` pasa |
| Integración continua, detekt, R8 | No hay |

**Intermitente:** `CharlasTest.interrumpir` falló 1 vez de 4. La falla fue con otra batería corriendo a la vez; sola pasó 3 de 3. Lo que se dijo mientras ADA pensaba no quedó unido al pedido anterior. No se sabe todavía si la carrera es de la prueba o del producto.

**No se pueden repetir desde un clon:** las pruebas de pantalla se arman en un proyecto aparte. `OidoRealTest` y `VozTest` tienen rutas fijas de otra máquina. `OidoRealTest` falla así como está y pasa con la ruta corregida.

**Errores de lint:** `LocalDate.ofInstant` en `Butler.kt:37` (se cae en Android 13 o anterior), constante equivocada en `Report.kt:55`, enlace mal declarado y permiso protegido en el manifiesto.

## 2. Arquitectura real

```mermaid
flowchart TD
  MIC[Micrófono] --> ECHO[Echo: resta la voz propia] --> NEAR[Near: cerca o lejos]
  NEAR --> LIS[Listener + VAD Silero]
  LIS --> REC[Recognizer: FastConformer es] --> EAR[Ear: arreglos aprendidos] --> SVC[AdaService.onCommand]
  SVC -->|orden conocida| FAST[Fast, Orders, Tune, Offline] --> PHONE[Phone: acciones]
  SVC -->|lo demás| ROUTER[Router]
  ROUTER --> P[Gemini · Groq · Cloudflare · NVIDIA · OpenRouter · Claude]
  ROUTER --> PHONE
  ROUTER --> VOICE[Voice: voces del teléfono o ElevenLabs]
  MIC -->|conversación en vivo, opcional| LIVE[Gemini Live] --> PHONE
  LIVE -.si se corta.-> SVC
  ROUTER --> HIST[(charla.db)]
  HIST --> SYNC[Sync] --> SUPA[(Supabase propio, opcional)]
```

- **Ruta clásica:** todo el oído y las voces bajadas andan en el teléfono; a internet sale solo el texto.
- **Ruta en vivo:** el audio va a Google. Está apagada hasta aceptarla.
- **Guardado:** `SharedPreferences` (claves cifradas con Android Keystore), `charla.db` v5 (mensajes, charlas, resúmenes) y archivos para hábitos y escritorio.
- **Copia:** Supabase de la persona, con RLS «solo yo» en todas las tablas y sin acceso anónimo. Mensajes, memoria y vínculo van **sin cifrar** en la base; las órdenes entre equipos, cifradas.

## 3. Mediciones

### Contexto que recibe cada IA

Lo fijo de cada pedido son 35 herramientas (4.110 tokens) más las instrucciones (3.170 a 4.982 según cuántos recuerdos haya).

| IA | Ventana declarada | Lugar para la charla, sin recuerdos | con 80 recuerdos |
|---|---|---|---|
| Gemini | 32.000 | 8.690 | 6.878 |
| Cloudflare, NVIDIA, OpenRouter | 24.000 | 4.690 | 2.878 |
| **Groq** | **8.000** | **−3.310** | **−5.122** |
| Claude (pago) | 100.000 | ~42.000 | ~41.000 |

**Con Groq no se manda ningún mensaje de la charla.** Tampoco entra, en la práctica, más de un pedido por minuto en su límite de 8.000 tokens.

### Memoria

| Prueba | Resultado |
|---|---|
| Olvidar «Ana» con cuatro recuerdos | Borró el correcto **y dos más**: «Trabaja a la m**aña**na» y «Tiene un b**anan**o en el patio» |
| Ya sabe «Es alérgico a la penicilina» y aprende «No es alérgico…» | Los toma por **iguales**: lo nuevo se descarta |
| Ya sabe «Le gusta el mate» y aprende «No le gusta el mate» | Igual: se descarta |
| «Vive en Rosario» y después «Vive en Córdoba» | Quedan **los dos** |
| Guardar 100 recuerdos | Quedan 80; los 20 más viejos se pierden sin aviso |
| Buscar «coche», «odontólogo» o «cumpleaños mamá» | No encuentra «auto», «dentista» ni «cumple de la vieja» |
| 300 vueltas de charla | La IA ve textual unos 52 mensajes de 600; el resto, en 1.800 letras de resumen |

### Oído

120 audios: 40 frases rioplatenses por 3 voces sintéticas a ritmo normal. **No son voces de personas**: sirve para comparar versiones, no para prometer una precisión. WER es la proporción de palabras mal, cuanto menos mejor.

| Grupo | WER limpio | WER con ruido (10 dB) | Frases exactas, limpio |
|---|---|---|---|
| **Total** | **10,8 %** | **16,8 %** | **74 de 120** |
| Órdenes | 27,9 % | 24,0 % | 11 de 30 |
| Nombres propios | 15,0 % | 26,5 % | 11 de 24 |
| Negaciones y correcciones | 6,7 % | 22,2 % | 14 de 18 |
| Números y horas | 6,0 % | 9,5 % | 17 de 24 |
| Charla | 2,2 % | 8,1 % | 21 de 24 |

- Lo que más falla es el **voseo al dar órdenes**: «Poné» sale «Ponen» o «Poned», «Pausá» sale «Pausó», «Cerrá» sale «Será».
- La búsqueda amplia con palabras clave casi no aporta: sin ella el WER es 11,0 %.
- Con voz acelerada a propósito (18 frases), el WER es 45,8 %; estirando el audio baja a 38,7 %.
- Velocidad acá: 102 ms en el medio y 119 ms en el 95 %, por frase. Falta medirla en el teléfono.
- Estirar el audio también **baja el tono**: 200 Hz quedan en 159 Hz a ritmo 1,25.

### Comportamiento

| Prueba | Resultado |
|---|---|
| Se acaban las gratis y hay clave de Claude | **Contesta con la paga, sin preguntar** |
| Tareas de fondo sin gratis (resumen, vínculo) | **También usan la paga** |
| La misma IA repite la misma acción en un pedido | **Se ejecuta 2 veces** |
| «hada madrina» | Despierta a ADA |
| «nada», «granada», «cada día», «se llama Ada mi tía» | No la despiertan |
| «no pongas música», «no prendas la linterna» | No se ejecutan |

## 4. Problemas, por urgencia

### P0

| # | Problema | Dónde | Falta de prueba |
|---|---|---|---|
| 1 | Olvidar borra recuerdos que no corresponden | `Phone.kt:237` | Sí |
| 2 | Una negación se descarta como repetida: queda guardado lo contrario | `Bond.kt:51` | Sí |
| 3 | Puede gastar plata sin avisar | `Router.kt:158` y `:269` | Sí |
| 4 | Groq contesta sin ver la charla | `History.kt:27`, `Prompt.kt` | Sí |

### P1

| # | Problema | Dónde |
|---|---|---|
| 5 | Una acción puede hacerse dos veces | `Router.kt:126` |
| 6 | El oído falla en las órdenes en voseo y no informa cuán seguro está | `Recognizer.kt`, `Ear.kt` |
| 7 | Los arreglos aprendidos reemplazan en cualquier frase, también números y destinatarios. La ruta en vivo no los usa | `Ear.kt` |
| 8 | Los recuerdos no tienen fecha, origen ni reemplazo del dato viejo, y se pierden pasando 80 | `Store.kt`, `Mind.kt` |
| 9 | Una sola forma de hablar: por escrito también responde en 1 a 5 frases sin listas, aunque se pida una explicación | `Prompt.kt` |
| 10 | Las acciones devuelven texto, no un estado: ADA puede decir «listo» sin saberlo (música, alarma) | `Phone.kt` |
| 11 | `CharlasTest.interrumpir` intermitente | `Listener.kt`, `AdaService.kt` |
| 12 | Las pruebas de pantalla no se corren desde un clon y no hay integración continua | `pruebas/` |
| 13 | Cuando no entra el contexto, el segundo intento a la mitad deja lugar negativo para casi todas | `Router.kt` |
| 14 | Faltan avisos de licencia (ver 6) | `THIRD_PARTY_NOTICES.md` |

### P2

La búsqueda en charlas mira solo 6.000 mensajes y no entiende sinónimos. «hada» despierta a ADA. El nombre por defecto de la persona está escrito en `Store.kt:26`. Hay claves inventadas con forma de reales en las pruebas. Quedan 4 errores y 221 avisos de lint. El APK pesa 210 MB sin R8.

## 5. Privacidad, seguridad y coste

- **Claves en el repo y su historial:** se buscaron las de Google, Groq, Anthropic, OpenRouter, NVIDIA, Supabase, Tavily, GitHub, JWT y claves privadas. No hay ninguna real. Las que aparecen en las pruebas son inventadas.
- **Bien resuelto:** claves cifradas con Keystore, sin copia automática de Android, solo `https`, confirmación para lo riesgoso, texto ajeno tratado como información, pantalla solo con pedido y permiso.
- **Riesgo:** la clave de Gemini Live viaja en la dirección de la conexión. Va cifrada, pero podría quedar en registros intermedios.
- **Riesgo:** Gemini gratis usa lo que se le manda para mejorar sus productos. La app marca igual a NVIDIA y OpenRouter. La opción de evitarlas viene apagada.

| Servicio | Coste | Estado |
|---|---|---|
| Oído, voces bajadas y acciones del teléfono | Cero, sin internet | Verificado |
| Cloudflare Workers AI | 10.000 unidades por día. En el plan Free, al pasarse da error; en el **Paid cobra** | [Verificado](https://developers.cloudflare.com/workers-ai/platform/pricing/) |
| OpenRouter, modelos `:free` | 50 por día y 20 por minuto sin crédito | [Verificado](https://openrouter.ai/pricing) |
| Gemini | Nivel gratis con uso de los datos. Si se le activa facturación al proyecto, puede cobrar | [Datos verificados](https://ai.google.dev/gemini-api/docs/pricing); cupo y facturación `UNVERIFIED` |
| Groq | La página pública muestra 100 por día y 8.000 tokens por minuto, pero dice que son del plan Developer | [`UNVERIFIED`](https://console.groq.com/docs/rate-limits) |
| NVIDIA | Prueba para evaluar, sin cupo publicado | [`UNVERIFIED`](https://forums.developer.nvidia.com/t/nvidia-nim-faq/300317) |
| Gemini Live, Tavily, ElevenLabs, AudD, ACRCloud | No se revisaron en esta fase | `UNVERIFIED` |
| **Claude (API)** | **Pago siempre** | Hoy puede usarse solo (P0 n.º 3) |

## 6. Licencias

| Pieza | Licencia | Qué falta |
|---|---|---|
| sherpa-onnx | Apache 2.0 | Nada |
| **espeak-ng**, compilado dentro de `sherpa-onnx.aar` | **GPL 3.0** | No está avisado. Importa si se reparte el APK a otras personas |
| [Modelo de oído, NVIDIA FastConformer](https://huggingface.co/nvidia/stt_es_fastconformer_hybrid_large_pc) | CC BY 4.0 | **Falta la atribución**, que es obligatoria |
| Silero VAD | MIT | Falta el aviso |
| 3D-Speaker | Apache 2.0 | Nada |
| Supertonic 3 | OpenRAIL-M, con usos prohibidos | Sumarlo a los avisos |
| Daniela (Piper) | Datos CC BY-SA 4.0, según figura en la app | Sumarlo a los avisos |
| El código de ADA | **Sin licencia** | Decidir: público sin licencia es «todos los derechos reservados» |

## 7. Qué hace hoy ADA y en qué estado

| Función | Estado | Probada con |
|---|---|---|
| Despertar con frase propia y reconocer la voz | Anda | Núcleo, pantalla y audio sintético |
| Interrumpirla mientras habla | Anda, con una prueba intermitente | Simulado |
| Órdenes sin IA (música, alarmas, apps, mapas) | Anda; depende de que el oído acierte el verbo | Núcleo |
| Charla con varias IA y cambio automático | Anda, con P0 n.º 3 y 4 | Servidor de mentira |
| Conversación en vivo (Gemini Live) | **Sin probar contra Google** | Servidor de mentira |
| Memoria, vínculo y resúmenes | Anda, con P0 n.º 1 y 2 | Núcleo |
| Voces del teléfono | Anda | Audio real en PC |
| Ver la pantalla y manejar apps (`-Pmanos`) | Anda con permiso | Simulado |
| Duet, correo y apps por MCP | Anda, siempre con confirmación | Simulado |
| Hábitos, rutinas, recordatorios, escritorio | Anda | Núcleo y pantalla |
| Isla, anillo, visor y widgets | Anda | Pantalla; el PDF no se probó |
| Copia en Supabase y equipos | Anda | Servidor de mentira |
| Android 16 en el teléfono de uso | **Sin medir** | — |

## 8. Conservar, adaptar o reemplazar

| Módulo | Qué hacer | Por qué |
|---|---|---|
| `Echo`, `Near`, `VoicePrint`, `Wake` | Conservar | Andan y tienen pruebas |
| `Listener`, `AdaService` | Conservar; medir antes de separar | Muchos estados cruzados: lo más riesgoso de tocar |
| `Recognizer` | Adaptar | Devolver también texto crudo y confianza. Comparar otro motor antes de pensar en cambiarlo |
| `Ear` | Adaptar | Corregir voseo por contexto y proteger números, nombres y negaciones |
| `Live`, `Vivo` | Conservar | Falta probarlo de verdad |
| `Prompt` | **Reemplazar por partes** | Instrucciones por modo y herramientas según el pedido: baja lo fijo y deja lugar a la charla |
| `Mind`, `Bond`, memoria en `Store` | **Reemplazar la memoria**; conservar el vínculo | Hace falta categoría, fecha, origen y corrección |
| `History`, `HistoryDb` | Adaptar | Repartir el contexto por IA y sumar búsqueda por índice |
| `Router` | Adaptar | Pagas solo con permiso, sin repetir acciones, con estados claros |
| `Sync`, `Cloud`, esquema | Conservar | Los campos nuevos piden aprobación |
| `Packs`, `Voice`, `Speaker` | Conservar | — |

## 9. Repositorios compatibles

| Repositorio | Licencia | Para qué | Recomendación |
|---|---|---|---|
| [k2-fsa/sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | Apache 2.0 (incluye espeak-ng, GPL 3.0) | Oído y voces | Seguir; ya está |
| [ggml-org/whisper.cpp](https://github.com/ggml-org/whisper.cpp) | MIT | Comparar el oído | Solo comparar. Velocidad en el teléfono de uso `UNVERIFIED` |
| [asg017/sqlite-vec](https://github.com/asg017/sqlite-vec) | MIT o Apache 2.0 | Buscar por significado | Prueba aislada, después de la búsqueda por palabras |
| [detekt/detekt](https://github.com/detekt/detekt) | Apache 2.0 | Revisar el código | Sí: no entra en la app |

SQLite de Android no suele traer FTS5; [FTS4 sí](https://commonsware.com/Room/pages/chap-roomfts-001). Confirmarlo en el teléfono antes de usarlo.

## 10. Plan, por impacto y dependencia

1. **Fase 1 · Banco de pruebas.** Pruebas de pantalla que corran desde el repo, integración continua, las mediciones de este documento como pruebas repetibles, y una prueba que falle por cada P0 y P1.
2. **Fase 2 · Los cuatro P0 y la acción repetida.** Cambios chicos, cada uno con su prueba.
3. **Fase 3 · Contexto y personalidad.** Instrucciones por modo, herramientas según el pedido, reparto por IA. Meta: que Groq reciba al menos las últimas 10 vueltas.
4. **Fase 4 · Memoria.** Categorías, origen, fecha, reemplazo del dato viejo y búsqueda por índice, sin perder nada de lo guardado.
5. **Fase 5 · Oído.** Voseo, confianza y protección de lo delicado. Meta: órdenes de 27,9 % a menos de 15 % de WER en este mismo conjunto, sin empeorar los demás.
6. **Fase 6 · Estados de las acciones, prueba en vivo y medición en el teléfono.**

La numeración es la propuesta de este diagnóstico: adelanta los P0 respecto del plan maestro porque hoy se pierden datos.
