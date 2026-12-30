# Armar, actualizar y volver atrás

## Armar
`GRADLE=…/gradle herramientas/armar.sh <commit> salida.apk`

Compila en una carpeta vacía y la borra al terminar. Dos corridas del mismo commit dan el mismo SHA-256.
Hace falta: JDK 21, Gradle 8.14.3, AGP 8.13.0, Kotlin 2.2.21, SDK 36, los modelos de `herramientas/modelos.sh`, y `ada.jks` con `firma.properties`. Con otra versión de algo de eso el archivo puede cambiar.

**La base de la próxima mini es siempre el instalador entregado**, no uno rearmado: la 5.0 entregada tiene adentro la nota de su commit y la rearmada no.

## Antes de entregar
1. Suite completa sin fallas (`pruebas/correr.sh`, pantallas, `oido`).
2. `herramientas/salto.sh` contra la versión anterior, ida y vuelta.
3. Firma y permisos iguales a los de la anterior.
4. `MiniTest` con los archivos de verdad.
5. Cambios en `CHANGELOG.md` y, si tocó datos, en `MIGRATIONS.md`.
6. La vuelta atrás armada **antes** de mandar la nueva.

Es crítico, y no se entrega: que no abra, que pierda datos, que actúe sin permiso, que muestre una clave, o que no se pueda volver.

## Volver atrás
Android no instala un número de versión menor. Se arma el código anterior con uno más alto y se manda como mini:
```
herramientas/armar.sh <commit anterior> vuelta.apk <número siguiente>
AAPT2=… python3 -I herramientas/mini.py <la instalada>.apk vuelta.apk volver.adamini
```
Se instala como cualquier actualización y conserva todo. La versión que venga después necesita un número mayor que el de la vuelta.

Si ADA no llega a abrir, el `.adamini` no sirve, porque lo arma ella: va `vuelta.apk` entero. **Desinstalar borra todo**, así que es lo último.

## Borrar los datos
| Qué hacés | Qué se borra | Qué queda |
|---|---|---|
| Borrar una charla | sus mensajes, fotos y archivos; en la nube si entraste | los recuerdos que salieron de ahí |
| Borrar todas las charlas | lo mismo, de todas | recuerdos, vínculo, hábitos y notas |
| Borrar todo lo que recuerda | recuerdos, acá y en la nube | una huella que no se puede leer, para que no vuelva |
| Borrar datos desde Android, o desinstalar | todo lo del teléfono | **la nube** y lo guardado en Descargas |

- La nube se borra cuando hay internet. Si cerraste la sesión antes de borrar, la copia de allá queda: hay que entrar de nuevo.
- Para vaciar la nube del todo (vínculo, hábitos), se borra la cuenta en Supabase.
