package main

import (
	"bytes"
	"encoding/base64"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/url"
	"regexp"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// cloudError es algo que se le puede mostrar a la persona. login: hay que volver a entrar.
type cloudError struct {
	msg   string
	login bool
}

func (e *cloudError) Error() string { return e.msg }

type cloud struct {
	url, key string
	mu       sync.Mutex
	access   string
	refresh  string
	until    time.Time
	drift    atomic.Int64 // cuánto adelanta la base respecto de este reloj, en ms
	saved    func(refresh string)
}

var web = &http.Client{Timeout: 25 * time.Second, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }}

func (c *cloud) now() int64 { return time.Now().UnixMilli() + c.drift.Load() }

func (c *cloud) call(method, path, token string, body any, prefer string) ([]byte, error) {
	var r io.Reader
	if body != nil {
		b, _ := json.Marshal(body)
		r = bytes.NewReader(b)
	}
	q, err := http.NewRequest(method, c.url+path, r)
	if err != nil {
		return nil, &cloudError{"La dirección de la base no sirve.", true}
	}
	q.Header.Set("apikey", c.key)
	q.Header.Set("content-type", "application/json")
	if token != "" {
		q.Header.Set("authorization", "Bearer "+token)
	}
	if prefer != "" {
		q.Header.Set("prefer", prefer)
	}
	p, err := web.Do(q)
	if err != nil {
		return nil, &cloudError{"No hay conexión con tu base. Si pasó una semana sin uso, Supabase la pausa: se reanuda desde su página.", false}
	}
	defer p.Body.Close()
	if t, err := http.ParseTime(p.Header.Get("Date")); err == nil {
		c.drift.Store(t.UnixMilli() - time.Now().UnixMilli())
	}
	b, err := io.ReadAll(io.LimitReader(p.Body, 40<<20))
	if err != nil {
		return nil, &cloudError{"Se cortó la conexión.", false}
	}
	if p.StatusCode/100 == 2 {
		return b, nil
	}
	var j struct {
		ErrorCode string `json:"error_code"`
		Code      any    `json:"code"`
	}
	json.Unmarshal(b, &j)
	what, _ := j.Code.(string)
	if j.ErrorCode != "" {
		what = j.ErrorCode
	}
	switch {
	case what == "invalid_credentials":
		return nil, &cloudError{"El correo o la contraseña no coinciden.", true}
	case what == "email_not_confirmed":
		return nil, &cloudError{"Falta confirmar el correo: abrí el mensaje que te mandó Supabase.", true}
	case strings.HasPrefix(what, "refresh_token"), what == "session_not_found", what == "bad_jwt":
		return nil, &cloudError{"Se venció el ingreso. Entrá de nuevo.", true}
	case what == "42P01", what == "PGRST205":
		return nil, &cloudError{"Faltan las tablas: en el teléfono, Mis equipos, tocá Copiar el SQL y corrélo en tu proyecto.", false}
	case what == "42501":
		return nil, &cloudError{"La base no da permiso: volvé a correr el SQL.", false}
	case p.StatusCode == 401 && token == "":
		return nil, &cloudError{"La clave pública no es válida.", true}
	case p.StatusCode == 401:
		c.mu.Lock()
		if c.access == token {
			c.until = time.Time{} // la próxima vez renueva
		}
		c.mu.Unlock()
		return nil, &cloudError{"Se venció el ingreso.", false}
	case p.StatusCode == 540:
		return nil, &cloudError{"Tu proyecto de Supabase está pausado. Se reanuda desde su página.", false}
	}
	return nil, &cloudError{"Supabase contestó con un error (" + p.Status + ").", false}
}

func (c *cloud) take(b []byte) error {
	var j struct {
		Access  string `json:"access_token"`
		Refresh string `json:"refresh_token"`
		In      int    `json:"expires_in"`
	}
	if json.Unmarshal(b, &j) != nil || j.Access == "" {
		return &cloudError{"Supabase contestó algo raro.", false}
	}
	c.access, c.refresh, c.until = j.Access, j.Refresh, time.Now().Add(time.Duration(j.In)*time.Second)
	if c.saved != nil {
		c.saved(j.Refresh)
	}
	return nil
}

func (c *cloud) signIn(email, password string) error {
	b, err := c.call("POST", "/auth/v1/token?grant_type=password", "", map[string]string{"email": email, "password": password}, "")
	if err != nil {
		return err
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.take(b)
}

func (c *cloud) token() (string, error) {
	c.mu.Lock()
	defer c.mu.Unlock()
	if time.Until(c.until) > time.Minute {
		return c.access, nil
	}
	b, err := c.call("POST", "/auth/v1/token?grant_type=refresh_token", "", map[string]string{"refresh_token": c.refresh}, "")
	if err == nil {
		err = c.take(b)
	}
	return c.access, err
}

func (c *cloud) data(method, path string, body any, prefer string) ([]byte, error) {
	t, err := c.token()
	if err != nil {
		return nil, err
	}
	return c.call(method, "/rest/v1/"+path, t, body, prefer)
}

func (c *cloud) announce(id, data string) error {
	_, err := c.data("POST", "dispositivos?on_conflict=id", map[string]string{"id": id, "datos": data, "visto": "now"}, "resolution=merge-duplicates,return=minimal")
	return err
}

// beat avisa que sigue prendida. false: la sacaron de la lista desde el teléfono.
func (c *cloud) beat(id string) (bool, error) {
	b, err := c.data("PATCH", "dispositivos?id=eq."+id+"&select=id", map[string]string{"visto": "now"}, "return=representation")
	if err != nil {
		return false, err
	}
	var l []any
	if json.Unmarshal(b, &l) != nil {
		return false, errors.New("respuesta rara")
	}
	return len(l) > 0, nil
}
func (c *cloud) forget(id string) error {
	_, err := c.data("DELETE", "dispositivos?id=eq."+id, nil, "return=minimal")
	return err
}

type order struct{ ID, Pedido string }

func (c *cloud) orders(id string) ([]order, error) {
	b, err := c.data("GET", "ordenes?select=id,pedido&para=eq."+id+"&respuesta=is.null&order=created_at.asc&limit=5", nil, "")
	if err != nil {
		return nil, err
	}
	var l []order
	if json.Unmarshal(b, &l) != nil {
		return nil, &cloudError{"Supabase contestó algo raro.", false}
	}
	return l, nil
}
func (c *cloud) answer(id, data string) error {
	_, err := c.data("PATCH", "ordenes?id=eq."+url.QueryEscape(id), map[string]string{"respuesta": data}, "return=minimal")
	return err
}

// problem dice qué tienen de malo los datos pegados.
func problem(u, key string) string {
	if !regexp.MustCompile(`^(https://[a-z0-9.-]+(:\d+)?|http://127\.0\.0\.1:\d+(/[a-z]+)?)$`).MatchString(u) {
		return "La dirección tiene que ser como https://abcd.supabase.co"
	}
	role := ""
	if p := strings.Split(key, "."); len(p) == 3 {
		b, _ := base64.RawURLEncoding.DecodeString(p[1])
		var j struct{ Role string }
		json.Unmarshal(b, &j)
		role = j.Role
	}
	if strings.HasPrefix(key, "sb_secret_") || role == "service_role" {
		return "Esa es la clave secreta y no se puede usar acá. Copiá la pública (publishable o anon)."
	}
	if key == "" {
		return "Falta la clave pública."
	}
	return ""
}
