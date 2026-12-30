# Diseño de las microfunciones

Dos capas, como el resto de ADA: `core/` decide, sin Android, y se prueba en la computadora; afuera de `core/` están la base, las pantallas y el teléfono.

```
voz / texto / compartir / pantalla
        |
   Micro (entiende el pedido)  ---->  Phone.run  (herramientas de siempre)
        |                                 |
      Boss (planes) --> Gate --------> Caps (riesgo, red, coste)
        |                                 |
        +------------ TrailDb (registro, planes, índice) -------+
```

| Pieza del documento | Clase |
|---|---|
| `CapabilityRegistry`, `RiskLevel`, `ToolDescriptor` | `core/Caps.kt`: `Caps`, `Risk`, `Cap` |
| `PermissionGate` | `core/Caps.kt`: `Gate` |
| `PrivacyGuard` | `core/Trail.kt`: `Privacy` (sobre `Guard`, que ya existía) |
| `ActivityLogRepository` | `core/Trail.kt` y `TrailDb.kt` |
| `IntentResolver` | `core/Micro.kt`: `Ask2`; los atajos anteriores siguen primero |
| `ContextProfileRepository` | `core/Profiles.kt` y `Perfiles.kt` |
| `UniversalSearchRepository` | `core/Seek.kt` y `TrailDb.kt` |
| `DiagnosticsEngine` | `core/Doctor.kt` y `Diagnostico.kt` |
| `TranslationProvider` | `core/Idiom.kt` y `Idioma.kt` |
| `TaskOrchestrator`, `TaskRepository`, `ActionExecutor` | `core/Boss.kt` y `TrailDb.kt` |

## Decisiones
- **Archivo aparte (`actividad.db`).** `charla.db` no se toca: volver a una versión anterior no pierde nada.
- **Sin Room ni WorkManager.** El proyecto no usa AndroidX y los planes corren con la app a la vista o con el servicio que ya existe. Si Android la cierra, el plan queda guardado y se retoma al volver. Se revisa si algún día hace falta trabajo largo en segundo plano.
- **Sin framework de agentes.** Los patrones útiles (guardar en cada paso, frenar para preguntar, retomar) están en `Boss`.
- **El índice de búsqueda prueba FTS5, después FTS4 y, si no hay ninguno, recorre una tabla común.** Se puede borrar y rehacer.
- **La aprobación es de una acción exacta.** Se guarda una huella de herramienta y datos. Si cambia algo, no sirve.
- **Un riesgo que no se conoce no se ejecuta** en un plan.
- **Lo secreto no sale del teléfono; lo sensible, solo con permiso en el momento.**

## Trazabilidad

| Requisito | Clase | Pantalla o frase | Prueba |
|---|---|---|---|
| Registro de herramientas y riesgo | `Caps`, `Gate` | — | `CapsTest` |
| Registro de actividad | `Ledge`, `Rastro`, `TrailDb` | Actividad, «¿qué hiciste hoy?» | `RastroTest`, `RastroPantallaTest` |
| Portapapeles | `Clip` | Compartir con ADA, «analizá lo que copié» | `ClipTest`, `CopiadoPantallaTest` |
| Traducción | `Idiom`, `Idioma` | «traducí lo que copié» | `IdiomTest` |
| Perfiles | `Profiles` | Perfiles, «modo estudio por una hora» | `ProfilesTest` |
| Búsqueda | `Seek`, `TrailDb` | Buscar, «buscá lo que decidimos…» | `SeekTest` |
| Diagnóstico | `Doctor` | Diagnóstico, «¿por qué no anda…?» | `DoctorTest` |
| Reuniones | `Meeting` | Reunión, «resumí esta reunión» | `MeetingTest` |
| Compras | `Compare` | Comparar, «compará… » | `CompareTest` |
| Autonomía | `Boss` | Planes, «preparame para…» | `BossTest`, `PlanesPantallaTest` |
