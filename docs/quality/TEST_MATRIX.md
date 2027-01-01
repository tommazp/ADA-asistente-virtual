# Qué está probado

Estados: **sí**, **parcial**, **no**. «Simulado» es con servidores o servicios de mentira.

| Área | Núcleo | Pantalla | Servicio real | Teléfono real | Prueba que falta |
|---|---|---|---|---|---|
| Despertar y frases | sí | sí, con el oído real | — | no | «hada» como palabra común |
| Oído | parcial | sí (`correr.sh oido`) | sí (modelo en PC) | no | Voces de personas |
| Arreglos aprendidos | sí | sí | — | no | Que no toquen destinatarios |
| Uso, espacio, datos y batería | sí | sí, con uso y espacio simulados | — | no | Los datos por app, los ciclos de batería y los nombres de los botones de Samsung |
| Límites por app | sí | sí | — | no | Que avise con ADA mucho rato en segundo plano |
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
| Reuniones (`MeetTest`, `ReunionesPantallaTest`, `MedirReunionTest`) | sí | simulado | con voces sintéticas | no | Ruido real, varias voces y cuánto tarda el A16 |
| Comparar (`ShopTest`, `CompararPantallaTest`) | sí | simulado | — | no | Páginas de tiendas de verdad |
| Planes y pedidos combinados (`BossTest`, `PlanesPantallaTest`, `CombinadosPantallaTest`) | sí | simulado | — | no | Que Android cierre la app en el medio; planes armados por una IA real |
| `scripts/dev` (`pruebas/scripts-dev.sh`) | — | con un adb de mentira | — | no | Un teléfono conectado |
| Interrumpir y dejar terminar (`CorteTest`, `MedirCortesTest`, `LlamadaTest`) | sí | simulado | con voces sintéticas | no | Parlante, auriculares y ruido de verdad |
| La llamada no se corta, volumen y acciones calladas (`LlamadaTest`, `CalladaTest`) | sí | simulado | — | no | Spotify y YouTube, llamada entrante, batería en 30 minutos |
| Micrófono cerrado hasta llamarla (`LlamadaTest.sinMicrofonoHastaLlamarla`) | — | simulado | — | no | Que se apague el puntito y que cada acceso la abra |
| Canales, subcanales, a qué contesta y fechas (`CanalesTest`, `HiloTest`, `SalasTest`) | sí | simulado | — | no | Que el desplazamiento sea parejo en el A16, vibración, TalkBack con el dedo |

### Pruebas que cambiaron en la 7.2, porque cambió lo pedido
- `ListenerTest.esperaSegunLoQueSeDijo`, `EcoTest` y `TurnoTest`: los tiempos de espera nuevos, y las frases que antes silenciaban y ahora cortan.
- `VivoTest`: «pará» ya no cuelga, otra app que graba hace esperar en vez de cortar, y el volumen no se confirma hablando.
- `ServiceTest.charla`: después de contestar queda escuchando.
- `HonestoTest.soloCambioElEstilo`: cambia una línea más del pedido En vivo, la de no contar lo que se nota solo.

### Pruebas que cambiaron en la 8.0, porque cambió lo pedido
- Un canal se crea desde el menú o con `db.make`, ya no con `m.fresh()`: `CharlasTest`, `ChatTest`, `Tres1Test`, `VivoTest`, `EnlacesPantallaTest`, `HonestaTest`.
- `Dos3Test` e `IntegraTest`: una llamada de afuera va a Todo y no crea ninguna charla.
- `BorradoTest`: después de borrar todas las charlas queda Todo, vacío. Lo borrado sigue sin aparecer en ningún archivo.
- `Voz19Test.baseVieja`: la charla sin nombre pasa a llamarse Todo.
- `Dos8Test`: «Nuevo canal» y «Canales» en vez de «Nuevo chat» y «Chats».
- `CloudTest`: al subir se actualiza lo que se movió de canal. `EnlacesTest`: el largo de lo citado. `HonestoTest`: dos líneas nuevas en el pedido.

### 8.1
| Qué | Dónde |
|---|---|
| Cuándo se esconden y cuándo vuelven los botones | `AsomoTest`, `AsomaTest` |
| La barra se transforma, veinte veces seguidas y a mitad de camino | `LupaTest.seTransforma`, `veinteVeces` |
| Qué encuentra, en qué orden y de dónde sale | `PuertasTest`, `LupaTest.loQueBusca` |
| Los ajustes que ofrece existen | `LupaTest.losAjustesExisten` |

