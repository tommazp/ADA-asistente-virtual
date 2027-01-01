# ¿Conviene entrenar el oído con Common Voice?

**Mi recomendación: por ahora, no.** Hay poco audio rioplatense, el modelo ya vio casi todo y lo que más falla no está ahí. Primero conviene medir con voces de personas, que es gratis. Revisado en diciembre de 2026.

## Lo que encontré

**1. El modelo que usa ADA ya se entrenó con Common Voice.** [Su ficha](https://huggingface.co/nvidia/stt_es_fastconformer_hybrid_large_pc) dice que usó 395 horas de la versión 12, sobre 1.424. Medirlo con esos audios daría un resultado mejor del verdadero.

**2. Casi no hay audio nuevo.** Cifras de las fichas de Mozilla, [versión 12](https://github.com/common-voice/cv-dataset/blob/main/datasets/scripted-speech/cv-corpus-12.0-2022-12-07.json) y [versión 28](https://github.com/common-voice/cv-dataset/blob/main/datasets/scripted-speech/cv-corpus-28.0-2026-12-04.json):

| Español | Versión 12 (2022) | Versión 28 (diciembre de 2026) |
|---|---|---|
| Horas grabadas | 2.128 | 2.285 |
| Horas revisadas | 471 | 457 |

**3. Del Río de la Plata hay muy poco.** Horas grabadas en la versión 28, por el acento que dijo cada persona:

| Acento | Horas grabadas |
|---|---|
| México | 1.193 |
| Sur de España | 247 |
| Norte de España | 91 |
| Andes | 53 |
| Centro y sur de España | 42 |
| **Río de la Plata** | **33** |
| Caribe | 30 |
| Canarias | 22 |
| América Central | 17 |
| Chile | 17 |

Mozilla publica las horas **revisadas** solo para todo el español: es una de cada cinco. Si en el rioplatense fuera igual, serían unas 7. Es una cuenta mía, no un dato. Para saberlo hay que bajar la lista completa, que ocupa 52 GB con los audios.

**4. No es lo que falla.** Lo que ADA más confunde son órdenes con voseo: «Poné» sale «Ponen», «Pausá» sale «Pausó». Common Voice son frases leídas, casi siempre de Wikipedia: es raro que aparezcan. **Lo más probable es que ayude poco con eso.**

## Si igual querés probar

1. **Medir primero, sin entrenar.**
   - Las 40 frases rioplatenses que ya hay. Son voces sintéticas: hacen falta también de personas.
   - Audios de Common Voice posteriores a diciembre de 2022, para que el modelo no los haya visto.
   - Se anota por acento, por tipo de frase y con ruido.
2. **Ver si alcanza el material.** Con menos de 10 horas revisadas de rioplatense, no seguir.
3. **Entrenar poco.** Solo la última parte del modelo, mezclando acentos para no olvidar los demás.
4. **Volver a medir** con lo mismo del paso 1.

**Entra en ADA solo si** mejora las órdenes y no empeora ningún otro grupo, el tamaño ni la velocidad.

## Cuánto cuesta

| Qué | Cuánto |
|---|---|
| Medir | Nada. Se hace sin placa de video |
| Espacio | 52 GB el español entero. Unos 60 a 100 GB libres para trabajar |
| Placa | El modelo es chico, de 115 millones de parámetros. Calculo que alcanza con una de 16 GB |
| ¿Una gratis? | Para una prueba corta, probablemente. Se corta cada tantas horas y hay que guardar el avance. No la probé |

## Lo que ayuda más y ya está

- **Enseñarle a mi ADA:** aprende tus palabras y tus llamados en el teléfono. No sale nada.
- **La corrección del voseo:** ADA ya cambia «Ponen» por «Poné» cuando es una orden.

## Condiciones, si se usan los datos

- Cada persona los baja de Mozilla. No van en el repositorio ni en el instalador.
- No se intenta saber de quién es una voz.
- Sirven para reconocer voz, nunca para clonarla.
- Se nombra a Common Voice en los créditos, aunque su licencia CC0 no obligue.
- Un modelo hecho sobre el de NVIDIA conserva su mención (CC BY 4.0).
