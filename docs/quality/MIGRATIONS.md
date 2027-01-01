# Datos guardados y migraciones

> **12.1:** `errores.txt` suma la versión como cuarto campo, y cada línea nueva de `voz.txt` la lleva después de la hora. Las líneas viejas quedan como están. Volver a la 12.0 no pierde nada.

## Dónde está cada cosa
| Qué | Dónde | Sale en la copia en un archivo | Sale en la nube |
|---|---|---|---|
| Ajustes, recuerdos, vínculo, atajos | preferencias `ada` | lo personal sí; los ajustes no | recuerdos y vínculo |
| Claves y sesión | preferencias, cifradas con el Android Keystore | **nunca** | nunca |
| Charlas, resúmenes, reacciones | `charla.db` | sí, sin reacciones | sí, sin reacciones |
| Hábitos y lo ganado en el modo gaming | `files/habitos.json` | sí | sí |
| Copia de lo ganado, por si se vuelve a una versión anterior | `files/juego.json` | no: ya va con los hábitos | no |
| Notas y listas | `files/mesa.json` | sí | no |
| Fotos y archivos del chat | `files/fotos`, `files/archivos` | no | no |
| Grabaciones de tus llamados | `files/llamada.bin` | no | nunca |
| Avisos | `files/avisos.json` | no | no |
| Skills y plugins agregados | `files/skills` | no: se agregan de nuevo | no |
| Usuarios y sesiones cerradas | `no_backup/cuentas`, con la llave cerrada | no | nunca |
| Voces bajadas | `files/voces` | no: se bajan de nuevo | no |

`allowBackup=false`: Android no copia nada por su cuenta.

## 12.0
- Preferencias nuevas en `ada`: `datosALaIA` (qué datos puede consultar la IA; vacío al empezar) y `silencioHasta` (cuándo termina No molestar). Las dos quedan en el teléfono.
- Las respuestas con datos de la persona se guardan en `charla.db` como un aviso sin el dato. El texto real vive en la memoria de la app y se pierde al cerrarla. No cambia la tabla.
- No se tocan los mensajes de antes. Al volver a la 11.0, los avisos se ven como texto común.

## 11.0
- Preferencias nuevas en `ada`: `limites` (viaja en la copia), `limitesHoy`, `consejosNo`, `velocidad` y `usoALaIA` (quedan en el teléfono).
- Archivo nuevo: `files/bateria.txt`, con el nivel de batería de los últimos 8 días. «Borrar todo» también lo borra.
- La base no cambia. La 10.0 ignora todo esto y no lo borra: se puede volver sin perder nada.

## 10.0
No cambia ningún dato guardado. «Cuánto cuesta» deja de mostrarse y su valor sigue en `habitos.json`. Se puede volver a la 9.4 sin perder nada.

## Base de las charlas
| Versión | Qué suma | Cómo sube |
|---|---|---|
| 1 | mensajes y un resumen | — |
| 2 | fotos | columna nueva |
| 3 | varias charlas | tablas nuevas; lo anterior pasa a «Charla de siempre» |
| 4 | lo que se llegó a decir | columna nueva |
| 5 | charlas fijadas y reacciones | columnas nuevas |

- Está en la 5 desde la 3.9 o antes; de ahí a la 5.1 no cambió el número.
- La 5.1 suma aparte la tabla `agregados` (las fuentes de cada mensaje) y un disparador que las borra con el mensaje. Se crean al abrir la base si faltan. Una versión anterior abre la misma base y las ignora: por eso no se subió el número y se puede volver a la 5.0.
- Contestar a un mensaje se guarda dentro del texto, entre `⟦` y `⟧`. Al volver a la 5.0 esa marca se ve escrita en la charla.
- **Bajar no está soportado**: una versión que conoce la base 4 no abre una base 5. `herramientas/armar.sh` se niega a armar una vuelta así.
- Los ajustes no tienen número de versión. Una clave nueva tiene que andar si falta, y no se le cambia el sentido a una que ya existe.
- La copia en un archivo lleva `"v": 1`. Lo que falta se saltea; si algo obligatorio está mal, no se cambia nada.

- Desde la 5.2, un lugar va en las imágenes del mensaje como `lugar:nombre|dirección|foto`. La base sigue siendo la 5. La 5.1 no lo conoce y no lo muestra.

## Supabase
`supabase/schema.sql` se puede correr de nuevo sin perder datos. No se probó contra un Supabase real.

## 5.6: el nivel
- Preferencias nuevas: `growth` (cuentas por día, medallas, pruebas y mejores marcas) y `medalNews`. La base no cambia. La 5.5 las ignora y no las borra.
- La primera vez lee hasta 6000 mensajes guardados para contar lo de antes. La copia en archivo suma `growth`; una copia vieja, sin eso, se recupera igual.

## 5.7: tokens, Pensar y rangos
- Preferencias nuevas: `spent` (cuentas de tokens por día), `think`, `pendingAt` e `islandGear`. Dentro de `growth` se suma `step`; `level` queda como estaba. La base no cambia. La 5.6 las ignora; si guarda `growth`, se pierde `step` y al volver se calcula de nuevo.