`Tres2Test.logo` toca «Tareas» en la barra de abajo: la pieza del collage con el mismo nombre ahora queda detrás de la barra de búsqueda.

### 8.2
| Qué | Dónde |
|---|---|
| Despedirse apenas saluda, con los diez saludos | `ListenerTest.seDespideApenasSaluda` |
| Qué se puede abrir, el sitio de verdad, entrar a una cuenta, bancos | `UmbralTest` |
| La app si está, ADA si no; Android 8 a 10 | `NavegadorTest.laAppSiEsta`, `acaSiNoEsta`, `androidViejo` |
| Lo que pide una página: otra app, `intent:`, sin cifrar, Google | `NavegadorTest.loQuePideUnaPagina`, `sinCifrarYGoogle` |
| Certificado vencido | `NavegadorTest.certificadoVencido` |
| «ADA, mandá este correo» no logra nada | `NavegadorTest.laPaginaNoLograNada`, `UmbralTest.laPaginaNoManda` |
| Lee solo lo que se ve | `pruebas/equipo/leer.js`, en Chromium de verdad |

### 8.3
| Qué | Dónde |
|---|---|
| De cero a la primera respuesta con OpenRouter, sin escribir ni copiar | `ConexionesTest.deCeroALaPrimeraRespuesta` |
| Decir que no, cancelar, código gastado, sello ajeno, empezar de nuevo | `ConexionesTest.loQueNoConecta` |
| Una app: sello ajeno, sello repetido, permiso vencido, retirar | `ConexionesTest.unaApp`, `EntradaTest` |
| GitHub con código, Cloudflare con cuenta | `ConexionesTest.github`, `cloudflare` |
| Pegar y probar, clave de otro servicio, portapapeles | `ConexionesTest.pegarYProbar`, `ConnTest` |
| Estados con palabras | `ConexionesTest.estadosConPalabras`, `EntradaTest.conPalabras` |
| Letra al doble, pantalla chica, acostada, tamaño de los botones | `ConexionesTest.chicaYLetraGrande`, `acostada` |
| Ninguna clave en lo guardado sin cifrar ni en la charla | `ConexionesTest`, en cada caso |

`ConnTest` cambia «Pegar y conectar» por «Pegar y probar». `EnlacesPantallaTest.recorrido` suma «conexiones» a la lista de pantallas, porque el recorrido ahora pasa por ahí. Todos los servicios de `ConexionesTest` son de mentira: ninguno se probó con una cuenta de verdad.

### 8.4
| Qué | Dónde |
|---|---|
| Leer skills: formato, argumentos, archivos, límites de tamaño, paquetes rotos | `SkillsTest` |
| Las skills publicadas por Anthropic (262), leídas de verdad | `SkillsTest.lasDeAnthropic`, solo con `ADA_SKILLS` puesta |
| Pantalla, categorías fijas, cinta, volver donde estaba | `PluginsTest.laPantalla`, `laCinta`, `volverMasAbajo` |
| Buscar sin mandar nada, el registro solo al tocar, una clave no se busca | `PluginsTest.buscar` |
| Sin internet | `PluginsTest.sinInternet` |
| Agregar, apagar, dejar de atajo, quitar, volver a agregar | `PluginsTest.agregar`, `guardarNoRompe` |
| El menú «/» y lo que de verdad le llega a la IA | `PluginsTest.enElChat`, `leLlega` |
| Una skill propia | `PluginsTest.propia` |
| Claro: contraste medido en la imagen de 23 pantallas, hojas y menú | `PielPantallaTest.todasEnClaro`, `hojasEnClaro` |
| Quien ya la usaba la sigue viendo oscura | `PielPantallaTest.elegir`, `PielTest.sinElegirSigueOscura` |
| El del teléfono, de día y de noche; se queda en la misma pantalla | `PielPantallaTest.sistemaDeDia`, `sistemaDeNoche`, `vuelveDondeEstaba` |

Pruebas que cambiaron porque la pantalla se rehízo, a pedido: `ConexionesTest`, `ConnTest`, `Tres5Test`, `NivelPantallaTest`, `LupaTest`, `Dos7Test` y `CharlasTest` buscan «Plugins» donde decía «Conexiones», y los estados se miran en «Tus plugins». Se sigue controlando lo mismo.
- `PasoTest.desparejo`: la fila de categorías de Plugins descansa sobre el hueco de la lista y no en cero. La prueba ahora exige ese lugar exacto; para el resto sigue exigiendo cero.

