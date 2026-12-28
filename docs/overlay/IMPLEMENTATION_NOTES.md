# Notas de implementación

- **Texto en vivo.** Mientras la persona habla se vuelve a transcribir lo que va del tramo. Solo ocurre después de llamarla, nunca mientras espera el llamado. Si el teléfono tarda, se hace menos seguido, hasta cada 3 segundos. Lo que se manda a la IA lo sigue decidiendo el mismo código de antes.
- **Firme y provisorio.** Es firme lo que coincidió en dos vueltas seguidas desde el principio. Puede cambiar igual en la transcripción final.
- **Interrupción.** La ventana muestra lo que se llegó a oír. La charla guarda la respuesta entera, marcada. Si la cortó un ruido, sigue y se saca la marca.
- **Privacidad.** No se guarda nada nuevo: el texto en vivo vive en memoria y se borra en el turno siguiente. No se captura la pantalla.
- **Seguridad.** Los botones salen de `Card`, una lista cerrada. Los enlaces pasan por `Card.address`: solo `http` y `https`, sin usuario ni clave en la dirección.
- **Animación.** El círculo se dibuja solo mientras pasa algo; en reposo y en pausa queda quieto. Usa el volumen real del micrófono o de la voz.
- **Manejo de otras apps.** Cuando ADA toca la pantalla por la persona, la ventana se esconde 0,7 segundos para no recibir ese toque.
- **Pausa.** Se libera el micrófono, no se silencia. Dictar, enseñar la voz o tocar para hablar lo vuelve a prender.

## Encontrado en las pruebas

- La burbuja no se iba sola al terminar la charla. Corregido.
- En respuestas largas el texto no acompañaba a la voz. Corregido.
