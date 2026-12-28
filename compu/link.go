package main

import (
	"crypto/aes"
	"crypto/cipher"
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"regexp"
	"strings"
)

// Igual que Link.kt en el teléfono: si algo cambia acá, cambia allá.

const abc = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

func cleanCode(s string) string {
	s = strings.NewReplacer("O", "0", "I", "1", "L", "1").Replace(strings.ToUpper(s))
	return strings.Map(func(r rune) rune {
		if strings.ContainsRune(abc, r) {
			return r
		}
		return -1
	}, s)
}
func validCode(s string) bool { return len(cleanCode(s)) == 24 }

func linkKey(code string) []byte {
	mac := func(k, d []byte) []byte { h := hmac.New(sha256.New, k); h.Write(d); return h.Sum(nil) }
	return mac(mac([]byte("ada-equipos-v1"), []byte(cleanCode(code))), append([]byte("ordenes"), 1))
}

func box(key []byte) cipher.AEAD {
	b, err := aes.NewCipher(key)
	if err != nil {
		panic(err)
	}
	g, _ := cipher.NewGCM(b)
	return g
}
func seal(key []byte, text, about string) string {
	iv := make([]byte, 12)
	rand.Read(iv)
	return base64.StdEncoding.EncodeToString(box(key).Seal(iv, iv, []byte(text), []byte(about)))
}
func open(key []byte, data, about string) ([]byte, error) {
	b, err := base64.StdEncoding.DecodeString(data)
	if err != nil || len(b) < 28 {
		return nil, errors.New("dañado")
	}
	return box(key).Open(nil, b[:12], b[12:], []byte(about))
}

type invite struct{ U, K, C string }

func readInvite(s string) (invite, bool) {
	var i invite
	m := regexp.MustCompile(`ADA1\.([A-Za-z0-9_-]+)`).FindStringSubmatch(s)
	if m == nil {
		return i, false
	}
	b, err := base64.RawURLEncoding.DecodeString(m[1])
	if err != nil || json.Unmarshal(b, &i) != nil {
		return i, false
	}
	return i, validCode(i.C)
}

func newID() string {
	b := make([]byte, 16)
	rand.Read(b)
	b[6], b[8] = b[6]&15|64, b[8]&63|128
	return fmt.Sprintf("%x-%x-%x-%x-%x", b[:4], b[4:6], b[6:8], b[8:10], b[10:])
}
