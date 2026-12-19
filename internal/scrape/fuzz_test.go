package scrape

import (
	"encoding/json"
	"math"
	"strings"
	"testing"
	"unicode/utf8"
)

func FuzzExtract(f *testing.F) {
	f.Add([]byte(`<script type="application/ld+json">{"@type":"Recipe","name":"X","recipeIngredient":["1 cup flour"],"recipeInstructions":"Mix."}</script>`), "https://example.com/r")
	f.Add([]byte(`<div itemscope itemtype="http://schema.org/Recipe"><span itemprop="name">A</span><li itemprop="recipeIngredient">2 eggs</li></div>`), "https://a.b/")
	f.Add([]byte(`<h2>Ingredients</h2><ul><li>1 egg</li></ul><h2>Instructions</h2><ol><li>Cook</li></ol>`), "")
	f.Add([]byte(`<script type="application/ld+json">{"@graph":[{"@id":"#a","@type":"HowToStep","text":"x"},{"@type":"Recipe","recipeInstructions":[{"@id":"#a"}],"image":{"@id":"#a"}}]}</script>`), "http://x/")
	f.Fuzz(func(t *testing.T, page []byte, u string) {
		res, err := Extract(page, u)
		if err != nil && res == nil {
			return
		}
		r := res.Recipe
		for _, s := range []string{r.Title, r.Description, r.Yield, r.SourceName} {
			if !utf8.ValidString(s) && utf8.Valid(page) && utf8.ValidString(u) {
				t.Fatalf("invalid utf8 out of valid page: %q", s)
			}
		}
		if r.PrepMin < 0 || r.CookMin < 0 || r.TotalMin < 0 {
			t.Fatalf("negative minutes %d %d %d", r.PrepMin, r.CookMin, r.TotalMin)
		}
		if math.IsNaN(r.Servings) || math.IsInf(r.Servings, 0) || r.Servings < 0 {
			t.Fatalf("bad servings %v", r.Servings)
		}
		if _, err := json.Marshal(r); err != nil {
			t.Fatalf("recipe does not marshal: %v", err)
		}
		for _, l := range append(r.Ingredients, r.Steps...) {
			if strings.TrimSpace(l.Text) == "" {
				t.Fatalf("empty line survived")
			}
		}
	})
}

func FuzzParseMinutes(f *testing.F) {
	for _, s := range []string{"99999999999999999999 hours", "PT99999999999999999999H", "-5", "PT1H30M", "1 hour 30 minutes", "45 min", "1h 15m", "90", "1:30", "P1DT2H", "½ hour", "1 1/2 hours", "-PT5M", "PT0.5H"} {
		f.Add(s)
	}
	f.Fuzz(func(t *testing.T, s string) {
		m := ParseMinutes(s)
		if m < 0 || m > maxMinutes {
			t.Fatalf("ParseMinutes(%q) = %d (out of range)", s, m)
		}
	})
}

func FuzzParseYield(f *testing.F) {
	for _, s := range []string{"Serves 1,000", "999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999", "Makes 12 cookies", "4", "Serves 4", "Yield: 2 loaves", "1", "½ cup", "3/0"} {
		f.Add(s)
	}
	f.Fuzz(func(t *testing.T, s string) {
		_, n := ParseYield(s)
		if math.IsNaN(n) || math.IsInf(n, 0) || n < 0 {
			t.Fatalf("ParseYield(%q) n=%v", s, n)
		}
	})
}

func FuzzFromText(f *testing.F) {
	f.Add("Pancakes\nIngredients\n1 cup flour\n2 eggs\nInstructions\nMix\nCook")
	f.Add("Serves 4\nPrep: 10 min\n")
	f.Fuzz(func(t *testing.T, s string) {
		r, err := FromText(s)
		if err != nil || r == nil {
			return
		}
		if _, err := json.Marshal(r); err != nil {
			t.Fatal(err)
		}
	})
}
