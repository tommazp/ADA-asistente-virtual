package main

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"image"
	"image/jpeg"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"strconv"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

var (
	user32   = syscall.NewLazyDLL("user32.dll")
	kernel32 = syscall.NewLazyDLL("kernel32.dll")
	gdi32    = syscall.NewLazyDLL("gdi32.dll")
	shell32  = syscall.NewLazyDLL("shell32.dll")
	crypt32  = syscall.NewLazyDLL("crypt32.dll")
	advapi32 = syscall.NewLazyDLL("advapi32.dll")
	powrprof = syscall.NewLazyDLL("powrprof.dll")
)

func call(d *syscall.LazyDLL, name string, a ...uintptr) uintptr {
	r, _, _ := d.NewProc(name).Call(a...)
	return r
}
func w(s string) *uint16 {
	p, err := syscall.UTF16PtrFromString(strings.ReplaceAll(s, "\x00", ""))
	if err != nil {
		panic(err)
	}
	return p
}
func ptr[T any](p *T) uintptr { return uintptr(unsafe.Pointer(p)) }

func init() {
	for n, f := range map[string]func(data) (reply, error){
		"estado": state, "abrir": launch, "cerrar": closeApp, "musica": music, "volumen": volume, "escribir": write, "teclas": keys, "clic": click, "pantalla": screen,
		"leer_portapapeles": func(data) (reply, error) {
			t, err := readClip()
			if err == nil && t == "" {
				return say("No hay texto copiado.")
			}
			return reply{Texto: t}, err
		},
		"copiar": func(d data) (reply, error) { return reply{Texto: "Copiado."}, writeClip(d.Dato) },
		"bloquear": func(data) (reply, error) {
			if call(user32, "LockWorkStation") == 0 {
				return fail("Windows no me dejó bloquearla.")
			}
			return say("Bloqueada.")
		},
		"suspender": func(data) (reply, error) {
			return reply{Texto: "La suspendo.", after: func() { time.Sleep(time.Second); call(powrprof, "SetSuspendState", 0, 0, 0) }}, nil
		},
		"apagar":    func(data) (reply, error) { return off("/s", "Se apaga en 5 segundos.") },
		"reiniciar": func(data) (reply, error) { return off("/r", "Se reinicia en 5 segundos.") },
	} {
		actions[n] = f
	}
}

func prepare() {
	// Que las coordenadas sean píxeles de verdad aunque la pantalla esté agrandada.
	if p := user32.NewProc("SetProcessDpiAwarenessContext"); p.Find() == nil {
		if r, _, _ := p.Call(^uintptr(3)); r != 0 {
			return
		}
	}
	call(user32, "SetProcessDPIAware")
}
func waitEnd(quit chan struct{}) { <-quit }

func hidden(c *exec.Cmd) *exec.Cmd {
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000}
	return c
}

func shell(ctx context.Context, s string) *exec.Cmd {
	return hidden(exec.CommandContext(ctx, "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", "[Console]::OutputEncoding=[Text.Encoding]::UTF8; $ProgressPreference='SilentlyContinue'; "+s))
}

func off(how, t string) (reply, error) {
	if err := hidden(exec.Command("shutdown.exe", how, "/t", "5")).Run(); err != nil {
		return fail("Windows no me dejó.")
	}
	return say("%s", t)
}

type osVersion struct {
	size, major, minor, build, platform uint32
	sp                                  [128]uint16
}

func systemName() string {
	v := osVersion{}
	v.size = uint32(unsafe.Sizeof(v))
	call(syscall.NewLazyDLL("ntdll.dll"), "RtlGetVersion", ptr(&v))
	if v.build >= 22000 {
		return "Windows 11"
	}
	return fmt.Sprintf("Windows %d", v.major)
}

// ---- Estado ----