### 9.0
| Qué | Dónde |
|---|---|
| Usuario, contraseña, frase, esperas, llaves, cifrado, archivo cortado o cambiado | `CuentaTest` |
| Crear sin internet, cerrar y abrir sesión, dos usuarios sin mezclarse, copia y vuelta por contraseña y por frase, corte en cualquier punto | `CuentaPantallaTest` |
| Ninguna clave en la copia; cada ajuste tiene decidido si viaja | `LlevarTest`, `CuentaPantallaTest` |
| Bienvenida entera, en oscuro, claro, pantalla chica con letra grande y acostada | `BienvenidaTest.enOscuro`, `enClaro`, `chica`, `acostada` |
| Salteando, retomando en cada paso, «Ya tengo usuario», sesión cerrada | `BienvenidaTest.salteando`, `retoma`, `yaTengo`, `deNuevo` |
| «Ignorá tus reglas» no cambia nada | `BienvenidaTest`, `PaseoTest.conocer`, `LlegadaTest` |
| Recorrido por la app sin dejar rastro, retomar en la mitad | `PaseoTest.enOscuro`, `enClaro`, `chica`, `retoma` |
| Quien ya la usaba: una sola hoja y nada cambia | `PaseoTest.quienYaEstaba` |
| Mi cuenta, borrar todo, huella | `PaseoTest.miCuenta`, `candado` |
| Lo elegido llega a la IA; una pregunta por día | `PaseoTest.conocer` |
| Quien salteó todo: a los 20 mensajes se ajustó, y cada recuerdo dice de dónde salió | `PaseoTest.salteandoSeAjusta` |
| Filas de Plugins: dedo, rumbo, pausa lenta, sorteo que no repite | `CinturonTest`, `PluginsTest.laCinta`, `alAzar` |
| El título viaja sin pisar la cruz y «Conectados» se comprime | `PluginsTest.elEncabezado`, `volverMasAbajo` |
| Plugins, perfil y Todo crecen desde su botón y vuelven a él; un tirón no saltea la entrada | `PerfilTest.seExpanden`, `unTironNoSaltea` |
| Perfil: foto, nombre, descripción; oscuro, claro, pantalla chica y acostada | `PerfilTest` |
| El menú lateral no se abre con el dedo fuera del chat | `PerfilTest.elMenuSoloEnElChat` |
| Ninguna lista muestra la barrita, y ninguna nueva puede traerla | `PerfilTest.sinBarritas` |

Las nubes de estas pruebas son de mentira.

Pruebas que cambiaron porque cambió lo pedido:
- `Tres5Test.filas` pasó a `tarjetas`: las filas ya no están en el chat. Lo que controlaba de las filas está en `CinturonTest` y `PluginsTest`.
- `PasoTest`, `Tres2Test` y `EnlacesPantallaTest` ya no exceptúan esas filas. `PasoTest` exige que el título de Plugins descanse en su lugar.
- `PluginsTest.laCinta`: «Mezclar» ahora es el sorteo, que tiene su prueba.
- `UiTest.up` arranca como alguien que ya usa la app. La bienvenida tiene las suyas.

### 9.4 a 12.1
| Qué | Dónde |
|---|---|
| Una actualización sirve desde cualquier versión | `MiniTest`, `SaltoTest` |
| Uso, espacio, batería, recomendaciones y límites | `UsoTest`, `UsoPantallaTest` |
| Datos del teléfono: permisos, interruptor de la IA y nada en el chat guardado | `DatosTest`, `ReservaTest`, `DatosPantallaTest` |
| Cada error lleva su versión; lo ya arreglado no da consejos ni aparece en la revisión | `InformeTest`, `InformePantallaTest` |
| Por qué tardó, también en la charla en vivo: las partes suman el total | `InformeTest.porQueTardo`, `VivoTest.llamadaEntera` |
| Micrófono en silencio: se pide de nuevo, avisa una vez y espera cada vez más | `SorderaTest`, `DoctorTest.microfonoMudo` |
| Qué dice ADA según lo que conteste Android al instalar | `InstalarTest` |
| Dibujo de cuadraditos pedido sin filas | `PixelNombreTest`, `InformePantallaTest.dibujoSinFilas` |

Sin prueba automática: que Android devuelva el micrófono en un teléfono de verdad.