## 5.8: respuestas que se tocan
- Preferencia nueva: `ticks` (lo tildado en las últimas 40 listas). La base no cambia. El clima de una respuesta se guarda como una referencia `clima:…` en la columna de imágenes; la 5.7 no la conoce y puede mostrar ahí una imagen vacía.

## 5.9: colores nuevos
- No hay datos nuevos. `tint` puede guardar un nombre que la 5.8 no conoce; ahí se ve con el color de ADA y no se pierde nada.

## 6.0: la vara de los rangos
- `growth` suma `marks` y `stage`. Lo de la 5.9 (`best`, `step`) se conserva sin tocar, así que al volver se ve el rango de antes. Una medalla nueva se guarda y la 5.9 la ignora.
- `tint` puede guardar un color plano que la 5.9 no conoce; ahí se ve con el de ADA.

## 6.1: lo que se dijo en voz alta
- `charla.db` suma la tabla `hablados` (solo el id de cada mensaje), creada si no existe. La 6.0 la ignora, y un disparador borra su renglón cuando se borra el mensaje.

## 7.0: registro, planes, índice y reuniones
- `actividad.db` (nueva): `hechos` y `planes`. `indice.db` (nueva): se puede borrar, se arma otra vez sola. Carpeta `reuniones` (nueva): un archivo por reunión.
- `charla.db` y `mesa.json` no cambian. La 6.1 ignora lo nuevo; al volver a subir, sigue ahí.
- La copia de seguridad no lleva la actividad, los planes ni las reuniones.

## 7.2: cómo la llamo
- Un solo ajuste nuevo, `micOnCall`, apagado. Las bases no cambian: se puede volver a la 7.1 sin perder nada.

## Reglas para el próximo cambio
1. Subir el número de la base, sumar la columna o tabla en `onUpgrade` y no borrar nada en ese paso.
2. Agregar la versión vieja a `IntegraTest.cualquierVersionViejaDeLaCharlaSube`.
3. Correr `herramientas/salto.sh` en los dos sentidos contra la versión anterior.
4. Si no se puede volver atrás, avisar **antes** de instalar y pedir una copia en un archivo.

## 8.0: canales
- La base sigue siendo la 5. Se crean al abrirla, si faltan, cinco tablas aparte: `canales` (padre, propósito, ícono, estado, origen, si lo abrió ADA, silencio y hasta dónde se leyó), `enlaces_msg` (a qué contesta y de qué tema es cada mensaje), `temas`, `llamadas` y `avisos_canal`. Dos disparadores borran sus renglones junto con el mensaje o el canal.
- La primera vez: la charla sin nombre pasa a ser Todo, las fijadas a canales y el resto a Charlas anteriores. No se borra, no se junta y no se resume nada. Una hoja lo explica una vez (`roomsTold`).
- Volver a la 7.2: abre la misma base, ignora esas tablas y muestra todo como charlas sueltas. Lo que se cree ahí aparece en Charlas anteriores al subir otra vez. En la 7.2 no se ven los subcanales anidados ni las marcas nuevas, pero siguen guardados.
- Preferencias: se deja de leer `freshCalls`, que no se borra. Nuevas: `autoSub`, `subAt`, `sprouts` y `roomsTold`.
- Copia en un archivo: cada charla suma cómo es el canal, sus temas y sus llamadas; cada mensaje, `to` y `topic`. Sigue en `"v": 1`.
- Nube: no cambia ninguna tabla. Se sube cada mensaje con su canal; mover uno lo vuelve a subir con el mismo id. Al reinstalar vuelven los mensajes separados por canal, pero **no** el árbol, los íconos, los propósitos ni las marcas: eso necesita tablas nuevas, preparadas en `supabase/canales.sql` y sin correr.

## 8.1: las últimas búsquedas
- Preferencia nueva `sought`: hasta 5 textos. No va a la copia en un archivo ni a la nube. La 8.0 la ignora y no la borra.
- El borrador del chat vive en memoria: se pierde si Android cierra la app, igual que antes.
- La base no cambia. Se puede ir y volver entre la 8.0 y la 8.1.

## 8.2: dónde se abre cada sitio
- Preferencia nueva `sites`: un renglón por sitio, `sitio.com APP`, `ADA` o `MINE`. No va a la copia ni a la nube. La 8.1 la ignora y no la borra.
- Las páginas dejan cookies y datos en la carpeta de la vista web de Android. Se borran con «Borrar datos de navegación» o desinstalando.
- Las pestañas viven en memoria. No se guarda un historial de visitas.
- La base no cambia. Se puede ir y volver entre la 8.1 y la 8.2.

