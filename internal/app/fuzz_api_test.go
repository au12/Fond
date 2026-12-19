package app

import (
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"log"
	"math/rand"
	"net/http"
	"os"
	"strconv"
	"strings"
	"sync"
	"testing"
)

// lockedBuf collects the server's log so the fuzzer can spot panics and 500s.
type lockedBuf struct {
	mu sync.Mutex
	b  bytes.Buffer
}

func (l *lockedBuf) Write(p []byte) (int, error) {
	l.mu.Lock()
	defer l.mu.Unlock()
	return l.b.Write(p)
}
func (l *lockedBuf) take() string {
	l.mu.Lock()
	defer l.mu.Unlock()
	s := l.b.String()
	l.b.Reset()
	return s
}

var fuzzRoutes = []string{
	"PUT /api/me", "PUT /api/me/prefs", "PUT /api/me/password", "DELETE /api/me/sessions/{id}",
	"POST /api/me/2fa/setup", "POST /api/me/2fa/enable", "POST /api/me/2fa/disable", "POST /api/me/2fa/recovery",
	"POST /api/me/tokens", "DELETE /api/me/tokens/{id}", "POST /api/me/savelink", "POST /api/save/{key}",
	"POST /api/users", "PUT /api/users/{id}", "DELETE /api/users/{id}",
	"GET /api/recipes?q={s}&tag={s}&sort={s}&limit={n}&offset={n}&cookbook={n}", "GET /api/search?q={s}",
	"POST /api/recipes", "GET /api/recipes/{id}", "PUT /api/recipes/{id}", "DELETE /api/recipes/{id}",
	"DELETE /api/recipes/{id}/image", "PUT /api/recipes/{id}/favorite", "POST /api/recipes/{id}/cooked",
	"PUT /api/recipes/{id}/rating", "PUT /api/recipes/{id}/share", "PUT /api/recipes/{id}/cookbooks",
	"GET /api/recipes/{id}/versions", "POST /api/recipes/{id}/versions/{n}/restore",
	"PUT /api/food-rules", "DELETE /api/food-rules/{id}", "POST /api/food-rules/suggest", "GET /api/ingredient-lines",
	"PUT /api/tags", "POST /api/cookbooks", "GET /api/cookbooks/{id}", "PUT /api/cookbooks/{id}", "DELETE /api/cookbooks/{id}",
	"PUT /api/cookbooks/{id}/share", "POST /api/shopping", "PUT /api/shopping/{id}", "DELETE /api/shopping/{id}",
	"POST /api/shopping/clear", "POST /api/shopping/group", "POST /api/shopping/bulk",
	"GET /api/plan?from={s}&to={s}", "PUT /api/settings/shortcut", "POST /api/plan", "PUT /api/plan/{id}", "DELETE /api/plan/{id}",
	"POST /api/plan/order", "POST /api/import/text", "GET /api/jobs/{id}", "PUT /api/settings/ai",
	"GET /api/public/recipe/{s}", "GET /api/public/cookbook/{s}", "GET /s/{s}", "GET /c/{s}", "GET /img/{s}", "GET /leather/{s}",
}

var fuzzKeys = []string{"title", "name", "text", "ingredients", "steps", "tags", "servings", "rating", "on", "value", "ids", "id",
	"recipeId", "recipeIds", "cookbookId", "cookbooks", "items", "checked", "group", "date", "day", "slot", "position", "order",
	"prefs", "flour", "system", "units", "password", "current", "username", "role", "code", "from", "to", "rename", "remove",
	"phrase", "action", "food", "grams", "extra", "version", "note", "leather", "cover", "description", "h", "planId", "mode",
	"baseUrl", "model", "apiKey", "lines", "swaps", "label", "scale", "recipeTitle", "texts", "versionNote", "prepMin", "cookMin"}

func fuzzValue(r *rand.Rand, depth int) any {
	switch n := r.Intn(14); {
	case n == 0:
		return nil
	case n == 1:
		return r.Intn(2) == 0
	case n == 2:
		return []float64{0, -1, 1, 1e300, -1e300, 2.5, 9007199254740993, 1e-300}[r.Intn(8)]
	case n == 3:
		return int64(r.Intn(20)) - 3
	case n <= 6:
		return []string{"", " ", "x", "Toast", "1 cup flour", "#tag", strings.Repeat("a", 5000), "\x00", "😀🍞", "2026-12-19", "9999-99-99",
			"-1", "0", "admin", "dinner", "lunch", "../../etc/passwd", "<script>", "%00", "null", "NaN", "1e999", "\u202e", "a,b,c"}[r.Intn(24)]
	case n <= 9 && depth < 3:
		k := r.Intn(4)
		a := make([]any, k)
		for i := range a {
			a[i] = fuzzValue(r, depth+1)
		}
		return a
	case depth < 3:
		return fuzzObject(r, depth+1)
	}
	return "z"
}

