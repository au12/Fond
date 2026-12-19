package migrate

import (
	"archive/zip"
	"bytes"
	"compress/gzip"
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"github.com/au12/fond/internal/mealie"
)

func zipOf(files map[string]string) []byte {
	var buf bytes.Buffer
	zw := zip.NewWriter(&buf)
	for n, d := range files {
		w, _ := zw.Create(n)
		w.Write([]byte(d))
	}
	zw.Close()
	return buf.Bytes()
}

func gzs(s string) string {
	var b bytes.Buffer
	w := gzip.NewWriter(&b)
	w.Write([]byte(s))
	w.Close()
	return b.String()
}

// FuzzImport feeds arbitrary files through detection and every importer.
func FuzzImport(f *testing.F) {
	f.Add(zipOf(map[string]string{"a/recipe.json": `{"name":"Soup","steps":[{"instruction":"Boil","ingredients":[{"amount":1.5,"food":{"name":"salt"},"unit":{"name":"tsp"}}]}],"keywords":[{"name":"x"}]}`}))
	f.Add(zipOf(map[string]string{"x.paprikarecipe": gzs(`{"name":"Pie","ingredients":"1 egg\n2 cups flour","directions":"Mix\nBake","servings":"Serves 4","prep_time":"10 min","categories":["a,b"]}`)}))
	f.Add([]byte(`[{"@type":"Recipe","name":"R","recipeIngredient":["1 egg"],"recipeInstructions":[{"@type":"HowToStep","text":"go"}]}]`))
	f.Add(zipOf(map[string]string{"recipes/a/a.json": `{"name":"A","recipe_ingredient":[{"quantity":0.5,"note":"salt"}],"recipe_instructions":[{"text":"x"}]}`}))
	f.Add(zipOf(map[string]string{"database.json": `{"recipes":[{"id":"1","name":"A","slug":"a"}],"recipes_ingredients":[{"recipe_id":"1","quantity":2,"note":"eggs"}]}`}))
	f.Fuzz(func(t *testing.T, data []byte) {
		p := filepath.Join(t.TempDir(), "in")
		os.WriteFile(p, data, 0o644)
		s := &sink{}
		k := Detect(p)
		switch k {
		case Mealie:
			mealie.ImportZip(p, s)
		case Unknown, Fond:
			for _, kk := range []Kind{Tandoor, Paprika, RecipeSage} {
				Import(p, kk, s)
			}
			mealie.ImportZip(p, s)
		default:
			Import(p, k, s)
		}
		for _, it := range s.items {
			if _, err := json.Marshal(it.Recipe); err != nil {
				t.Fatalf("recipe does not marshal: %v", err)
			}
			for _, l := range append(it.Recipe.Ingredients, it.Recipe.Steps...) {
				if strings.HasPrefix(l.Text, "-9223372036854775808") {
					t.Fatalf("overflowed quantity: %q", l.Text)
				}
			}
		}
	})
}

func FuzzQuantity(f *testing.F) {
	for _, q := range []float64{0.5, 1.5, 2.333, 0.001, 1e30, 7, 0.9999} {
		f.Add(q)
	}
	f.Fuzz(func(t *testing.T, q float64) {
		s := mealie.Quantity(q, true)
		if q >= 1e-6 && q < 1e15 && (s == "" || s == "0") {
			t.Fatalf("Quantity(%v) = %q", q, s)
		}
		if strings.HasPrefix(s, "-") {
			t.Fatalf("Quantity(%v) = %q", q, s)
		}
	})
}
