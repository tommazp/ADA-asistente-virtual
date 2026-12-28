# Repositorios revisados

Se clonaron el 24/12/2026 en una carpeta aparte y solo se leyeron: no se ejecutó ninguno de sus instaladores ni scripts.
ADA es una app de Android en Kotlin con vistas comunes, sin Compose ni AndroidX. Eso decide casi toda la compatibilidad.

**Cuánto se leyó.** De JetOverlay y expo-floating-bubble-overlay, todo el código de la ventana flotante. De jini, OmniBabel, voice-overlay, peeky y onscreenly, las partes que se nombran abajo. Del resto, README, licencia, lenguaje, tamaño y fecha: alcanzó para descartarlos porque son de escritorio, y no se evaluó la calidad de su código.

## Los que aportaron algo

| Repositorio | Commit | Último cambio | Licencia | Hecho con | Archivos de prueba | Qué se tomó |
|---|---|---|---|---|---|---|
| [YazanAesmael/JetOverlay](https://github.com/YazanAesmael/JetOverlay) | 74e9d9d | 10/12/2026 | Apache 2.0 | Kotlin + Compose | 24 | Código adaptado: los cálculos de posición |
| [VMichael1999/expo-floating-bubble-overlay](https://github.com/VMichael1999/expo-floating-bubble-overlay) | 93b9d06 | 19/10/2026 | MIT | Kotlin + React Native | 3 | Código adaptado: arrastre, imán al costado y X para cerrar |
| [Kcoof/jini](https://github.com/Kcoof/jini) | d08b903 | 21/9/2026 | MIT | Rust + React | 9 | Una idea: la tarjeta de confirmación queda trabada después de contestar |
| [CalvinSturm/OmniBabel](https://github.com/CalvinSturm/OmniBabel) | 8ec0ef4 | 1/4/2026 | MIT | Python, escritorio | 25 | Una idea: separar el texto firme del provisorio |

**JetOverlay.** Es la única biblioteca de Android mantenida que hace esto. Trae arrastre, bordes, rotación, posición guardada, X con imán y TalkBack. No sirve como dependencia: obliga a sumar Compose, Lifecycle y SavedState a una app que no los usa. Sus cálculos (`PositionClamp`, `DragTracker`, `OverlayPlacement`) son Kotlin puro.

**expo-floating-bubble-overlay.** `BubbleView.kt` usa `WindowManager` con vistas comunes, igual que ADA. El resto es un módulo de React Native y no se puede enchufar.

## Los que quedaron como referencia

| Repositorio | Commit | Último cambio | Licencia | Hecho con | Por qué no |
|---|---|---|---|---|---|
| [paypilotlabs/onscreenly](https://github.com/paypilotlabs/onscreenly) | 6cc64d6 | 3/11/2026 | GPL 3.0 o posterior | Electron | Su licencia obligaría a toda ADA. No se copió nada |
| [Johnixr/peeky](https://github.com/Johnixr/peeky) | 948626f | 25/6/2026 | MIT | Tauri | Captura la pantalla cada tanto: va contra la privacidad de ADA. Sin pruebas |
| [tamanhansalia/voice-overlay](https://github.com/tamanhansalia/voice-overlay) | cd9a783 | 6/6/2026 | Dice MIT en `package.json` y README, sin archivo de licencia | Electron | De escritorio |
| [charleeagni/tauri-overlay](https://github.com/charleeagni/tauri-overlay) | e320f3a | 8/9/2026 | MIT | Tauri, macOS | De escritorio. En Android dejar pasar los toques se hace de otra forma |
| [abhishekaxaan/winontop](https://github.com/abhishekaxaan/winontop) | cbc4a23 | 17/10/2026 | MIT | Electron | Muestra páginas web sobre el escritorio |
| [umairinayat/Specter-AI](https://github.com/umairinayat/Specter-AI) | 77cf6c7 | 29/9/2026 | MIT | Electron | Pensado para no ser visto al compartir pantalla: lo contrario de mostrar claramente que se escucha |
| [corbinlilya/passive-overlay](https://github.com/corbinlilya/passive-overlay) | b9430ba | 8/8/2025 | Sin licencia | Electron | No se puede copiar |
| [Josh-Savvy/cluebee](https://github.com/Josh-Savvy/cluebee) | c561b69 | 14/9/2026 | Sin licencia | Electron | No se puede copiar, y captura la pantalla |
| [nor0x/Floaty](https://github.com/nor0x/Floaty) | c1bb5a9 | 28/10/2026 | Sin licencia | C# | No se puede copiar |
| [Adarsh-Aravind/TARS](https://github.com/Adarsh-Aravind/TARS) | 2a791dc | 6/12/2026 | Sin licencia | Web + Python | No se puede copiar |
| [lliWcWill/maVoice-Linux](https://github.com/lliWcWill/maVoice-Linux) | b25c6f5 | 10/2/2026 | Sin licencia | Rust | No se puede copiar |