func fuzzObject(r *rand.Rand, depth int) map[string]any {
	m := map[string]any{}
	for i := r.Intn(6); i >= 0; i-- {
		m[fuzzKeys[r.Intn(len(fuzzKeys))]] = fuzzValue(r, depth)
	}
	return m
}

func TestFuzzAPI(t *testing.T) {
	iters := 4000
	if s := os.Getenv("FOND_FUZZ_ITERS"); s != "" {
		iters, _ = strconv.Atoi(s)
	}
	seed := int64(1)
	if s := os.Getenv("FOND_FUZZ_SEED"); s != "" {
		seed, _ = strconv.ParseInt(s, 10, 64)
	}
	logs := &lockedBuf{}
	log.SetOutput(logs)
	defer log.SetOutput(os.Stderr)

	c, _ := newTestServer(t)
	if code, _ := c.do("POST", "/api/auth/setup", map[string]string{"username": "cook", "password": "correct horse"}); code != 200 {
		t.Fatalf("setup = %d", code)
	}
	// Some real data for ids to land on.
	for i := 0; i < 3; i++ {
		c.do("POST", "/api/recipes", map[string]any{"title": fmt.Sprint("Bread ", i), "ingredients": []map[string]any{{"text": "500 g flour"}}, "steps": []map[string]any{{"text": "Bake 30 minutes"}}})
		c.do("POST", "/api/cookbooks", map[string]any{"name": fmt.Sprint("Book ", i)})
		c.do("POST", "/api/shopping", map[string]any{"text": "2 eggs"})
	}
	r := rand.New(rand.NewSource(seed))
	ids := []string{"1", "2", "3", "0", "-1", "abc", "99999999999999999999", "1-bread-0", "%20", "4"}
	strs := []string{"", "x", "%25", "a%27b", "..%2F..", "1", "😀", strings.Repeat("q", 300), "%00"}
	type hit struct{ route, body, log string }
	var bad []hit
	codes := map[int]int{}
	for i := 0; i < iters; i++ {
		route := fuzzRoutes[r.Intn(len(fuzzRoutes))]
		method, p, _ := strings.Cut(route, " ")
		for strings.Contains(p, "{id}") {
			p = strings.Replace(p, "{id}", ids[r.Intn(len(ids))], 1)
		}
		for strings.Contains(p, "{n}") {
			p = strings.Replace(p, "{n}", ids[r.Intn(len(ids))], 1)
		}
		for strings.Contains(p, "{s}") {
			p = strings.Replace(p, "{s}", strs[r.Intn(len(strs))], 1)
		}
		p = strings.Replace(p, "{key}", strs[r.Intn(len(strs))], 1)
		var body []byte
		switch r.Intn(10) {
		case 0:
			body = []byte(`{"title":`)
		case 1:
			body, _ = json.Marshal(fuzzValue(r, 0))
		default:
			body, _ = json.Marshal(fuzzObject(r, 0))
		}
		if strings.Contains(route, "password") || strings.Contains(route, "2fa/disable") || strings.Contains(route, "DELETE /api/users") || strings.Contains(route, "PUT /api/users") {
			// Keep the session alive: don't let the fuzzer lock itself out.
			if r.Intn(4) != 0 {
				continue
			}
		}
		req, _ := http.NewRequest(method, c.base+p, bytes.NewReader(body))
		req.Header.Set("Content-Type", "application/json")
		req.Header.Set("Origin", c.base)
		res, err := c.c.Do(req)
		if err != nil {
			t.Fatalf("%s %s: %v", method, p, err)
		}
		codes[res.StatusCode]++
		io.Copy(io.Discard, res.Body)
		res.Body.Close()
		if l := logs.take(); res.StatusCode >= 500 || strings.Contains(l, "panic") {
			bad = append(bad, hit{fmt.Sprintf("%s %s → %d", method, p, res.StatusCode), string(body), strings.TrimSpace(l)})
		}
		if res.StatusCode == 401 {
			// The fuzzer signed itself out (password change, 2FA, session revoked): sign back in.
			code, _ := c.do("POST", "/api/auth/login", map[string]string{"username": "cook", "password": "correct horse"})
			if code != 200 {
				t.Logf("lost the session at iteration %d (%s %s); stopping", i, method, p)
				break
			}
		}
	}
	t.Logf("status codes: %v", codes)
	// The library must still load.
	if code, _ := c.do("GET", "/api/recipes", nil); code != 200 && code != 401 {
		t.Errorf("library broken after fuzzing: %d", code)
	}
	seen := map[string]bool{}
	for _, h := range bad {
		key := strings.SplitN(h.route, "?", 2)[0] + h.log[:min(len(h.log), 80)]
		if seen[key] {
			continue
		}
		seen[key] = true
		t.Errorf("%s\n  body: %.300s\n  log: %.400s", h.route, h.body, h.log)
	}
}
