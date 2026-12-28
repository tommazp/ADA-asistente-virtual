package main

import (
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"sync"
	"time"
)

type data struct {
	Dato    string `json:"dato"`
	X       *int   `json:"x"`
	Y       *int   `json:"y"`
	Archivo string `json:"archivo"`
}
type file struct {
	Nombre string `json:"nombre"`
	Tipo   string `json:"tipo"`
	Datos  string `json:"datos"`
}
type reply struct {
	OK      bool   `json:"ok"`
	Texto   string `json:"texto"`
	Archivo *file  `json:"archivo,omitempty"`
	after   func() // lo que corta la conexión se hace después de contestar
}

func attach(name, kind string, b []byte) *file {
	return &file{name, kind, base64.StdEncoding.EncodeToString(b)}
}

const fresh = 120_000 // ms que vale una orden

// groups son los permisos que se ven en la página. Lo que no está acá se puede siempre.
var groups = []struct {
	ID, Title, About string
	Actions          []string
}{
	{"pantalla", "Ver la pantalla", "Capturas, y verla en vivo desde el teléfono.", []string{"pantalla"}},
	{"control", "Usar el teclado y el mouse", "Escribir, atajos y clics.", []string{"escribir", "teclas", "clic"}},
	{"archivos", "Archivos", "Buscar, listar, llevar al teléfono y recibir.", []string{"listar", "buscar", "traer", "guardar"}},
	{"portapapeles", "Portapapeles", "Leer lo copiado y copiar texto.", []string{"leer_portapapeles", "copiar"}},
	{"comandos", "Ejecutar comandos", "Lo más poderoso: con esto puede hacer cualquier cosa que puedas hacer vos.", []string{"comando"}},
	{"energia", "Bloquear, suspender y apagar", "", []string{"bloquear", "suspender", "apagar", "reiniciar"}},
}
var always = []string{"estado", "abrir", "cerrar", "musica", "volumen"}

func allowed(off map[string]bool) []string {
	out := []string{}
	add := func(l []string) {
		for _, a := range l {
			if _, ok := actions[a]; ok {
				out = append(out, a)
			}
		}
	}
	add(always)
	for _, g := range groups {
		if !off[g.ID] {
			add(g.Actions)
		}
	}
	return out
}

// agent recibe las órdenes de los otros equipos y las cumple.
type agent struct {
	c     *cloud
	key   []byte
	id    string
	name  string
	allow func() []string
	seen  *seen
	say   func(state, detail string)
	stop  chan struct{}
	nudge chan struct{} // cambió un permiso
	busy  chan struct{}
}

// seen recuerda las órdenes hechas, también después de reiniciar.
type seen struct {
	mu   sync.Mutex
	IDs  []string
	Last int64
	save func()
}

func (s *seen) first(id string, t int64) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	if t < s.Last-fresh {
		return false
	}
	for _, x := range s.IDs {
		if x == id {
			return false
		}
	}
	if s.IDs = append(s.IDs, id); len(s.IDs) > 300 {
		s.IDs = s.IDs[len(s.IDs)-300:]
	}
	s.Last = max(s.Last, t)
	if s.save != nil {
		s.save()
	}
	return true
}

func (a *agent) announce() error {
	b, _ := json.Marshal(map[string]any{"nombre": a.name, "sistema": systemName(), "clase": "compu", "permite": a.allow()})
	return a.c.announce(a.id, seal(a.key, string(b), "equipo|"+a.id))
}

var errRemoved = errors.New("quitada")

func (a *agent) run() error {
	fails := 0
	var beat, last time.Time
	known := false
	for {
		err := func() error {
			if !known {
				if err := a.announce(); err != nil {
					return err
				}
				known, beat = true, time.Now()
			} else if time.Since(beat) > 30*time.Second {
				ok, err := a.c.beat(a.id)
				if err != nil {
					return err
				}
				if !ok {
					return errRemoved
				}
				beat = time.Now()
			}
			n, err := a.serve()
			if n > 0 {
				last = time.Now()
			}
			return err
		}()
		wait := 3 * time.Second
		if q := time.Since(last); q < time.Minute {
			wait = 500 * time.Millisecond
		} else if q < 10*time.Minute {
			wait = 1500 * time.Millisecond
		}
		if err != nil {
			var ce *cloudError
			if err == errRemoved || errors.As(err, &ce) && ce.login {
				return err
			}
			a.say("esperando", err.Error())
			wait = min(time.Minute, 3*time.Second<<min(fails, 5))
			fails++
		} else {
			fails = 0
			a.say("conectada", "")
		}
		select {
		case <-a.stop:
			return nil
		case <-a.nudge:
			known = false
		case <-time.After(wait):
		}
	}
}

func (a *agent) serve() (int, error) {
	l, err := a.c.orders(a.id)
	n := 0
	for _, o := range l {
		b, err := open(a.key, o.Pedido, "pedido|"+o.ID+"|"+a.id)
		var p struct {
			T      int64
			Accion string
			Datos  data
		}
		if err != nil || json.Unmarshal(b, &p) != nil || !a.seen.first(o.ID, p.T) {
			continue
		}
		n++
		if d := a.c.now() - p.T; d > fresh || d < -fresh {
			a.send(o.ID, reply{Texto: "La orden llegó tarde y no la hice."})
			continue
		}
		a.busy <- struct{}{}
		go func() {
			defer func() { <-a.busy }()
			r := a.do(p.Accion, p.Datos)
			a.send(o.ID, r)
			if r.after != nil {
				r.after()
			}
		}()
	}
	return n, err
}

func (a *agent) send(id string, r reply) {
	b, _ := json.Marshal(r)
	s := seal(a.key, string(b), "respuesta|"+id+"|"+a.id)
	for i := 0; i < 3; i++ {
		if a.c.answer(id, s) == nil {
			return
		}
		time.Sleep(time.Second)
	}
}

func (a *agent) do(action string, d data) (r reply) {
	defer func() {
		if e := recover(); e != nil {
			log.Println("falló", action, e)
			r = reply{Texto: "No pude hacerlo."}
		}
	}()
	ok := false
	for _, x := range a.allow() {
		ok = ok || x == action
	}
	if !ok {
		return reply{Texto: "En esta compu eso está desactivado."}
	}
	r, err := actions[action](d)
	if err != nil {
		return reply{Texto: err.Error()}
	}
	r.OK = true
	return r
}

func say(f string, a ...any) (reply, error)  { return reply{Texto: fmt.Sprintf(f, a...)}, nil }
func fail(f string, a ...any) (reply, error) { return reply{}, fmt.Errorf(f, a...) }