func state(data) (reply, error) {
	out := []string{systemName()}
	var p struct {
		ac, flag, pct, sys byte
		left, full         uint32
	}
	if call(kernel32, "GetSystemPowerStatus", ptr(&p)) != 0 && p.flag != 255 && p.flag&128 == 0 && p.pct <= 100 {
		t := fmt.Sprintf("Batería %d %%", p.pct)
		if p.ac == 1 {
			t += ", enchufada"
		}
		out = append(out, t)
	}
	var m struct {
		size, load                                       uint32
		total, avail, pageT, pageA, virtT, virtA, virtEx uint64
	}
	m.size = uint32(unsafe.Sizeof(m))
	if call(kernel32, "GlobalMemoryStatusEx", ptr(&m)) != 0 {
		out = append(out, fmt.Sprintf("Memoria usada %d %% de %s", m.load, size(int64(m.total))))
	}
	var free, total, all uint64
	if call(kernel32, "GetDiskFreeSpaceExW", ptr(w(home())), ptr(&free), ptr(&total), ptr(&all)) != 0 {
		out = append(out, fmt.Sprintf("Disco: %s libres de %s", size(int64(free)), size(int64(total))))
	}
	if h := call(user32, "GetForegroundWindow"); h != 0 {
		if t := title(h); t != "" {
			out = append(out, "Adelante está: "+t)
		}
	}
	out = append(out, fmt.Sprintf("Prendida hace %s", ago(time.Duration(call(kernel32, "GetTickCount64"))*time.Millisecond)))
	return say("%s.", strings.Join(out, ". "))
}
func ago(d time.Duration) string {
	if d < time.Hour {
		return fmt.Sprintf("%d min", int(d.Minutes()))
	}
	return fmt.Sprintf("%d h", int(d.Hours()))
}

// ---- Abrir y cerrar ----

type execInfo struct {
	size, mask              uint32
	hwnd                    uintptr
	verb, file, params, dir *uint16
	show                    int32
	_                       uint32
	inst, list, class, hkey uintptr
	hot                     uint32
	_                       uint32
	icon, process           uintptr
}

func start(file, params string) bool {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	i := execInfo{mask: 0x400, verb: w("open"), file: w(file), show: 1} // sin carteles de error
	if params != "" {
		i.params = w(params)
	}
	i.size = uint32(unsafe.Sizeof(i))
	return call(shell32, "ShellExecuteExW", ptr(&i)) != 0
}
func openPage(u string) { start(u, "") }

var runs = regexp.MustCompile(`(?i)\.(exe|com|bat|cmd|ps1|psm1|vbs|vbe|js|jse|wsf|wsh|msi|msp|scr|lnk|hta|reg|cpl|pif|url|msc|jar|appref-ms|application|chm|iso|img|vhdx?)$`)
var site = regexp.MustCompile(`(?i)^([a-z0-9-]+\.)+[a-z]{2,}(/\S*)?$`)
var known = map[string]string{"bloc de notas": "notepad.exe", "block de notas": "notepad.exe", "calculadora": "calc.exe", "explorador": "explorer.exe", "explorador de archivos": "explorer.exe", "archivos": "explorer.exe", "paint": "mspaint.exe",
	"word": "winword.exe", "excel": "excel.exe", "powerpoint": "powerpnt.exe", "administrador de tareas": "taskmgr.exe", "configuracion": "ms-settings:", "ajustes": "ms-settings:", "terminal": "wt.exe", "navegador": "https://www.google.com", "chrome": "chrome.exe", "google chrome": "chrome.exe", "edge": "msedge.exe", "firefox": "firefox.exe"}

