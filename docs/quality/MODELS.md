# Modelos y licencias

Revisado el 29/12/2026 en la página de cada autor. Una licencia del programa no alcanza a los pesos ni a los datos: van separados. `UNVERIFIED` es que no se pudo confirmar.

**ADA es de uso personal y su instalador no se reparte.** Si algún día se reparte, primero hay que resolver lo marcado.

## Dentro del instalador
| Qué | Archivo | Licencia |
|---|---|---|
| sherpa-onnx 1.13.8 | `app/libs/sherpa-onnx.aar` | Apache 2.0 |
| espeak-ng, compilado dentro de sherpa-onnx | la misma biblioteca | **[GPL 3 o posterior](https://github.com/espeak-ng/espeak-ng#license-information)** |
| ONNX Runtime y OpenFst, también adentro | la misma biblioteca | `UNVERIFIED` en esta revisión |
| Reconocimiento, FastConformer es de NVIDIA | `asr/encoder`, `decoder`, `joiner` | [CC BY 4.0](https://huggingface.co/nvidia/stt_es_fastconformer_hybrid_large_pc), con mención (está en Ajustes) |
| Detector de voz, Silero VAD | `asr/silero_vad.onnx` | [MIT](https://github.com/snakers4/silero-vad/blob/master/LICENSE) |
| Quién habla, 3D-Speaker CAM++ | `asr/hablante.onnx` | Apache 2.0 |

## Voces que se bajan
Salen de la página de sherpa-onnx y se comprueban con su SHA-256 (`core/Packs.kt`). Todas menos Supertonic traen datos de espeak-ng (GPL 3).

| Voz | Pesos | Datos de entrenamiento |
|---|---|---|
| Supertonic 3 (5 voces) | [OpenRAIL-M](https://huggingface.co/Supertone/supertonic-3/raw/main/LICENSE); el código es MIT | `UNVERIFIED` |
| Dora (Kokoro 82M) | [Apache 2.0](https://huggingface.co/hexgrad/Kokoro-82M) | dominio público, permisivos y sintéticos, según su autor |
| Daniela (Piper) | parte de «lessac»: datos solo para investigación | [CC BY-SA 4.0](https://huggingface.co/rhasspy/piper-voices/raw/main/es/es_AR/daniela/high/MODEL_CARD) |
| Carmen (Piper) | parte de «lessac»: datos solo para investigación | CC BY 3.0 (su ficha) |
| Ximena (Piper) | `UNVERIFIED` | `UNVERIFIED`: su ficha dice Apache 2.0 y apunta a [una página de muestra](https://huggingface.co/spaces/HirCoir/Piper-TTS-Spanish/raw/main/README.md), no a los datos |

## Lo que importa
- **espeak-ng es GPL 3.** Usar ADA en tu teléfono no obliga a nada. Repartir el instalador, sí: habría que cumplir la GPL, código incluido, o compilar sherpa-onnx sin espeak-ng y perder las voces de Piper y Kokoro.
- **OpenRAIL-M limita usos**: entre otros, hacerse pasar por alguien sin su permiso, difundir contenido sin aclarar que lo hizo una máquina y dar consejo médico con la voz.
- **«lessac»**: Daniela y Carmen se afinaron desde esa voz, y [sus grabaciones](https://www.cstr.ed.ac.uk/projects/blizzard/2013/lessac_blizzard2013/license.html) son solo para investigación, sin uso comercial. No está claro si eso alcanza a los pesos: `UNVERIFIED`. No usarlas en nada que se venda o se reparta.
- Las voces de ElevenLabs y Gemini no son modelos bajados: valen los términos de cada cuenta.
