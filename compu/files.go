package main

import (
	"bytes"
	"context"
	"encoding/base64"
	"fmt"
	"io/fs"
	"mime"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"time"
	"unicode/utf8"
)

const maxFile = 4_000_000

// actions es todo lo que esta compu sabe hacer; cada sistema suma lo suyo.
var actions = map[string]func(data) (reply, error){
	"listar": list, "buscar": search, "traer": bring, "guardar": keep, "comando": command,
}

func plain(s string) string {
	return strings.NewReplacer("á", "a", "é", "e", "í", "i", "ó", "o", "ú", "u", "ü", "u").Replace(strings.ToLower(strings.TrimSpace(s)))
}

func home() string { h, _ := os.UserHomeDir(); return h }

// where entiende «Descargas», rutas completas y rutas desde la carpeta personal.
func where(s string) (string, error) {
	s = strings.Trim(strings.TrimSpace(s), `"`)
	if strings.HasPrefix(strings.ReplaceAll(s, `\`, "/"), "//") {
		return "", fmt.Errorf("No abro carpetas de red.")
	}
	if strings.Contains(s[min(len(s), 2):], ":") {
		return "", fmt.Errorf("Esa ruta no es válida.")
	}
	first, rest, _ := strings.Cut(filepath.ToSlash(s), "/")
	if d, ok := map[string]string{"descargas": "Downloads", "documentos": "Documents", "escritorio": "Desktop", "imagenes": "Pictures", "musica": "Music", "videos": "Videos", "~": ""}[plain(first)]; ok {
		p := filepath.Join(home(), d)
		if _, err := os.Stat(p); err != nil { // con OneDrive cambian de lugar
			if q := filepath.Join(home(), "OneDrive", d); exists(q) {
				p = q
			}
		}
		return filepath.Join(p, rest), nil
	}
	if !filepath.IsAbs(s) {
		s = filepath.Join(home(), s)
	}
	return filepath.Clean(s), nil
}
func exists(p string) bool { _, err := os.Stat(p); return err == nil }

func size(n int64) string {
	switch {
	case n < 1000:
		return fmt.Sprintf("%d bytes", n)
	case n < 1_000_000:
		return fmt.Sprintf("%d KB", n/1000)
	case n < 1_000_000_000:
		return fmt.Sprintf("%.1f MB", float64(n)/1e6)
	}
	return fmt.Sprintf("%.1f GB", float64(n)/1e9)
}

func list(d data) (reply, error) {
	p, err := where(d.Dato)
	if err != nil {
		return reply{}, err
	}
	l, err := os.ReadDir(p)
	if err != nil {
		return fail("No pude abrir la carpeta %s.", p)
	}
	sort.SliceStable(l, func(i, j int) bool { return l[i].IsDir() && !l[j].IsDir() })
	var b strings.Builder
	n := 0
	for _, e := range l {
		if strings.HasPrefix(e.Name(), ".") || strings.HasPrefix(e.Name(), "NTUSER") || e.Name() == "desktop.ini" {
			continue
		}
		if n++; n > 150 {
			continue
		}
		if e.IsDir() {
			fmt.Fprintf(&b, "%s%c\n", e.Name(), filepath.Separator)
		} else if i, err := e.Info(); err == nil {
			fmt.Fprintf(&b, "%s (%s)\n", e.Name(), size(i.Size()))
		}
	}
	if n > 150 {
		fmt.Fprintf(&b, "y %d más\n", n-150)
	}
	if n == 0 {
		return say("La carpeta %s está vacía.", p)
	}
	return say("%s\n%s", p, b.String())
}

func search(d data) (reply, error) {
	words := strings.Fields(plain(d.Dato))
	if len(words) == 0 {
		return fail("Falta decir qué buscar.")
	}
	type hit struct {
		p string
		t time.Time
		n int64
	}
	var hits []hit
	end := time.Now().Add(15 * time.Second)
	cut := false
	filepath.WalkDir(home(), func(p string, e fs.DirEntry, err error) error {
		if err != nil {
			return nil
		}
		if time.Now().After(end) || len(hits) >= 400 {
			cut = true
			return filepath.SkipAll
		}
		n := e.Name()
		if e.IsDir() && p != home() && (strings.HasPrefix(n, ".") || n == "AppData" || n == "node_modules") {
			return filepath.SkipDir
		}
		f := plain(n)
		for _, w := range words {
			if !strings.Contains(f, w) {
				return nil
			}
		}
		if i, err := e.Info(); err == nil {
			hits = append(hits, hit{p, i.ModTime(), i.Size()})
		}
		return nil
	})
	if len(hits) == 0 {
		return say("No encontré nada con ese nombre en tu carpeta personal.")
	}
	sort.Slice(hits, func(i, j int) bool { return hits[i].t.After(hits[j].t) })
	var b strings.Builder
	for i, h := range hits {
		if i == 25 {
			fmt.Fprintf(&b, "y %d más\n", len(hits)-25)
			break
		}
		fmt.Fprintf(&b, "%s (%s, %s)\n", h.p, size(h.n), h.t.Format("02/01/2006"))
	}
	if cut {
		b.WriteString("La búsqueda se cortó antes de recorrer todo.")
	}
	return say("%s", b.String())
}

func bring(d data) (reply, error) {
	p, err := where(d.Dato)
	if err != nil {
		return reply{}, err
	}
	i, err := os.Stat(p)
	if err != nil || !i.Mode().IsRegular() {
		return fail("No encontré el archivo %s.", p)
	}
	if i.Size() > maxFile {
		return fail("%s pesa %s y puedo mandar hasta 4 MB.", i.Name(), size(i.Size()))
	}
	b, err := os.ReadFile(p)
	if err != nil {
		return fail("No pude leer %s.", p)
	}
	kind := mime.TypeByExtension(filepath.Ext(p))
	if kind == "" {
		kind = "application/octet-stream"
	}
	return reply{Texto: "Mandé " + i.Name() + ".", Archivo: attach(i.Name(), kind, b)}, nil
}

var badName = regexp.MustCompile(`[\\/:*?"<>|\x00-\x1f]`)

func keep(d data) (reply, error) {
	b, err := base64.StdEncoding.DecodeString(d.Archivo)
	if err != nil || len(b) == 0 || len(b) > maxFile {
		return fail("El archivo llegó dañado o pasa de 4 MB.")
	}
	n := strings.Trim(badName.ReplaceAllString(d.Dato, "_"), ". ")
	if r := []rune(n); len(r) > 120 {
		n = string(r[len(r)-120:])
	}
	if n == "" {
		n = "archivo"
	}
	down, _ := where("Descargas")
	dir := filepath.Join(down, "ADA")
	if os.MkdirAll(dir, 0o755) != nil {
		return fail("No pude crear la carpeta %s.", dir)
	}
	ext := filepath.Ext(n)
	for i := 1; i < 200; i++ {
		p := filepath.Join(dir, n)
		if i > 1 {
			p = filepath.Join(dir, fmt.Sprintf("%s (%d)%s", strings.TrimSuffix(n, ext), i, ext))
		}
		f, err := os.OpenFile(p, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0o644) // nunca pisa otro
		if os.IsExist(err) {
			continue
		}
		if err != nil {
			break
		}
		_, err = f.Write(b)
		if e := f.Close(); err != nil || e != nil {
			break
		}
		return say("Quedó en %s.", p)
	}
	return fail("No pude guardarlo.")
}

type capped struct {
	b    bytes.Buffer
	lost bool
}

func (c *capped) Write(p []byte) (int, error) {
	if left := 40_000 - c.b.Len(); len(p) > left {
		c.b.Write(p[:left])
		c.lost = true
	} else {
		c.b.Write(p)
	}
	return len(p), nil
}

func command(d data) (reply, error) {
	if strings.TrimSpace(d.Dato) == "" {
		return fail("Falta el comando.")
	}
	ctx, stop := context.WithTimeout(context.Background(), 50*time.Second)
	defer stop()
	c := shell(ctx, d.Dato)
	c.Dir = home()
	c.WaitDelay = 2 * time.Second
	var out capped
	c.Stdout, c.Stderr = &out, &out
	err := c.Run()
	b := out.b.Bytes()
	for len(b) > 0 && !utf8.Valid(b[max(0, len(b)-4):]) && len(b) > out.b.Len()-4 {
		b = b[:len(b)-1]
	}
	t := strings.TrimSpace(strings.ToValidUTF8(string(b), "?"))
	if r := []rune(t); len(r) > 9000 {
		t = string(r[:9000])
		out.lost = true
	}
	if out.lost {
		t += "\n(sigue, pero es muy largo)"
	}
	if ctx.Err() != nil {
		return fail("Lo corté a los 50 segundos. Hasta ahí decía:\n%s", t)
	}
	if e, ok := err.(*exec.ExitError); ok {
		return fail("Terminó con error %d.\n%s", e.ExitCode(), t)
	}
	if err != nil {
		return fail("No pude ejecutarlo.")
	}
	if t == "" {
		t = "Hecho, sin mensajes."
	}
	return say("%s", t)
}
