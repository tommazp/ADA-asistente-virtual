# Datos guardados y migraciones

## Dónde está cada cosa
| Qué | Dónde | Sale en la copia en un archivo | Sale en la nube |
|---|---|---|---|
| Ajustes, recuerdos, vínculo, atajos | preferencias `ada` | lo personal sí; los ajustes no | recuerdos y vínculo |
| Claves y sesión | preferencias, cifradas con el Android Keystore | **nunca** | nunca |
| Charlas, resúmenes, reacciones | `charla.db` | sí, sin reacciones | sí, sin reacciones |
| Hábitos | `files/habitos.json` | sí | sí |
| Notas y listas | `files/mesa.json` | sí | no |
| Fotos y archivos del chat | `files/fotos`, `files/archivos` | no | no |
| Grabaciones de tus llamados | `files/llamada.bin` | no | nunca |
| Avisos | `files/avisos.json` | no | no |
| Voces bajadas | `files/voces` | no: se bajan de nuevo | no |

`allowBackup=false`: Android no copia nada por su cuenta.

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
