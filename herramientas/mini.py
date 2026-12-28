"""Arma una actualización chica: python3 -I mini.py viejo.apk nuevo.apk salida.adamini. La lee core/Mini.kt."""
import gzip, hashlib, struct, sys, zipfile

def entradas(ruta, datos):
    for i in zipfile.ZipFile(ruta).infolist():
        h = i.header_offset; n, x = struct.unpack('<HH', datos[h + 26:h + 30])
        yield (i.CRC, i.compress_size, i.file_size, i.compress_type), h + 30 + n + x, i.compress_size

def info(ruta):
    import subprocess, os, re
    s = subprocess.run([os.environ['AAPT2'], 'dump', 'badging', ruta], capture_output=True, text=True).stdout
    return re.search(r"versionName='([^']+)'", s)[1], int(re.search(r"versionCode='(\d+)'", s)[1])

viejo, nuevo, salida = sys.argv[1:]
a, b = open(viejo, 'rb').read(), open(nuevo, 'rb').read()
hay = {k: p for k, p, _ in entradas(viejo, a)}
cuerpo = bytearray(); en = 0
def datos(x):
    if x: cuerpo.extend(b'\1' + struct.pack('>i', len(x)) + x)
for k, p, n in sorted(entradas(nuevo, b), key=lambda e: e[1]):
    q = hay.get(k)
    if q is None or n < 64 or a[q:q + n] != b[p:p + n]: continue
    datos(b[en:p]); cuerpo.extend(b'\0' + struct.pack('>qq', q, n)); en = p + n
datos(b[en:]); cuerpo.extend(b'\2')
utf = lambda s: struct.pack('>H', len(s.encode())) + s.encode()
(de, _), (a_, cod) = info(viejo), info(nuevo)
with open(salida, 'wb') as f:
    f.write(b'ADAMINI1' + utf(de) + utf(a_) + struct.pack('>i', cod) + struct.pack('>q', len(a)) + hashlib.sha256(a).digest() + struct.pack('>q', len(b)) + hashlib.sha256(b).digest() + gzip.compress(bytes(cuerpo), 9))
print(f'{de} -> {a_}: {len(open(salida, "rb").read()) / 1e6:.2f} MB en vez de {len(b) / 1e6:.0f}')
