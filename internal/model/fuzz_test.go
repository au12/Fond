package model

import (
	"encoding/json"
	"reflect"
	"testing"
	"unicode/utf8"
)

// Normalize must be idempotent: a saved recipe saved again unchanged must not drift (history counts real changes).
func FuzzNormalize(f *testing.F) {
	f.Add("Toast", "2 slices bread", "Toast it.", "Breakfast", 4.0, 10)
	f.Add(string(make([]byte, 301)), "a\r\nb", "  ", "x", -1.0, -5)
	f.Fuzz(func(t *testing.T, title, ing, step, tag string, servings float64, mins int) {
		long := func(s string, n int) string {
			for len(s) < n && len(s) > 0 {
				s += s
			}
			return s
		}
		r := Recipe{Title: long(title, 290), Description: title, Yield: long(tag, 115), Servings: servings, PrepMin: mins, CookMin: mins * 7,
			Ingredients: []Line{{Text: long(ing, 590)}, {Text: tag, H: true}}, Steps: []Line{{Text: step}}, Tags: []string{tag, long(tag, 38)},
			Nutrition: map[string]string{"kcal": long(step, 58)}}
		r.Normalize()
		a, _ := json.Marshal(r)
		r2 := r
		r2.Ingredients = append([]Line(nil), r.Ingredients...)
		r2.Normalize()
		if !reflect.DeepEqual(r, r2) {
			b, _ := json.Marshal(r2)
			t.Fatalf("Normalize not idempotent:\n%s\n%s", a, b)
		}
		for _, s := range []string{r.Title, r.Yield} {
			if utf8.ValidString(title) && utf8.ValidString(tag) && !utf8.ValidString(s) {
				t.Fatalf("clip broke UTF-8: %q", s)
			}
		}
	})
}
