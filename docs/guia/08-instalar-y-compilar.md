# 8. Instalar, actualizar y compilar

## Primera vez

1. Instalar el APK. Android pide permiso para esa fuente.
2. Abrir ADA y dar los permisos que se quieran usar. Con el micrófono alcanza para empezar.
3. En **Plugins**, tocar **Conectar** en OpenRouter y aceptar. Con eso ya contesta. Sumando una o dos claves gratis más, casi nunca se corta.
4. Opcional: enseñarle los llamados, elegir una voz y ponerla como asistente del teléfono.

Las claves se sacan en la página de cada servicio. La lista está en [LEEME.md](../../LEEME.md). Una sola cuenta por servicio: usar varias para sumar cupo va contra sus términos.

Si Android marca un permiso como «configuración restringida»: Ajustes › Apps › ADA › ⋮ › Permitir configuración restringida.

## Copia en la nube

Es opcional. Hace falta un proyecto propio y gratis en Supabase, correr `supabase/schema.sql` y pegar en ADA la dirección y la clave **pública**. Después de crear la cuenta conviene cerrar los registros nuevos.

También hay copia en un archivo, cifrada con una contraseña. No lleva las claves.

## Actualizar

Las versiones nuevas llegan como un archivo `.adamini` de unos 7 MB, con lo que cambió. ADA lo une con la versión instalada, comprueba el resultado y se lo pasa a Android, que pide confirmación. El mismo archivo sirve desde la 9.4 en adelante, tengas la que tengas. Hasta la 9.3 hace falta el armado justo para esa versión. Los datos se conservan.

Para volver atrás se arma la versión anterior con un número más alto. No hay que desinstalar: eso borra todo.

Si Android no la deja instalar, ADA dice por qué: falta «Permitir de esta fuente», está prendido el Bloqueador automático de Samsung o no hay lugar.

## Compilar

Hace falta JDK 21, Gradle 8.14.3 y el SDK de Android 36.

```bash
bash herramientas/modelos.sh     # baja y verifica los modelos y sherpa-onnx
gradle :pruebas:test             # pruebas del núcleo
gradle assembleRelease           # el instalador
```

Los modelos no están en el repositorio por su tamaño. Tampoco la firma (`ada.jks`, `firma.properties`) ni ninguna clave. Sin la firma original, una compilación propia se instala como otra app o pide desinstalar la anterior.

El programa de la computadora:

```bash
cd compu
go test ./...
GOOS=windows GOARCH=amd64 go build -trimpath -ldflags "-s -w -H=windowsgui" -o ADA-compu.exe .
```

Cómo se prepara una entrega: [RELEASE.md](../quality/RELEASE.md).

## Licencias

El proyecto no tiene una licencia propia publicada: el código se puede leer, pero eso no da permiso para reutilizarlo. Lo de otros está en [THIRD_PARTY_NOTICES.md](../../THIRD_PARTY_NOTICES.md). Antes de repartir un instalador hay que resolver lo marcado en [MODELS.md](../quality/MODELS.md): sherpa-onnx trae espeak-ng, que es GPL 3.
