package main

import (
	"encoding/base64"
	"encoding/hex"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

const testCode = "ABCD-EFGH-JKMN-PQRS-TVWX-YZ01"

func TestLink(t *testing.T) {
	k := linkKey(" abcd-efgh-jkmn-pqrs-tvwx-yzoi ") // O por 0, I por 1
	// Los mismos valores están en LinkTest.kt
	if hex.EncodeToString(k) != vectorKey {
		t.Fatal(hex.EncodeToString(k))
	}
	b, err := open(k, vectorBox, "pedido|1|2")
	if err != nil || string(b) != "¡Hola, compu!" {
		t.Fatal(err, string(b))
	}
	if _, err := open(k, vectorBox, "pedido|1|3"); err == nil {
		t.Fatal("aceptó una orden para otro equipo")
	}
	i, ok := readInvite("Tomá: " + "ADA1." + base64.RawURLEncoding.EncodeToString([]byte(`{"u":"https://a.supabase.co","k":"x","c":"`+cleanCode(testCode)+`"}`)) + " chau")
	if !ok || i.U != "https://a.supabase.co" || i.K != "x" || !validCode(i.C) {
		t.Fatal(i)
	}
}

func TestSeen(t *testing.T) {
	s := &seen{}
	if !s.first("a", 1_000_000) || s.first("a", 1_000_000) || s.first("b", 1_000_000-fresh-1) || !s.first("c", 1_000_000-10) {
		t.Fatal("repitió o rechazó mal")
	}
}

func TestFiles(t *testing.T) {
	h := t.TempDir()
	t.Setenv("HOME", h)
	t.Setenv("USERPROFILE", h)
	for _, bad := range []string{`\\malo\c`, "//malo/c", `/\malo\c`, `C:\a.txt:b`} {
		if p, err := where(bad); err == nil {
			t.Error(bad, p)
		}
	}
	b := base64.StdEncoding.EncodeToString([]byte("hola"))
	for _, want := range []string{"_.._x.txt", "_.._x (2).txt"} {
		r, err := keep(data{Dato: `..\/../x.txt`, Archivo: b})
		if err != nil || !strings.Contains(r.Texto, filepath.Join("ADA", "")) {
			t.Fatal(r, err)
		}
		_ = want
	}
	l, _ := os.ReadDir(filepath.Join(h, "Downloads", "ADA"))
	if len(l) != 2 || strings.ContainsAny(l[0].Name(), `/\`) {
		t.Fatal(l)
	}
	r, err := bring(data{Dato: "Descargas/ADA/" + l[0].Name()})
	if err != nil || r.Archivo.Datos != b {
		t.Fatal(err)
	}
	r, _ = search(data{Dato: "X.TXT"})
	if strings.Count(r.Texto, "x") < 2 {
		t.Fatal(r.Texto)
	}
	os.WriteFile(filepath.Join(h, "grande"), make([]byte, maxFile+1), 0o600)
	if _, err := bring(data{Dato: "grande"}); err == nil {
		t.Fatal("mandó uno enorme")
	}
}

func TestProblem(t *testing.T) {
	secret := "h." + base64.RawURLEncoding.EncodeToString([]byte(`{"role":"service_role"}`)) + ".f"
	for _, x := range [][2]string{{"https://a.supabase.co", "sb_secret_x"}, {"https://a.supabase.co", secret}, {"http://a.supabase.co", "x"}, {"https://a.co/x?y", "x"}} {
		if problem(x[0], x[1]) == "" {
			t.Error(x)
		}
	}
	if p := problem("https://a.supabase.co", "sb_publishable_x"); p != "" {
		t.Error(p)
	}
}
