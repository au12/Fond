package app

import (
	"archive/zip"
	"bytes"
	"encoding/json"
	"math/rand"
	"strings"
	"testing"
)

func fondZip(manifest string) []byte {
	var buf bytes.Buffer
	zw := zip.NewWriter(&buf)
	w, _ := zw.Create("fond.json")
	w.Write([]byte(manifest))
	zw.Close()
	return buf.Bytes()
}

// A damaged backup must neither crash the restore halfway nor wipe the library it was meant to replace.
func TestRestoreDamagedBackup(t *testing.T) {
	for _, m := range []string{
		`{"version":3,"recipes":[null]}`,
		`{"version":3,"recipes":[{"title":"A","ingredients":[{"text":"1 egg"}]}],"cookbooks":[null]}`,
		`{"version":3,"recipes":[{"id":1,"title":"A","ingredients":[{"text":"1 egg"}]}],"history":{"1":[null]}}`,
		`{"version":3,"recipes":[{"title":"A","ingredients":[{"text":"1 egg"}]}],"foodRules":[null]}`,
		`{"version":3,"recipes":[]}`,
	} {
		c, _ := setupCook(t)
		c.do("POST", "/api/recipes", map[string]any{"title": "Keep me", "ingredients": lines("1 thing"), "steps": lines("Go.")})
		code, res := c.upload("/api/import/file", "fond-export.zip", fondZip(m), map[string]string{"mode": "replace"})
		if code != 202 {
			t.Fatalf("%s: upload = %d %v", m, code, res)
		}
		j := c.waitJob(res["job"].(string))
		if e, _ := j["error"].(string); strings.Contains(e, "runtime error") || strings.Contains(e, "nil pointer") {
			t.Errorf("%s: restore crashed: %v", m, e)
		}
		_, body := c.raw("GET", "/api/recipes", nil)
		var cards []Card
		json.Unmarshal(body, &cards)
		if len(cards) == 0 {
			t.Errorf("%s: library wiped (job %v)", m, j)
		}
	}
}

// TestFuzzRestore throws randomly damaged backups at the restore.
func TestFuzzRestore(t *testing.T) {
	r := rand.New(rand.NewSource(7))
	c, _ := setupCook(t)
	keys := []string{"version", "exportedAt", "recipes", "cookbooks", "history", "foodRules", "origins", "favorites", "mealPlan", "shopping"}
	for i := 0; i < 300; i++ {
		m := map[string]any{"version": r.Intn(4)}
		for _, k := range keys[1:] {
			if r.Intn(2) == 0 {
				continue
			}
			switch k {
			case "history", "origins":
				m[k] = map[string]any{"1": fuzzValue(r, 1), "x": fuzzValue(r, 1)}
			default:
				a := []any{}
				for n := r.Intn(4); n > 0; n-- {
					if r.Intn(3) == 0 {
						a = append(a, nil)
					} else {
						a = append(a, fuzzObject(r, 1))
					}
				}
				m[k] = a
			}
		}
		raw, _ := json.Marshal(m)
		mode := map[string]string{}
		if r.Intn(2) == 0 {
			mode["mode"] = "replace"
		}
		code, res := c.upload("/api/import/file", "fond-export.zip", fondZip(string(raw)), mode)
		if code != 202 {
			continue
		}
		j := c.waitJob(res["job"].(string))
		if e, _ := j["error"].(string); strings.Contains(e, "runtime error") {
			t.Errorf("restore crashed: %v\n  %.300s", e, raw)
		}
	}
}
