//go:build !windows

package main

import (
	"context"
	"os"
	"os/exec"
	"os/signal"
	"runtime"
	"strings"
	"syscall"
)

// En Linux y Mac: archivos, comandos, abrir y estado.

func init() {
	actions["estado"] = func(data) (reply, error) {
		b, _ := exec.Command("uptime").Output()
		return say("%s. %s", systemName(), strings.TrimSpace(string(b)))
	}
	actions["abrir"] = func(d data) (reply, error) {
		s := strings.TrimSpace(d.Dato)
		if !strings.HasPrefix(s, "https://") && !strings.HasPrefix(s, "http://") {
			p, err := where(s)
			if err != nil {
				return reply{}, err
			}
			if i, err := os.Stat(p); err != nil || i.Mode().IsRegular() && i.Mode()&0o111 != 0 {
				return fail("No encontré %s, o es un programa: para eso está el comando.", s)
			}
			s = p
		}
		if exec.Command(opener(), s).Start() != nil {
			return fail("No pude abrir %s.", s)
		}
		return say("Abrí %s.", s)
	}
}

func opener() string {
	if runtime.GOOS == "darwin" {
		return "open"
	}
	return "xdg-open"
}
func shell(ctx context.Context, s string) *exec.Cmd { return exec.CommandContext(ctx, "sh", "-c", s) }
func systemName() string {
	if runtime.GOOS == "darwin" {
		return "macOS"
	}
	return "Linux"
}
func openPage(u string)                  { exec.Command(opener(), u).Start() }
func protect(b []byte) ([]byte, error)   { return b, nil } // el archivo ya es solo de la persona (0600)
func unprotect(b []byte) ([]byte, error) { return b, nil }
func autostart() bool                    { return false }
func setAutostart(bool) error            { return nil }
func canAutostart() bool                 { return false }
func prepare()                           {}
func waitEnd(quit chan struct{}) {
	s := make(chan os.Signal, 1)
	signal.Notify(s, os.Interrupt, syscall.SIGTERM)
	select {
	case <-s:
	case <-quit:
	}
}