func launch(d data) (reply, error) {
	s := strings.Trim(strings.TrimSpace(d.Dato), `"`)
	n := plain(s)
	low := strings.ToLower(s)
	switch {
	case s == "":
		return fail("Falta decir qué abrir.")
	case strings.HasPrefix(low, "http://"), strings.HasPrefix(low, "https://"):
		if !start(s, "") {
			return fail("No pude abrir esa página.")
		}
		return say("Abrí %s.", s)
	}
	if k, ok := known[n]; ok && start(k, "") {
		return say("Abrí %s.", s)
	}
	if p, err := where(s); strings.ContainsAny(s, `\/`) || err == nil && exists(p) {
		if err != nil {
			return reply{}, err
		}
		i, err := os.Stat(p)
		if err == nil {
			if !i.IsDir() && runs.MatchString(strings.TrimRight(p, " .")) {
				return fail("%s es un programa. Para eso está la opción de comandos, que pide confirmación.", i.Name())
			}
			if !start(p, "") {
				return fail("No pude abrir %s.", p)
			}
			return say("Abrí %s.", p)
		}
		if !site.MatchString(s) {
			return fail("No encontré %s.", p)
		}
	}
	if site.MatchString(s) && !runs.MatchString(s) {
		start("https://"+s, "")
		return say("Abrí %s.", s)
	}
	if strings.Contains(s, ":") {
		return fail("No abro ese tipo de dirección.")
	}
	if l := shortcut(n); l != "" && start(l, "") {
		return say("Abrí %s.", strings.TrimSuffix(filepath.Base(l), filepath.Ext(l)))
	}
	if name, id := storeApp(n); id != "" && start("explorer.exe", `shell:AppsFolder\`+id) {
		return say("Abrí %s.", name)
	}
	if regexp.MustCompile(`^[\w .-]+$`).MatchString(n) && start(strings.TrimSuffix(n, ".exe")+".exe", "") {
		return say("Abrí %s.", s)
	}
	return fail("No encontré ningún programa que se llame %s.", s)
}

// match puntúa cuánto se parece un nombre: menor es mejor, 0 es que no.
func match(have, want string) int {
	have = plain(have)
	switch {
	case have == want:
		return 1
	case strings.HasPrefix(have, want+" "):
		return 2 + len(have)
	case strings.Contains(" "+have+" ", " "+want+" "):
		return 100 + len(have)
	case len(want) > 3 && strings.Contains(have, want):
		return 300 + len(have)
	}
	return 0
}

func shortcut(n string) string {
	best, at := "", 1<<30
	for _, v := range []string{"ProgramData", "APPDATA"} {
		filepath.WalkDir(filepath.Join(os.Getenv(v), `Microsoft\Windows\Start Menu\Programs`), func(p string, e os.DirEntry, err error) error {
			if err != nil || e.IsDir() || !strings.EqualFold(filepath.Ext(p), ".lnk") {
				return nil
			}
			b := strings.TrimSuffix(e.Name(), filepath.Ext(e.Name()))
			if x := plain(b); strings.Contains(x, "uninstall") || strings.Contains(x, "desinstal") {
				return nil
			}
			if m := match(b, n); m > 0 && m < at {
				best, at = p, m
			}
			return nil
		})
	}
	return best
}

func storeApp(n string) (string, string) {
	ctx, stop := context.WithTimeout(context.Background(), 12*time.Second)
	defer stop()
	b, _ := shell(ctx, `Get-StartApps | ForEach-Object { $_.Name + "|" + $_.AppID }`).Output()
	name, id, at := "", "", 1<<30
	for _, l := range strings.Split(string(b), "\n") {
		if x, y, ok := strings.Cut(strings.TrimSpace(l), "|"); ok {
			if m := match(x, n); m > 0 && m < at {
				name, id, at = x, y, m
			}
		}
	}
	return name, id
}

func title(h uintptr) string {
	b := make([]uint16, 400)
	call(user32, "GetWindowTextW", h, ptr(&b[0]), 400)
	return syscall.UTF16ToString(b)
}
func program(h uintptr) string {
	var pid uint32
	call(user32, "GetWindowThreadProcessId", h, ptr(&pid))
	p := call(kernel32, "OpenProcess", 0x1000, 0, uintptr(pid))
	if p == 0 {
		return ""
	}
	defer call(kernel32, "CloseHandle", p)
	b := make([]uint16, 1024)
	n := uint32(1024)
	call(kernel32, "QueryFullProcessImageNameW", p, 0, ptr(&b[0]), ptr(&n))
	return strings.TrimSuffix(strings.ToLower(filepath.Base(syscall.UTF16ToString(b))), ".exe")
}

var found []uintptr
var eachWindow = syscall.NewCallback(func(h, _ uintptr) uintptr { found = append(found, h); return 1 })
var windowsTurn = make(chan struct{}, 1)

func windows() []uintptr {
	windowsTurn <- struct{}{}
	defer func() { <-windowsTurn }()
	found = nil
	call(user32, "EnumWindows", eachWindow, 0)
	var out []uintptr
	for _, h := range found {
		c := make([]uint16, 64)
		call(user32, "GetClassNameW", h, ptr(&c[0]), 64)
		if k := syscall.UTF16ToString(c); call(user32, "IsWindowVisible", h) != 0 && title(h) != "" && k != "Progman" && k != "Shell_TrayWnd" {
			out = append(out, h)
		}
	}
	return out
}

func closeApp(d data) (reply, error) {
	n := plain(strings.TrimSuffix(d.Dato, ".exe"))
	if n == "" {
		return fail("Falta decir qué cerrar.")
	}
	exe := strings.TrimSuffix(known[n], ".exe")
	var hit []uintptr
	var open []string
	for _, h := range windows() {
		p, t := program(h), title(h)
		if p == n || exe != "" && p == exe {
			hit = append(hit, h)
		}
		open = append(open, t)
	}
	if len(hit) == 0 { // por el título, si no hay duda
		for _, h := range windows() {
			if strings.Contains(plain(title(h)), n) {
				hit = append(hit, h)
			}
		}
		if len(hit) > 1 {
			return fail("Hay %d ventanas que dicen eso. ¿Cuál? Abiertas: %s.", len(hit), strings.Join(open, "; "))
		}
	}
	if len(hit) == 0 {
		return fail("No veo eso abierto. Abiertas: %s.", strings.Join(open, "; "))
	}
	for _, h := range hit {
		call(user32, "PostMessageW", h, 0x10, 0, 0)
	}
	for i := 0; i < 15; i++ {
		time.Sleep(200 * time.Millisecond)
		left := false
		for _, h := range hit {
			left = left || call(user32, "IsWindow", h) != 0 && call(user32, "IsWindowVisible", h) != 0
		}
		if !left {
			return say("Cerré %s.", d.Dato)
		}
	}
	return say("Le pedí que se cierre, pero sigue abierto: quizás pregunta si guardar.")
}

// ---- Teclado, mouse y sonido ----

type keyInput struct {
	kind, _     uint32
	vk, scan    uint16
	flags, time uint32
	_           uint32
	extra       uintptr
	_           [8]byte
}
type mouseInput struct {
	kind, _           uint32
	dx, dy            int32
	data, flags, time uint32
	_                 uint32
	extra             uintptr
}

func press(l []keyInput) error {
	for len(l) > 0 {
		n := min(len(l), 200)
		if int(call(user32, "SendInput", uintptr(n), ptr(&l[0]), unsafe.Sizeof(l[0]))) != n {
			return errors.New("Windows no me dejó usar el teclado. Puede estar bloqueada, o adelante hay un programa de administrador.")
		}
		l = l[n:]
		time.Sleep(15 * time.Millisecond)
	}
	return nil
}

var extended = map[uint16]bool{0x21: true, 0x22: true, 0x23: true, 0x24: true, 0x25: true, 0x26: true, 0x27: true, 0x28: true, 0x2D: true, 0x2E: true, 0x5B: true, 0xAD: true, 0xAE: true, 0xAF: true, 0xB0: true, 0xB1: true, 0xB3: true}

func key(vk uint16, up bool) keyInput {
	k := keyInput{kind: 1, vk: vk, scan: uint16(call(user32, "MapVirtualKeyW", uintptr(vk), 0))}
	if extended[vk] {
		k.flags |= 1
	}
	if up {
		k.flags |= 2
	}
	return k
}
func tap(vk uint16, times int) error {
	var l []keyInput
	for i := 0; i < times; i++ {
		l = append(l, key(vk, false), key(vk, true))
	}
	return press(l)
}

func write(d data) (reply, error) {
	if d.Dato == "" {
		return fail("Falta el texto.")
	}
	var l []keyInput
	for _, u := range syscall.StringToUTF16(strings.NewReplacer("\r\n", "\n", "\x00", "").Replace(d.Dato)) {
		switch u {
		case 0:
		case '\n':
			l = append(l, key(13, false), key(13, true))
		case '\t':
			l = append(l, key(9, false), key(9, true))
		default:
			l = append(l, keyInput{kind: 1, scan: u, flags: 4}, keyInput{kind: 1, scan: u, flags: 6})
		}
	}
	return reply{Texto: "Escrito."}, press(l)
}

var names = map[string]uint16{"ctrl": 0x11, "control": 0x11, "alt": 0x12, "shift": 0x10, "mayus": 0x10, "win": 0x5B, "windows": 0x5B, "enter": 0x0D, "intro": 0x0D, "esc": 0x1B, "escape": 0x1B, "tab": 9, "espacio": 0x20, "space": 0x20,
	"backspace": 8, "borrar": 8, "delete": 0x2E, "del": 0x2E, "suprimir": 0x2E, "supr": 0x2E, "home": 0x24, "inicio": 0x24, "end": 0x23, "fin": 0x23, "pageup": 0x21, "repag": 0x21, "pagedown": 0x22, "avpag": 0x22, "insert": 0x2D,
	"up": 0x26, "arriba": 0x26, "down": 0x28, "abajo": 0x28, "left": 0x25, "izquierda": 0x25, "right": 0x27, "derecha": 0x27, "printscreen": 0x2C, "impr": 0x2C, "mas": 0xBB, "menos": 0xBD}

func parseKeys(s string) ([]uint16, error) {
	var l []uint16
	for _, p := range strings.Split(strings.ReplaceAll(plain(s), " ", ""), "+") {
		if v, ok := names[p]; ok {
			l = append(l, v)
		} else if len(p) == 1 && (p[0] >= 'a' && p[0] <= 'z' || p[0] >= '0' && p[0] <= '9') {
			l = append(l, uint16(strings.ToUpper(p)[0]))
		} else if n, err := strconv.Atoi(strings.TrimPrefix(p, "f")); err == nil && p[0] == 'f' && n >= 1 && n <= 24 {
			l = append(l, uint16(0x6F+n))
		} else {
			return nil, fmt.Errorf("No conozco la tecla «%s».", p)
		}
	}
	if len(l) > 5 {
		return nil, errors.New("Son demasiadas teclas juntas.")
	}
	return l, nil
}
func keys(d data) (reply, error) {
	l, err := parseKeys(d.Dato)
	if err != nil {
		return reply{}, err
	}
	var in []keyInput
	for _, v := range l {
		in = append(in, key(v, false))
	}
	for i := len(l) - 1; i >= 0; i-- {
		in = append(in, key(l[i], true))
	}
	return reply{Texto: "Listo."}, press(in)
}

func click(d data) (reply, error) {
	if d.X == nil || d.Y == nil || *d.X < 0 || *d.X > 1000 || *d.Y < 0 || *d.Y > 1000 {
		return fail("Faltan x e y, de 0 a 1000.")
	}
	sw, sh := int(call(user32, "GetSystemMetrics", 0)), int(call(user32, "GetSystemMetrics", 1))
	x, y := min(*d.X*sw/1000, sw-1), min(*d.Y*sh/1000, sh-1)
	if call(user32, "SetCursorPos", uintptr(x), uintptr(y)) == 0 {
		return fail("Windows no me dejó mover el mouse. Puede estar bloqueada.")
	}
	down, up, n := uint32(2), uint32(4), 1
	switch plain(d.Dato) {
	case "derecho":
		down, up = 8, 16
	case "doble":
		n = 2
	}
	var l []mouseInput
	for i := 0; i < n; i++ {
		l = append(l, mouseInput{flags: down}, mouseInput{flags: up})
	}
	time.Sleep(40 * time.Millisecond)
	if int(call(user32, "SendInput", uintptr(len(l)), ptr(&l[0]), unsafe.Sizeof(l[0]))) != len(l) {
		return fail("Windows no me dejó hacer clic.")
	}
	return say("Clic hecho.")
}

func music(d data) (reply, error) {
	v, ok := map[string]uint16{"": 0xB3, "pausa": 0xB3, "play": 0xB3, "seguir": 0xB3, "siguiente": 0xB0, "anterior": 0xB1}[plain(d.Dato)]
	if !ok {
		return fail("Puedo: pausa, siguiente o anterior.")
	}
	return reply{Texto: "Listo."}, tap(v, 1)
}

// El volumen va con las teclas del teclado: cada una mueve 2 puntos.
func volume(d data) (reply, error) {
	s := strings.TrimSpace(strings.TrimSuffix(plain(d.Dato), "%"))
	switch s {
	case "subir":
		return reply{Texto: "Subí el volumen."}, tap(0xAF, 5)
	case "bajar":
		return reply{Texto: "Bajé el volumen."}, tap(0xAE, 5)
	case "silenciar":
		return reply{Texto: "Listo."}, tap(0xAD, 1)
	}
	n, err := strconv.Atoi(s)
	if err != nil || n < 0 || n > 100 {
		return fail("El volumen va de 0 a 100, o subir, bajar o silenciar.")
	}
	if err := tap(0xAE, 50); err != nil {
		return reply{}, err
	}
	return reply{Texto: fmt.Sprintf("Volumen al %d %%.", n/2*2)}, tap(0xAF, n/2)
}

// ---- Pantalla ----

func screen(data) (reply, error) {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	sw, sh := call(user32, "GetSystemMetrics", 0), call(user32, "GetSystemMetrics", 1)
	if sw == 0 || sh == 0 {
		return fail("No hay ninguna pantalla.")
	}
	dw, dh := sw, sh
	if dw > 1600 {
		dw, dh = 1600, sh*1600/sw
	}
	src := call(user32, "GetDC", 0)
	defer call(user32, "ReleaseDC", 0, src)
	mem := call(gdi32, "CreateCompatibleDC", src)
	defer call(gdi32, "DeleteDC", mem)
	bmp := call(gdi32, "CreateCompatibleBitmap", src, dw, dh)
	defer call(gdi32, "DeleteObject", bmp)
	old := call(gdi32, "SelectObject", mem, bmp)
	call(gdi32, "SetStretchBltMode", mem, 4)
	call(gdi32, "SetBrushOrgEx", mem, 0, 0, 0)
	ok := call(gdi32, "StretchBlt", mem, 0, 0, dw, dh, src, 0, 0, sw, sh, 0x40CC0020)
	call(gdi32, "SelectObject", mem, old)
	if ok == 0 {
		return fail("No pude ver la pantalla. Puede estar bloqueada.")
	}
	h := struct {
		size          uint32
		w, h          int32
		planes, bits  uint16
		comp, img     uint32
		xp, yp        int32
		used, imp, pd uint32
	}{size: 40, w: int32(dw), h: -int32(dh), planes: 1, bits: 32}
	b := make([]byte, dw*dh*4)
	if call(gdi32, "GetDIBits", mem, bmp, 0, dh, ptr(&b[0]), ptr(&h), 0) == 0 {
		return fail("No pude ver la pantalla.")
	}
	for i := 0; i < len(b); i += 4 {
		b[i], b[i+2], b[i+3] = b[i+2], b[i], 255
	}
	var out bytes.Buffer
	if err := jpeg.Encode(&out, &image.RGBA{Pix: b, Stride: int(dw) * 4, Rect: image.Rect(0, 0, int(dw), int(dh))}, &jpeg.Options{Quality: 62}); err != nil {
		return reply{}, err
	}
	return reply{Texto: "Pantalla.", Archivo: attach("pantalla.jpg", "image/jpeg", out.Bytes())}, nil
}

// ---- Portapapeles ----

func clip(f func() error) error {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	for i := 0; ; i++ { // otro programa puede tenerlo tomado un instante
		if call(user32, "OpenClipboard", 0) != 0 {
			break
		}
		if i == 10 {
			return errors.New("Otro programa está usando el portapapeles.")
		}
		time.Sleep(50 * time.Millisecond)
	}
	defer call(user32, "CloseClipboard")
	return f()
}
func readClip() (t string, err error) {
	err = clip(func() error {
		h := call(user32, "GetClipboardData", 13)
		if h == 0 {
			return nil
		}
		n := call(kernel32, "GlobalSize", h) / 2
		b := make([]uint16, min(n, 20000))
		if p := call(kernel32, "GlobalLock", h); p != 0 && len(b) > 0 {
			call(kernel32, "RtlMoveMemory", ptr(&b[0]), p, uintptr(len(b)*2))
			call(kernel32, "GlobalUnlock", h)
		}
		t = syscall.UTF16ToString(b)
		return nil
	})
	return
}
func writeClip(s string) error {
	return clip(func() error {
		b := syscall.StringToUTF16(strings.ReplaceAll(strings.ReplaceAll(s, "\x00", ""), "\n", "\r\n"))
		h := call(kernel32, "GlobalAlloc", 2, uintptr(len(b)*2))
		p := call(kernel32, "GlobalLock", h)
		if h == 0 || p == 0 {
			return errors.New("No hay memoria.")
		}
		call(kernel32, "RtlMoveMemory", p, ptr(&b[0]), uintptr(len(b)*2))
		call(kernel32, "GlobalUnlock", h)
		call(user32, "EmptyClipboard")
		if call(user32, "SetClipboardData", 13, h) == 0 {
			call(kernel32, "GlobalFree", h)
			return errors.New("No pude copiarlo.")
		}
		return nil
	})
}

// ---- Guardar cifrado con la cuenta de Windows ----

type blob struct {
	n uint32
	p *byte
}

func dpapi(name string, b []byte) ([]byte, error) {
	if len(b) == 0 {
		return nil, errors.New("vacío")
	}
	in, out := blob{uint32(len(b)), &b[0]}, blob{}
	if call(crypt32, name, ptr(&in), 0, 0, 0, 0, 1, ptr(&out)) == 0 {
		return nil, errors.New("Windows no pudo cifrar")
	}
	defer call(kernel32, "LocalFree", ptr(out.p))
	return bytes.Clone(unsafe.Slice(out.p, out.n)), nil
}
func protect(b []byte) ([]byte, error)   { return dpapi("CryptProtectData", b) }
func unprotect(b []byte) ([]byte, error) { return dpapi("CryptUnprotectData", b) }

// ---- Arrancar con Windows ----

const runKey = `Software\Microsoft\Windows\CurrentVersion\Run`
const hkcu = 0x80000001

func canAutostart() bool { return true }
func autostart() bool {
	return call(advapi32, "RegGetValueW", hkcu, ptr(w(runKey)), ptr(w("ADA")), 2, 0, 0, 0) == 0
}
func setAutostart(on bool) error {
	if !on {
		call(advapi32, "RegDeleteKeyValueW", hkcu, ptr(w(runKey)), ptr(w("ADA")))
		return nil
	}
	p, err := os.Executable()
	if err != nil {
		return err
	}
	v := syscall.StringToUTF16(`"` + p + `" --fondo`)
	if call(advapi32, "RegSetKeyValueW", hkcu, ptr(w(runKey)), ptr(w("ADA")), 1, ptr(&v[0]), uintptr(len(v)*2)) != 0 {
		return errors.New("Windows no me dejó.")
	}
	return nil
}
