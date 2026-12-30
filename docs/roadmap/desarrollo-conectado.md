# Probar ADA en un teléfono conectado

Para cuando haya una compu con el proyecto. Se instala una **ADA prueba** aparte: otro nombre, otra firma y otros datos. La ADA de todos los días no se toca.

## Preparar el teléfono (una vez)
1. Ajustes, Acerca del teléfono, Información de software: tocar siete veces «Número de compilación».
2. Ajustes, Opciones de desarrollador: activar «Depuración por USB». En Samsung, si está apagada en gris, desactivar antes el Bloqueador automático; se vuelve a activar al terminar.
3. Conectar el cable, desbloquear y aceptar «Permitir depuración por USB» solo en esa compu.
4. Al terminar, apagar la depuración. «Revocar autorizaciones» hace que ninguna compu quede permitida.

## Preparar la compu
Java 17, Gradle 8.14.3, el SDK de Android (plataforma 36, build-tools y platform-tools) con `ANDROID_HOME` apuntando ahí, y los modelos con `herramientas/modelos.sh`.

## Usarlo
| Orden | Qué hace |
|---|---|
| `scripts/dev/check-device` | Dice qué teléfono hay |
| `scripts/dev/build-debug` | Compila la de prueba |
| `scripts/dev/deploy-debug` | Compila, actualiza sin borrar datos y abre |
| `scripts/dev/launch-ada` | Abre y mira que no se cierre |
| `scripts/dev/capture-logs [archivo]` | Guarda el registro y avisa si hubo cierres |
| `scripts/dev/test-connected` | Actualiza y abre las pantallas nuevas una por una |

Con varios teléfonos hay que elegir: `ADA_TELEFONO=<serie>`. Si la compu no encuentra algo: `ADB=` y `GRADLE=`.

Salidas: 0 bien, 1 falla, 3 falta un programa, 4 sin teléfono o sin autorizar, 5 hay varios, 6 Android viejo, 7 no es la de prueba, 8 no está instalada, 9 se cerró al abrir, 10 hubo cierres.

**Apply Changes** existe solo dentro de Android Studio: no tiene una orden para la terminal. Con el proyecto abierto ahí sirve para cambios adentro de una función o en recursos; si cambia el manifiesto, una biblioteca o la forma de una clase, hay que actualizar entera, que es lo que hace `deploy-debug`.

Nada de esto desinstala, borra datos, da permisos ni usa `ada.jks`.

**Estado:** los programas se probaron con un adb de mentira (`pruebas/scripts-dev.sh`). No hubo ningún teléfono conectado.
