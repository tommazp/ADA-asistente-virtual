# Decisiones

## Pendientes de aprobación

| # | Decisión | Recomendación |
|---|---|---|
| 1 | Qué hacer cuando se acaban las IA gratis y hay clave de Claude | Que la paga se use solo al elegirla a mano, nunca como reemplazo ni de fondo |
| 2 | Adelantar los cuatro P0 a la Fase 2 | Sí |
| 3 | Licencia del código público | Dejarlo sin licencia mientras sea personal, o elegir una compatible con GPL 3.0 si se va a repartir el APK |
| 4 | Correr las pruebas en GitHub Actions | Sí, solo con los servidores comunes en el repositorio público. Verificar que no cobre antes de activarlo |
| 5 | Evitar por defecto las IA que usan los datos | Preguntarlo una vez: apagarlas deja menos IA gratis |
| 6 | Campos nuevos de memoria en Supabase | Decidirlo en la Fase 4, cuando exista el SQL para revisar |

## Tomadas

### ADR-001 · Medir antes de cambiar
La Fase 0 no toca el producto. Las pruebas de medición se corrieron aparte y pasan al repo en la Fase 1.

### ADR-002 · El oído se compara con voz sintética
No hay grabaciones de personas ni se van a subir. El conjunto sintético sirve para comparar versiones; la precisión real se mide en el teléfono, sin guardar audio.