## 8.3: permisos con cuenta
- Cifrado como las claves: el permiso de Cloudflare (`loan_cloudflare`). El de GitHub y los de las otras apps siguen en la lista de siempre, también cifrada, con tres datos más: dónde se retira, si entró con la ficha pública y si venció.
- Preferencias nuevas, sin cifrar porque no son secretos: `githubClient`, `cloudClient` y `cardless`. No van a la copia ni a la nube.
- Una conexión empezada vive hasta 10 minutos. El código y el sello de OpenRouter quedan solo en memoria.
- La 8.2 ignora lo nuevo. Si se vuelve atrás con Cloudflare conectado por cuenta, deja de andar cuando vence el permiso, porque la 8.2 no sabe renovarlo: hay que pegar una clave o volver a la 8.3. OpenRouter sigue andando.
- La base no cambia. Se puede ir y volver entre la 8.2 y la 8.3.

## 8.4
No cambia la base. Suma la carpeta `files/skills`, la preferencia `skin` (claro, oscuro o sistema) y la lista de skills usadas hace poco. Al volver a la 8.3 quedan guardadas y sin uso: la 8.3 no las mira y se ve en oscuro.

## 9.0
La versión de la base no cambia (5). Al abrirla se suma la tabla `borrados`, con el número y la fecha de lo que se borró, y dos disparadores que la llenan. La 8.4 no la mira.
- La primera vez, `Estreno` distingue una instalación nueva de una que ya se usaba. A la que se usaba le guarda el nombre que tenía de fábrica y no le muestra la bienvenida.
- Preferencias nuevas en `ada`: `elegido`, `conocer`, `llegada`, `contado`, `ofrecida`, `paseo`, `nueve`, `portrait` y `bio` (la foto y la descripción del perfil). La 8.4 no las mira, y su limpieza de fotos sueltas puede borrar la foto del perfil. Archivos de preferencias nuevos: `cuenta` y `copias`.
- `noBackupFilesDir/cuentas`: un archivo por usuario con la llave cerrada, y los datos cifrados de quien cerró la sesión.
- `core/Llevar.kt` dice qué ajustes viajan en la copia. Una prueba falla si se suma uno y no se decide.
- **Volver a la 8.4:** no se pierde nada y el usuario queda guardado sin uso. Si la sesión está **cerrada**, la 8.4 no sabe abrirla: hay que entrar antes de volver, o subir otra vez a la 9.0.

### Valores de fábrica pensados para una sola persona
Lo que venía puesto para quien hizo la app. En la 9.0 solo se sacó el nombre; el resto se resolvió en la 9.2.

| Qué | Valor de fábrica | En la 9.0 | Desde la 9.2 |
|---|---|---|---|
| Nombre | el de quien hizo la app | Se sacó. A quien la usaba sin cambiarlo se le guarda | Igual que en la 9.0 |
| Atajos «Mi día», «Agendar» y «Programar» | mandan a Duet y a Claude Code | Igual | Solo con los otros asistentes prendidos |
| Puente con Duet | prendido | Igual | Apagado al instalar de cero. A quien ya la usaba le queda prendido |
| Fechas y números | español de Argentina | Igual | Según la región del teléfono |
| Forma de hablar | voseo rioplatense | Igual, y ahora se elige en Mi personalidad | Según la región del teléfono, y se elige |
| Días especiales del saludo | los de Argentina | Igual | Solo en Argentina |
| Voz de fábrica | argentina | Igual | Según la región, entre las que haya |
| Apps del botón de compu | Duet y Claude | Igual | Solo con los otros asistentes prendidos |

## 9.3
No cambia ningún dato guardado. La vuelta va directo a la 8.4.

## 9.2
**«General» es el canal principal.** Al abrir por primera vez, si había un canal activo llamado «General», `HistoryDb.oneHome()` pasa todo lo suyo al principal, que hasta ahora se llamaba «Todo». Usa la misma unión de «Unir con otro canal». Sus subcanales quedan colgando del principal. Al volver a la 8.4 los mensajes siguen, juntos, dentro de «Todo»: no se vuelven a separar.

**«Borrar todo» con usuario** deja el usuario y la sesión abierta. «Eliminar cuenta» es lo que antes hacía «Borrar todo».

No cambia la base ni los archivos. Preferencias nuevas en `ada`: `aliados` (los otros asistentes; viaja en la copia), y `versionNueva` y `versionNuevaA` (el aviso de versiones; no viajan). Volver a la 9.0 no pierde nada: no las mira, y los otros asistentes se ven prendidos.

## 9.4
`habitos.json` suma la clave `juego` (interruptor, hora de corte, primer día, rutinas y movimientos) y, en cada hábito, `hard` y `rests`. Un archivo de antes se lee igual: dificultad media, sin pausas y sin nada ganado. Lo anterior a la 9.4 no da premios, pero la racha cuenta.
La 8.4 y la 9.3 leen el archivo nuevo sin problema y no guardan esas claves. Al volver a la 9.4, lo ganado sale de `juego.json`; la dificultad y las pausas de un solo hábito vuelven a su valor de fábrica.
En la nube va en la misma fila de siempre. Al juntar dos teléfonos, los movimientos se suman por su clave, sin repetirse.
