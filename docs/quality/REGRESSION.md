# Tabla de regresión

Qué funciones existían en la 3.9, antes de empezar la transformación, y qué las prueba en la 4.9. Todo corre en la computadora, con servicios y sensores de mentira salvo donde dice otra cosa. **Ninguna fila está comprobada en el teléfono real.**

- **Sí**: una prueba automática hace el recorrido y revisa el resultado.
- **Parcial**: se prueba una parte, o solo que la pantalla se arme.
- **Teléfono**: acá no se puede saber.

| Función | Estado | Prueba | Qué queda para el teléfono |
|---|---|---|---|
| Despertar por el nombre y frases propias | Sí | `WakeTest`, `LlamadosTest`, `ChamigoTest`, `Dos3Test`, `correr.sh oido` | Tu voz, a distancia y con ruido |
| Oído local en español | Sí, con voces sintéticas | `MedirVozTest`, `OidoRealTest`, `VoseoTest` | Voces de personas |
| Saber si ya terminaste de hablar | Sí | `TurnoTest`, `MedirVozTest` | Ritmo real |
| No oírse a sí misma | Sí | `EcoTest`, `MedirEscuchaTest` | El parlante y el micrófono del teléfono |
| Interrumpirla hablando | Sí | `CharlasTest.interrumpir`, `Voz19Test`, `VivoTest.hablarleEncimaYColgar` | «Pará» sola mientras habla |
| Despedidas y volver a esperar | Sí | `Dos2Test`, `VivoTest.llamadaEntera` | — |
| Bloqueado: qué hace y cuándo pide desbloquear | Sí | `BloqueoTest`, `VivoTest.permisoYDesbloqueo` | Con Android 16 de verdad |
| Encendido, apagado y volver al reiniciar | Sí | `NuevaTest` | Que Samsung no la cierre |
| Voces de adentro | Sí | `VozTest`, `VoiceTest`, `FluidoTest`, `PausesTest` | Cómo suenan y cuánto tardan |
| Voz de ElevenLabs y la de Android | Parcial | `ElevenLabsTest`, `IntegraTest.unDiaEntero` (sin voz de Android) | Con la cuenta y las voces reales |
| Charla en vivo con Gemini | Sí, simulado | `VivoTest`, `LiveTest`, `IntegraTest.delVivoALoDeSiempreYVuelta` | Una charla real |
| IA gratis y cambio cuando una falla | Sí, simulado | `RouterTest`, `ContextoTest`, `IntegraTest.unDiaEntero` | Los cupos reales |
| Claude, solo si se elige | Sí, simulado | `ClaudeTest`, `ConnTest`, `ReglasTest` | — |
| Órdenes sin IA y sin internet | Sí | `AccionesTest`, `VoseoTest`, `IntegraTest.unDiaEntero` | — |
| Alarmas, temporizador, volumen, linterna, apps | Parcial | `MediaTest`, `AccionesTest`, `ServiceTest` | Que el reloj de Samsung las tome |
| Mensajes, llamadas y mail | Sí, hasta entregarlo a la otra app | `Tres5Test`, `Dos5Test`, `RegistroTest` | El envío real |
| Llamada fuera de la app | Sí | `Tres2Test`, `Dos3Test.charlaNueva` | — |
| Manejar otras apps con permiso | Sí, con pantallas simuladas | `HandsTest` | Cada app real |
| Mirar la pantalla | Sí, simulado | `Dos2Test`, `Nueve1Test` | — |
| Burbuja | Sí | `BubbleTest`, `BubblesTest` | Moverla con el dedo |
| Isla | Sí | `IslaTest`, `RielTest` | Que quede sobre la cámara |
| Aro y animaciones | Parcial | `AuraTest`, `LookTest`, `Dos8Test` | Fluidez |
| Música, YouTube y reproductor | Sí, simulado | `MediaTest`, `IslaTest.reproductor`, `Dos1Test.pausaLaMusica` | Spotify y YouTube Music |
| Reconocer canciones | Parcial | `CancionTest`, `Tres1Test` | Una canción por el aire |
| Charlas: varias, buscar, borrar | Sí | `CharlasTest`, `CharlaTest`, `IntegraTest` | — |
| Memoria: guardar, corregir, olvidar | Sí | `MemoriaTest`, `BuscarMemoriaTest`, `RecuerdosTest` | — |
| Personalidad y trato | Sí | `EstiloTest`, `TratoTest`, `NewTest.personalidad` | Cómo suena |
| Imágenes, archivos y visor | Parcial | `NewTest.imagenes`, `ArchivosTest`, `CharlasTest`, `Nueve1Test.lector` | PDF |
| Hábitos, ánimo y recordatorios | Sí | `HabitsTest`, `RutinaTest`, `Dos5Test` | Que el aviso llegue a horario |
| Widgets | Parcial | `Dos4Test.widgets`, `Dos7Test`, `MesaTest` | En la pantalla de inicio de Samsung |
| Mi día, tableros y pantallas | Sí | `Dos5Test`, `Dos6Test`, `Tres1Test`, `Tres2Test`, `PasoTest` | — |
| Duet | Sí, simulado | `DuetTest`, `PuenteTest`, `Dos5Test`, `Tres5Test.duet` | — |
| Conexiones | Sí, simulado | `ConexTest`, `ConnTest` | Cada cuenta |
| Usar la compu | Sí, con el programa real | `correr.sh compu`, `NewTest.equipos` | Desde el teléfono |
| Copia en un archivo | Sí | `Dos5Test.ajustesPlegadosYCopia`, `IntegraTest.laCopia…` | Elegir el archivo |
| Copia en la nube | Sí, simulado | `CloudTest`, `IntegraTest.laNube…` | Tu Supabase |
| Avisos de errores | Sí | `SignosTest`, `VitalsTest` | — |
| Mini actualización | Sí | `MiniTest`, `NuevaTest.actualizacionChica` | El instalador de Samsung |
| Subir desde una versión vieja | Sí, bases 1 a 4 | `Voz19Test.baseVieja`, `IntegraTest.cualquierVersionVieja…` | — |

## Consumo

| Qué | Medida | Dónde |
|---|---|---|
| Base con 20.000 mensajes en 200 charlas | 6,4 MB | computadora |
| Abrir una charla con esa base | 5 a 8 ms | computadora |
| Armar las instrucciones, con 300 recuerdos | 11 a 28 ms | computadora |
| Buscar en todas las charlas | 82 a 139 ms | computadora |
| Batería, memoria y calor escuchando | **sin medir** | solo en el teléfono |
