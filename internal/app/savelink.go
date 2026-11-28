package app

import (
	"bytes"
	"encoding/json"
	"errors"
	"io"
	"log"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"

	"github.com/au12/fond/internal/model"
)

// ------------------------------------------------------------------ save links
//
// A save link is one person's address for saving recipes: POST a recipe's link to it and the recipe is
// saved to the household, as theirs. It can do nothing else, which is what lets it live inside the
// "Save to Fond" Shortcut, typed in once by pasting. Its answer is always a sentence fit for a phone
// notification, because the Shortcut shows it as it comes.

const saveKeyPrefix = "fs_"

func (s *Server) saveKeyFor(u *User, fresh bool) (string, error) {
	var key string
	s.store.db.QueryRow(`SELECT save_key FROM users WHERE id=?`, u.ID).Scan(&key)
	if key != "" && !fresh {
		return key, nil
	}
	key = saveKeyPrefix + randToken(18)
	return key, s.store.Exec(`UPDATE users SET save_key=? WHERE id=?`, key, u.ID)
}

func (s *Server) saveLink(w http.ResponseWriter, r *http.Request, u *User) error {
	key, err := s.saveKeyFor(u, r.Method == http.MethodPost)
	if err != nil {
		return err
	}
	s.writeJSON(w, r, 200, map[string]string{"key": key, "path": "/api/save/" + key})
	return nil
}

type saveReply struct {
	OK      bool   `json:"ok"`
	Message string `json:"message"`
	ID      int64  `json:"id,omitempty"`
	Title   string `json:"title,omitempty"`
}

// saveByLink is what the Shortcut calls: {"url": the page, "html": the page as the phone loaded it}.
func (s *Server) saveByLink(w http.ResponseWriter, r *http.Request) error {
	reply := func(out saveReply) error {
		s.writeJSON(w, r, 200, out)
		return nil
	}
	key := r.PathValue("key")
	var uid int64
	if !strings.HasPrefix(key, saveKeyPrefix) || len(key) < 20 || s.store.db.QueryRow(`SELECT id FROM users WHERE save_key=?`, key).Scan(&uid) != nil {
		return reply(saveReply{Message: "This save link no longer works. In Fond, open Settings → Save from your phone and set up Save to Fond again."})
	}
	u, err := s.store.User(uid)
	if err != nil {
		return reply(saveReply{Message: "This save link no longer works. In Fond, open Settings → Save from your phone and set up Save to Fond again."})
	}
	body, err := io.ReadAll(http.MaxBytesReader(w, r.Body, 12<<20))
	if err != nil {
		return reply(saveReply{Message: "That page was too big to send. Copy its link and paste it into Fond instead."})
	}
	var in struct {
		URL  string `json:"url"`
		HTML string `json:"html"`
	}
	if json.Unmarshal(body, &in) != nil || strings.TrimSpace(in.URL) == "" {
		// A Shortcut built by hand may send the link alone, as text.
		in.URL = strings.TrimSpace(string(body))
		in.HTML = ""
	}
	if len(in.HTML) > 3<<20 {
		in.HTML = ""
	}
	// The page as the phone loaded it gets past sites that turn servers away; when it holds no recipe
	// (a "checking your browser" page, say), Fond fetches the page itself.
	status, out, msg := s.importAs(r, u, in.URL, in.HTML)
	if status == 422 && in.HTML != "" {
		if st, o, m := s.importAs(r, u, in.URL, ""); st == 200 || st == 201 {
			status, out, msg = st, o, m
		}
	}
	switch {
	case status == 200 && out["duplicate"] == true:
		rec, _ := out["recipe"].(map[string]any)
		title, _ := rec["title"].(string)
		id, _ := rec["id"].(float64)
		return reply(saveReply{OK: true, Message: "“" + title + "” is already in Fond.", ID: int64(id), Title: title})
	case status == 201:
		rec, _ := out["recipe"].(map[string]any)
		title, _ := rec["title"].(string)
		id, _ := rec["id"].(float64)
		return reply(saveReply{OK: true, Message: "Saved “" + title + "” to Fond.", ID: int64(id), Title: title})
	case status == 422:
		// No recipe on the page: keep the link, so nothing shared is lost, and say so.
		draft, _ := out["draft"].(map[string]any)
		title, _ := draft["title"].(string)
		link, _ := draft["sourceUrl"].(string)
		if link == "" {
			link = in.URL
		}
		if strings.TrimSpace(title) == "" {
			title = hostOf(link)
		}
		desc, _ := draft["description"].(string)
		rec := &model.Recipe{Title: title, SourceURL: link, Description: desc, SourceName: hostOf(link)}
		if err := s.store.SaveRecipe(rec, u.ID, ""); err != nil {
			return reply(saveReply{Message: "Fond couldn’t find a recipe on that page. Open it in Fond and paste the recipe text instead."})
		}
		return reply(saveReply{OK: true, Message: "Saved the link to “" + rec.Title + "”. Fond couldn’t find the recipe on the page, so add it when you’re back in Fond.", ID: rec.ID, Title: rec.Title})
	default:
		if msg == "" {
			msg = "Fond couldn’t save that page."
		}
		return reply(saveReply{Message: msg})
	}
}

// importAs runs the ordinary link import for u and hands back its status and answer.
func (s *Server) importAs(r *http.Request, u *User, link, html string) (int, map[string]any, string) {
	b, _ := json.Marshal(map[string]string{"url": link, "html": html})
	req := r.Clone(r.Context())
	req.Body = io.NopCloser(bytes.NewReader(b))
	req.ContentLength = int64(len(b))
	rec := httptest.NewRecorder()
	if err := s.importURL(rec, req, u); err != nil {
		var ae *apiError
		if errors.As(err, &ae) {
			return ae.Status, nil, ae.Msg
		}
		log.Printf("save link: %v", err)
		return 500, nil, "Something went wrong on the server."
	}
	var out map[string]any
	json.Unmarshal(rec.Body.Bytes(), &out)
	msg, _ := out["error"].(string)
	return rec.Code, out, msg
}

func hostOf(link string) string {
	if p, err := url.Parse(link); err == nil && p.Host != "" {
		return strings.TrimPrefix(p.Host, "www.")
	}
	return "Saved link"
}
