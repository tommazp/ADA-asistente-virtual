#!/usr/bin/env bash
# Baja lo que no entra en el repositorio (oído de ADA y sherpa-onnx) y comprueba que sea exactamente lo mismo. Uso: bash herramientas/modelos.sh
set -euo pipefail
cd "$(dirname "$0")/.."
R=https://github.com/k2-fsa/sherpa-onnx/releases/download; A=app/src/main/assets/asr
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
mkdir -p "$A" app/libs
baja() { curl -fL --retry 3 -sS -o "$2" "$1"; }
baja $R/v1.13.8/sherpa-onnx-static-link-onnxruntime-1.13.8.aar "$T/sherpa-onnx.aar"
baja $R/asr-models/silero_vad.onnx "$T/silero_vad.onnx"
baja $R/speaker-recongition-models/3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx "$T/hablante.onnx"
baja $R/asr-models/sherpa-onnx-nemo-fast-conformer-transducer-es-1424-int8.tar.bz2 "$T/es.tar.bz2"
mkdir "$T/es"; tar -xjf "$T/es.tar.bz2" -C "$T/es" --strip-components=1
for n in encoder decoder joiner; do f=$(find "$T/es" -name "$n*.int8.onnx" | head -1); mv "$f" "$T/$n.int8.onnx"; done
(cd "$T" && sha256sum -c - <<'H'
b22c3fc1b6a45666d28892bb2f7694beeb77a8362d7ebd77c1a5431ec9435471  sherpa-onnx.aar
e759e0c04faa31526c34a96927bd8c69574e9b5e83360559b4f924be98f89f0e  decoder.int8.onnx
17bde3c5005f7a9d0614336ea13db7d2c3c1c4efcacfa380e962b36d768b907e  encoder.int8.onnx
78f941bcda8d7e3d43b89a8fd805a8e77e99d06bde4c6ceedc9ec423ee4d04bd  joiner.int8.onnx
53cab20ba8f2eb2f6e2d89ecc18e88ef3222169b61b4419cbc13666744a4574b  hablante.onnx
9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6  silero_vad.onnx
H
)
mv "$T/sherpa-onnx.aar" app/libs/; mv "$T"/*.onnx "$A/"; echo Listo
