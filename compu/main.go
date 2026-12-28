// ADA para la compu: recibe órdenes del teléfono de su dueño. No abre ningún puerto hacia afuera.
package main

import (
	"crypto/rand"
	"crypto/subtle"
	_ "embed"
	"encoding/hex"
	"encoding/json"
	"errors"
	"log"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

//go:embed pagina.html
var page string

type config struct {
	URL, Key, Code, Refresh, ID, Name string
	Off                               map[string]bool
	Seen                              []string
	Last                              int64
}

type app struct {
	mu            sync.Mutex
	dir           string
	cfg           config
	ag            *agent
	state, detail string
	token         string
	quit          chan struct{}
	once          sync.Once
}

func (a *app) save() { // con a.mu tomado
	b, _ := json.Marshal(a.cfg)
	b, err := protect(b)
	if err == nil {
		t := filepath.Join(a.dir, "ada.tmp")
		if err = os.WriteFile(t, b, 0o600); err == nil {
			err = os.Rename(t, filepath.Join(a.dir, "ada.dat"))
		}
	}
	if err != nil {
		log.Println("no pude guardar:", err)
	}
}
func (a *app) load() {
	if b, err := os.ReadFile(filepath.Join(a.dir, "ada.dat")); err == nil {
		if b, err = unprotect(b); err == nil {
			json.Unmarshal(b, &a.cfg)
		}
	}
	if a.cfg.Off == nil {
		a.cfg.Off = map[string]bool{}
	}
}

func (a *app) set(state, detail string) {
	a.mu.Lock()
	a.state, a.detail = state, detail
	a.mu.Unlock()
}

func (a *app) connect(c *cloud) { // con a.mu tomado
	c.saved = func(r string) { a.mu.Lock(); a.cfg.Refresh = r; a.save(); a.mu.Unlock() }
	s := &seen{IDs: a.cfg.Seen, Last: a.cfg.Last}
	s.save = func() {
		a.mu.Lock()
		a.cfg.Seen, a.cfg.Last = append([]string(nil), s.IDs...), s.Last
		a.save()
		a.mu.Unlock()
	}
	g := &agent{c: c, key: linkKey(a.cfg.Code), id: a.cfg.ID, name: a.cfg.Name, seen: s, stop: make(chan struct{}), nudge: make(chan struct{}, 1), busy: make(chan struct{}, 4)}
	g.allow = func() []string { a.mu.Lock(); defer a.mu.Unlock(); return allowed(a.cfg.Off) }
	g.say = func(state, detail string) {
		a.mu.Lock()
		if a.ag == g {
			a.state, a.detail = state, detail
		}
		a.mu.Unlock()
	}
	a.ag, a.state, a.detail = g, "conectando", ""
	go func() {
		err := g.run()
		a.mu.Lock()
		defer a.mu.Unlock()
		if err == nil || a.ag != g {
			return
		}
		a.ag, a.state, a.detail = nil, "salida", err.Error()
		if err == errRemoved {
			a.detail = "La quitaste desde el teléfono. Para usarla de nuevo, vinculala otra vez."
			a.cfg = config{Name: a.cfg.Name, Off: a.cfg.Off}
		}
		a.cfg.Refresh = ""
		a.save()
	}()
}

func (a *app) enter(link, u, key, code, email, password, name string) error {
	if i, ok := readInvite(link); ok {
		u, key, code = i.U, i.K, i.C
	} else if strings.TrimSpace(link) != "" {
		return errors.New("Ese enlace no está completo. Copialo de nuevo desde el teléfono, en Mis equipos.")
	}
	a.mu.Lock()
	if u == "" && key == "" && code == "" { // solo volver a entrar
		u, key, code = a.cfg.URL, a.cfg.Key, a.cfg.Code
	}
	a.mu.Unlock()
	u, key, name = strings.TrimRight(strings.TrimSpace(u), "/"), strings.TrimSpace(key), strings.TrimSpace(name)
	if u == "" {
		return errors.New("Falta el enlace del teléfono.")
	}
	if p := problem(u, key); p != "" {
		return errors.New(p)
	}
	if !validCode(code) {
		return errors.New("El código tiene que tener 24 letras y números.")
	}
	if name == "" {
		name = hostName()
	}
	c := &cloud{url: u, key: key}
	if err := c.signIn(strings.TrimSpace(email), password); err != nil {
		return err
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.ag != nil {
		close(a.ag.stop)
	}
	if a.cfg.ID == "" || a.cfg.URL != u {
		a.cfg.ID = newID()
	}
	a.cfg.URL, a.cfg.Key, a.cfg.Code, a.cfg.Name, a.cfg.Refresh = u, key, cleanCode(code), name, c.refresh
	a.save()
	a.connect(c)
	return nil
}

func (a *app) leave() {
	a.mu.Lock()
	g := a.ag
	a.ag, a.state, a.detail = nil, "salida", ""
	a.cfg = config{Name: a.cfg.Name, Off: a.cfg.Off}
	a.save()
	a.mu.Unlock()
	if g != nil {
		close(g.stop)
		g.c.saved = nil
		g.c.forget(g.id)
	}
}

func hostName() string {
	n, _ := os.Hostname()
	if n == "" {
		n = "Compu"
	}
	return n
}

func (a *app) status() map[string]any {
	a.mu.Lock()
	defer a.mu.Unlock()
	gs := []map[string]any{}
	for _, g := range groups {
		if _, ok := actions[g.Actions[len(g.Actions)-1]]; ok {
			gs = append(gs, map[string]any{"id": g.ID, "titulo": g.Title, "detalle": g.About, "si": !a.cfg.Off[g.ID]})
		}
	}
	name := a.cfg.Name
	if name == "" {
		name = hostName()
	}
	exe, _ := os.Executable()
	return map[string]any{"estado": a.state, "detalle": a.detail, "nombre": name, "vinculada": a.cfg.Code != "", "permisos": gs, "arranca": autostart(), "puedeArrancar": canAutostart(), "ruta": exe}
}

func (a *app) handler(host string) http.Handler {
	m := http.NewServeMux()
	m.HandleFunc("GET /{token}/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/"+a.token+"/" {
			http.NotFound(w, r)
			return
		}
		w.Header().Set("content-type", "text/html; charset=utf-8")
		w.Write([]byte(page))
	})
	m.HandleFunc("GET /{token}/estado", func(w http.ResponseWriter, r *http.Request) { json.NewEncoder(w).Encode(a.status()) })
	m.HandleFunc("POST /{token}/{que}", func(w http.ResponseWriter, r *http.Request) {
		var q map[string]string
		if r.Header.Get("content-type") != "application/json" || json.NewDecoder(http.MaxBytesReader(w, r.Body, 20000)).Decode(&q) != nil {
			http.Error(w, "", 400)
			return
		}
		var err error
		switch r.PathValue("que") {
		case "entrar":
			err = a.enter(q["enlace"], q["url"], q["clave"], q["codigo"], q["correo"], q["contrasena"], q["nombre"])
		case "salir":
			a.leave()
		case "permiso":
			a.mu.Lock()
			a.cfg.Off[q["id"]] = q["si"] != "1"
			a.save()
			if a.ag != nil {
				select {
				case a.ag.nudge <- struct{}{}:
				default:
				}
			}
			a.mu.Unlock()
		case "arranque":
			err = setAutostart(q["si"] == "1")
		case "cerrar":
			defer a.once.Do(func() { time.AfterFunc(300*time.Millisecond, func() { close(a.quit) }) })
		default:
			http.NotFound(w, r)
			return
		}
		out := map[string]string{}
		if err != nil {
			out["error"] = err.Error()
		}
		json.NewEncoder(w).Encode(out)
	})
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		h := w.Header()
		h.Set("cache-control", "no-store")
		h.Set("referrer-policy", "no-referrer")
		h.Set("x-frame-options", "DENY")
		h.Set("content-security-policy", "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; form-action 'none'; base-uri 'none'")
		// Solo quien abrió esta página desde el programa: ni otras webs ni otros nombres que apunten acá.
		t := strings.SplitN(strings.TrimPrefix(r.URL.Path, "/"), "/", 2)[0]
		if r.Host != host || subtle.ConstantTimeCompare([]byte(t), []byte(a.token)) != 1 {
			http.Error(w, "", 403)
			return
		}
		m.ServeHTTP(w, r)
	})
}

