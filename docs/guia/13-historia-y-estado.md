# 13. Historia y estado

## De dónde viene

ADA empezó como la idea de tener un asistente estilo Jarvis en el celular, inspirada en [OpenJarvis](https://github.com/open-jarvis/openjarvis). El código es propio. El detalle de cada cambio está en [CHANGELOG.md](../../CHANGELOG.md).

## Las etapas

| Versiones | Qué se sumó |
|---|---|
| 1.0 a 1.2 | La app, el llamado por voz, la luz en el borde, el desbloqueo, varias IA gratis con cambio automático y las claves cifradas |
| 1.3 a 1.5 | Voz más rápida, llamados y despedidas propias, control de otras apps con permiso, YouTube Music y órdenes sin IA |
| 1.6 a 1.8 | Elegir modelo y esfuerzo, Conexiones, personalidad, imágenes, voces descargadas, equipos, charlas separadas y archivos |
| 1.9 a 2.3 | Dejar de escucharse a sí misma, la burbuja, ver la pantalla y charla nueva por llamado |
| 2.4 a 2.6 | Hábitos, ánimo, widgets, Mi día, recordatorios, calendario, clima y el puente con Duet |
| 2.7 a 3.2 | Todo a mano, marca y letra propias, números, la isla, reconocer canciones y la llamada nueva |
| 3.3 a 3.6 | La pestaña del costado, actualizaciones chicas, voz de corrido, correo, GitHub, MCP y reproductor |
| 3.7 a 3.9 | Voz única, atender bloqueada, charla en vivo con Gemini, visor de archivos y ver la pantalla |
| 4.0 a 4.9 | Calidad: memoria, contexto, honestidad, oído, no repetir acciones y estilo de respuesta |
| 5.0 a 5.4 | Llamar y pedir en una frase, enlaces, fuentes, mapas, dibujos de espera, canciones con tapa y Ajustes por categorías |
| 5.5 a 6.1 | Recorrido, dictado, niveles, rangos, medallas, Pensar, respuestas que se tocan, colores y texturas |
| 7.0 | Planes, autonomía, buscar en todo, reuniones, comparar, lo copiado, traducir, perfiles, actividad y diagnóstico |
| 7.1 | Ajuste visual del perfil |
| 7.2 | La llamada y el audio: interrumpirla, dejar terminar, no cortar sola, volumen, acciones calladas y micrófono cerrado |

## Dónde está hoy

| Qué | Estado |
|---|---|
| Versión | 7.2, número interno 73 |
| Código | 178 archivos de Kotlin, unas 24.000 líneas, más el programa en Go |
| Pruebas | Más de 480 del núcleo y 250 de pantalla |
| Android | 8.0 en adelante. Hecha para Android 16 |
| Instalador | Unos 210 MB; cada actualización, unos 2,6 MB |
| Costo de uso | Cero, con los niveles gratis de cada servicio |
| Código publicado en este repositorio | El de la 3.9. Lo posterior no está publicado |

## Qué falta comprobar

Todo lo de la 7.2 se probó en una computadora. En un teléfono falta: parlante y auriculares Bluetooth, música de fondo, pantalla apagada, llamada entrante, batería en una llamada de 30 minutos y cada forma de llamarla con el micrófono cerrado.

## Qué falta mejorar

- Bajar de 0,7 segundos la interrupción con auriculares: hoy tarda 0,80.
- Oír mejor las palabras sueltas y muy cortas.
- Un modo sin internet más capaz, con una IA chica adentro del teléfono.
- Cámara en vivo, para charlar sobre lo que se ve.

El resto de las ideas está en [IDEAS.md](../../IDEAS.md).
