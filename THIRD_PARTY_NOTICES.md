# Código y materiales de otros

## Adaptado dentro de ADA

### JetOverlay
- https://github.com/YazanAesmael/JetOverlay, commit 74e9d9d (2.0.0). Licencia Apache 2.0.
- Dónde: `Place` en `app/src/main/java/app/ada/movil/core/Bubbles.kt`.
- De dónde: `PositionClamp`, `OverlayPlacement` y `DragTracker`.
- Cambios: reescrito en un solo objeto, sin Compose; la posición se guarda como fracción de la pantalla.
- Texto de la licencia: `docs/licencias/JetOverlay-APACHE-2.0.txt`.

### expo-floating-bubble-overlay
- https://github.com/VMichael1999/expo-floating-bubble-overlay, commit 93b9d06. Licencia MIT, Copyright (c) 2026 Michael Valdiviezo.
- Dónde: el arrastre, el imán a los costados y la X, en `app/src/main/java/app/ada/movil/Bubble.kt`.
- De dónde: `BubbleView.kt`.
- Cambios: reescrito para una ventana que cambia de forma, sin React Native.
- Texto de la licencia: `docs/licencias/expo-floating-bubble-overlay-MIT.txt`.

### Lista de palabras de BIP-39 en español
- https://github.com/trezor/python-mnemonic. Licencia MIT, Copyright (c) 2013-2016 Pavol Rusnak.
- Dónde: `app/src/main/java/app/ada/movil/core/Palabras.kt`. Sin cambios en las palabras.
- Para qué: la frase de recuperación de 12 palabras.
- Texto de la licencia: `docs/licencias/python-mnemonic-MIT.txt`.

## Usado como biblioteca

### sherpa-onnx 1.13.8
- https://github.com/k2-fsa/sherpa-onnx. Licencia Apache 2.0. Sin cambios (`app/libs/sherpa-onnx.aar`).

- Trae compilado **espeak-ng** (https://github.com/espeak-ng/espeak-ng), GPL 3 o posterior. Ver `docs/quality/MODELS.md` antes de repartir el instalador.

### FastConformer es (modelo)
- https://huggingface.co/nvidia/stt_es_fastconformer_hybrid_large_pc, de NVIDIA, convertido a ONNX de 8 bits por k2-fsa/sherpa-onnx. Licencia CC BY 4.0.
- Dónde: `encoder`, `decoder` y `joiner` en `app/src/main/assets/asr`.

### Silero VAD (modelo)
- https://github.com/snakers4/silero-vad. Licencia MIT, Copyright (c) 2020-present Silero Team.
- Dónde: `app/src/main/assets/asr/silero_vad.onnx`.

### 3D-Speaker CAM++ (modelo)
- https://github.com/modelscope/3D-Speaker, convertido a ONNX por k2-fsa/sherpa-onnx. Licencia Apache 2.0.
- Dónde: `app/src/main/assets/asr/hablante.onnx`, archivo `3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx`, sin cambios.
- Texto de la licencia: `docs/licencias/3D-Speaker-APACHE-2.0.txt`.

## Letra y fotos
- Outfit, SIL Open Font License 1.1: `app/src/main/assets/licencias/Outfit-OFL.txt`.
- Fotos de Unsplash, con autor y enlace de cada una: `app/src/main/assets/licencias/Fotos.txt`.

## Voces que se bajan
No van en el instalador. Licencias en `docs/quality/MODELS.md`.

## Logos de otros servicios

- Dónde: `app/src/main/res/drawable-nodpi/mk_*.webp` y `app/src/main/res/drawable/src_*.xml`.
- De dónde: lobehub/lobe-icons (`@lobehub/icons-static-svg`, licencia MIT, Copyright (c) 2023 LobeHub), simple-icons (CC0 1.0) y, los que faltaban, el ícono público de cada servicio.
- Texto de la licencia: `docs/licencias/lobe-icons-MIT.txt`.
- Cada logo es marca de su dueño. Están solo para reconocer a qué servicio se conecta o de dónde sale la música.

## Catálogo de plugins y skills

- La app no trae ninguna adentro. Muestra una lista y baja la que la persona elige, desde [knowledge-work-plugins](https://github.com/anthropics/knowledge-work-plugins), [skills](https://github.com/anthropics/skills) y [claude-plugins-official](https://github.com/anthropics/claude-plugins-official).
- Cada una conserva su licencia. Las de Word, PDF, PowerPoint y Excel no se ofrecen porque su licencia no permite repartirlas.

## Common Voice

- [Common Voice](https://commonvoice.mozilla.org), de Mozilla, con licencia CC0. El oído de ADA, de NVIDIA, se entrenó en parte con esas voces.
- ADA solo pone un enlace a su página. No incluye audios ni recibe ninguno.

## Solo ideas, sin código

- [open-ui](https://github.com/21ar/open-ui) (MIT): cómo se mueven los botones, contadores, avisos y medallas. Sus grabaciones son de apps de otros: se miraron para aprender y no se copió ninguna imagen, texto ni código. Referencias 1258575997, 1540444434, 1432064677, 1933873502, 1341175694, 1380146659, 1986908826 y 1382587954.
- jini (MIT): la tarjeta de confirmación que queda trabada después de contestar.
- OmniBabel (MIT): separar texto firme de texto provisorio.

La lista completa de lo revisado está en `docs/overlay/OPEN_SOURCE_RESEARCH.md`.