func main() {
	quiet := len(os.Args) > 1 && os.Args[1] == "--fondo"
	base, err := os.UserConfigDir()
	if err != nil {
		base = home()
	}
	a := &app{dir: filepath.Join(base, "ADA"), state: "salida", quit: make(chan struct{})}
	os.MkdirAll(a.dir, 0o700)
	where := filepath.Join(a.dir, "abierta.txt")
	// Si ya está andando, solo muestra su página.
	if b, err := os.ReadFile(where); err == nil {
		u := string(b)
		if strings.HasPrefix(u, "http://127.0.0.1:") {
			if r, err := (&http.Client{Timeout: 2 * time.Second, Transport: &http.Transport{}}).Get(u + "estado"); err == nil {
				r.Body.Close()
				if r.StatusCode == 200 {
					if !quiet {
						openPage(u)
					}
					return
				}
			}
		}
	}
	prepare()
	a.load()
	b := make([]byte, 24)
	rand.Read(b)
	a.token = hex.EncodeToString(b)
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		log.Fatal(err)
	}
	u := "http://" + l.Addr().String() + "/" + a.token + "/"
	os.WriteFile(where, []byte(u), 0o600)
	defer os.Remove(where)
	a.mu.Lock()
	if a.cfg.Refresh != "" && validCode(a.cfg.Code) {
		a.connect(&cloud{url: a.cfg.URL, key: a.cfg.Key, refresh: a.cfg.Refresh})
	}
	need := a.ag == nil
	a.mu.Unlock()
	go http.Serve(l, a.handler(l.Addr().String()))
	if !quiet || need {
		openPage(u)
	}
	waitEnd(a.quit)
}
