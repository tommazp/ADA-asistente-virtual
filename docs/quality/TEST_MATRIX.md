# Qué está probado

Estados: **sí**, **parcial**, **no**. «Simulado» es con servidores o servicios de mentira.

| Área | Núcleo | Pantalla | Servicio real | Teléfono real | Prueba que falta |
|---|---|---|---|---|---|
| Despertar y frases | sí | sí, con el oído real | — | no | «hada» como palabra común |
| Oído | parcial | sí (`correr.sh oido`) | sí (modelo en PC) | no | Voces de personas |
| Arreglos aprendidos | sí | sí | — | no | Que no toquen destinatarios |
| Interrupciones | sí | parcial (intermitente) | — | no | Repetir bajo carga |
| Órdenes sin IA | sí, tal como las escribe el oído | sí | — | no | Con ruido |
| Cambio entre IA | sí | sí | no | no | — |
| Repetir acciones | sí | no | — | no | Una acción que tarda y no se sabe si salió |
| Contexto por IA | sí | sí | no | no | La cuenta exacta de fichas de cada servicio |
| Memoria: guardar | sí | sí | — | no | Que la IA marque bien «reemplaza» |
| Memoria: olvidar | sí | sí | — | no | — |
| Resúmenes largos | sí | no | no | no | Qué datos sobreviven |
| Gemini Live | sí | simulado | no | no | Una charla real |
| Voces | sí | sí | sí (PC) | no | Tiempo hasta el primer sonido |
| Copia y equipos | sí | simulado (una intermitente) | no | no | RLS contra un Supabase real |
| Todo junto (`IntegraTest`) | — | simulado | no | no | Un día de uso real |
| Visor de archivos | — | parcial | — | no | PDF |
| Llamado con el pedido pegado (`MedirLlamadosTest`) | sí | con oído real | — | no | Tu voz, con ruido y a distancia |
| Micrófono compartido (`VivoTest`) | — | simulado | — | no | WhatsApp, llamadas y otros asistentes |
| Paso entre versiones (`SaltoTest`, `herramientas/salto.sh`) | — | simulado | — | no | Instalar arriba de la que tenés |
| Borrado (`BorradoTest`) | — | simulado | — | no | — |
| Instalador reproducible (`herramientas/armar.sh`) | sí | — | — | — | — |
| Enlaces, fuentes y vistas previas (`EnlacesTest`, `EnlacesPantallaTest`) | sí | simulado | — | no | Páginas reales y los íconos de tus apps |
| Contestar deslizando (`EnlacesPantallaTest`, `VivoTest`) | sí | simulado | — | no | El gesto en la mano y Gemini real |
| Lugares, enlaces inventados y búsqueda previa (`LugaresTest`) | sí | simulado | — | no | Tus direcciones y las IA reales |
| Mapa en la charla y respuesta en dos partes (`EnlacesPantallaTest`) | — | simulado | — | no | El mapa cargado en el teléfono |
| Dibujos de espera (`TareaTest`, `EnlacesPantallaTest`) | sí | simulado | — | no | Que se vean fluidos |
| Canciones que nombra una respuesta (`ElegidasTest`, `CancionTest`, `EnlacesPantallaTest`) | sí | simulado | — | no | Respuestas de las IA reales |
| Ajustes por categorías y avisos de actualización (`EnlacesPantallaTest`) | — | simulado | — | no | El avance y la instalación en Android |
| Recorrido y animaciones de carga (`VueltaTest`, `EnlacesPantallaTest`) | sí | simulado | — | no | La escucha, la voz y los permisos reales |
| Dictar en el mensaje (`DictadoTest`, `DictarPantallaTest`) | sí | simulado | — | no | Voz baja y otra app usando el micrófono |
| Niveles, medallas y prueba (`NivelTest`, `NivelPantallaTest`) | sí | simulado | — | no | Que la cuenta de recuerdos usados y correcciones coincida con charlas reales |
| Pensar y tokens (`PensarTest`, `PensarPantallaTest`) | sí | simulado | — | no | Que las cuentas coincidan con la página de cada servicio |
| Rangos y avisos de medallas (`NivelTest`, `NivelPantallaTest`) | sí | simulado | — | no | — |
| Atajo: temporizador, conexiones, pendientes y música (`IslaTest`) | — | simulado | — | no | Auriculares, reloj y temporizador reales; la batería puede no llegar |
| Respuestas que se tocan (`DynTest`, `DinamicasTest`) | sí | simulado | — | no | Que las IA reales usen esos formatos; el calendario y el marcador del teléfono |
| Clima en la respuesta (`DynTest`, `DinamicasTest`) | sí | simulado | — | no | Otras ciudades con el servicio real |
| Pasos en fila, esqueleto y escritura (`DynTest`, `DinamicasTest`) | sí | simulado | — | no | Que se vea fluido con respuestas largas reales |
| Logo líquido, colores y tarjeta del rango (`LiquidoTest`, `NivelPantallaTest`) | — | simulado | — | no | Que fluya parejo y cuánta batería usa |
| Textura de botones, colores planos, micrófono de la llamada y flores (`TexturaTest`) | — | simulado | — | no | Que las flores giren parejo y cuánta batería usan |
| Vara nueva de los rangos y medallas (`NivelTest`) | sí | simulado | — | no | A qué rango queda con los datos reales |
| Logo de voz solo hablando, título que sube y tarjeta larga (`EnlacesPantallaTest`, `PasoTest`, `TexturaTest`) | — | simulado | — | no | Que el título se vea subir con comodidad |
| Actividad, lo copiado, traducir y perfiles (`CapsTest`, `ClipTest`, `LingoTest`, `ProfileTest` y sus pantallas) | sí | simulado | — | no | El traductor de Android y compartir desde otras apps |
| Buscar en todo y revisar (`SeekTest`, `DoctorTest` y sus pantallas) | sí | simulado | — | no | Cuánto tarda con los datos reales |
| Reuniones (`MeetTest`, `ReunionesPantallaTest`, `MedirReunionTest`) | sí | simulado | con voces sintéticas | no | Ruido real, varias voces y cuánto tarda el teléfono de uso |
| Comparar (`ShopTest`, `CompararPantallaTest`) | sí | simulado | — | no | Páginas de tiendas de verdad |
| Planes y pedidos combinados (`BossTest`, `PlanesPantallaTest`, `CombinadosPantallaTest`) | sí | simulado | — | no | Que Android cierre la app en el medio; planes armados por una IA real |
| `scripts/dev` (`pruebas/scripts-dev.sh`) | — | con un adb de mentira | — | no | Un teléfono conectado |
| Interrumpir y dejar terminar (`CorteTest`, `MedirCortesTest`, `LlamadaTest`) | sí | simulado | con voces sintéticas | no | Parlante, auriculares y ruido de verdad |
| La llamada no se corta, volumen y acciones calladas (`LlamadaTest`, `CalladaTest`) | sí | simulado | — | no | Spotify y YouTube, llamada entrante, batería en 30 minutos |
| Micrófono cerrado hasta llamarla (`LlamadaTest.sinMicrofonoHastaLlamarla`) | — | simulado | — | no | Que se apague el puntito y que cada acceso la abra |

### Pruebas que cambiaron en la 7.2, porque cambió lo pedido
- `ListenerTest.esperaSegunLoQueSeDijo`, `EcoTest` y `TurnoTest`: los tiempos de espera nuevos, y las frases que antes silenciaban y ahora cortan.
- `VivoTest`: «pará» ya no cuelga, otra app que graba hace esperar en vez de cortar, y el volumen no se confirma hablando.
- `ServiceTest.charla`: después de contestar queda escuchando.
- `HonestoTest.soloCambioElEstilo`: cambia una línea más del pedido En vivo, la de no contar lo que se nota solo.
