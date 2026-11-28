package app

import (
	"encoding/json"
	"net/http"
	"strings"
	"sync"
	"time"
)

// ------------------------------------------------------------------ live updates

// The household's phones stay in step: when one changes the shopping list or the plan, the others hear
// about it over a server-sent event stream and fetch the new state. An event names only what changed;
// the data itself always comes from the normal API, so nothing can be shown that the reader may not see.

type event struct {
	Topic string `json:"topic"`
	// By is the tab that made the change, so it can ignore its own echo.
	By string `json:"by,omitempty"`
}

type hub struct {
	mu   sync.Mutex
	subs map[chan event]struct{}
}

func (h *hub) subscribe() chan event {
	h.mu.Lock()
	defer h.mu.Unlock()
	if h.subs == nil {
		h.subs = map[chan event]struct{}{}
	}
	ch := make(chan event, 16)
	h.subs[ch] = struct{}{}
	return ch
}

func (h *hub) unsubscribe(ch chan event) {
	h.mu.Lock()
	delete(h.subs, ch)
	h.mu.Unlock()
}

func (h *hub) publish(e event) {
	h.mu.Lock()
	defer h.mu.Unlock()
	for ch := range h.subs {
		select {
		case ch <- e:
		default: // a reader that has fallen behind refetches on its next event anyway
		}
	}
}

func clientID(r *http.Request) string {
	id := r.Header.Get("X-Fond-Client")
	if len(id) > 40 {
		return ""
	}
	return id
}

// touch publishes a change to topic after a handler that changed it succeeds.
func (s *Server) touch(topic string, h func(http.ResponseWriter, *http.Request, *User) error) func(http.ResponseWriter, *http.Request, *User) error {
	return func(w http.ResponseWriter, r *http.Request, u *User) error {
		if err := h(w, r, u); err != nil {
			return err
		}
		s.hub.publish(event{Topic: topic, By: clientID(r)})
		return nil
	}
}

func (s *Server) events(w http.ResponseWriter, r *http.Request, _ *User) error {
	rc := http.NewResponseController(w)
	h := w.Header()
	h.Set("Content-Type", "text/event-stream")
	h.Set("Cache-Control", "no-cache, no-transform")
	// Nginx (and Nginx Proxy Manager) would otherwise hold the stream back.
	h.Set("X-Accel-Buffering", "no")
	w.WriteHeader(200)
	w.Write([]byte("retry: 4000\n\n"))
	if err := rc.Flush(); err != nil {
		return nil
	}
	ch := s.hub.subscribe()
	defer s.hub.unsubscribe(ch)
	beat := time.NewTicker(25 * time.Second)
	defer beat.Stop()
	for {
		select {
		case <-r.Context().Done():
			return nil
		case <-beat.C:
			if _, err := w.Write([]byte(": still here\n\n")); err != nil {
				return nil
			}
		case e := <-ch:
			b, _ := json.Marshal(e)
			if _, err := w.Write([]byte("event: change\ndata: " + string(b) + "\n\n")); err != nil {
				return nil
			}
		}
		if rc.Flush() != nil {
			return nil
		}
	}
}

// ------------------------------------------------------------------ the household's Shortcut

// An iPhone can only add a shortcut from an iCloud link. Whoever builds "Save to Fond" once shares it,
// and the link is kept here so everyone else adds it in one tap.

func validShortcutLink(u string) bool {
	return u == "" || (strings.HasPrefix(u, "https://www.icloud.com/shortcuts/") && len(u) < 200 && !strings.ContainsAny(u, " \"'<>"))
}

func (s *Server) setShortcut(w http.ResponseWriter, r *http.Request, _ *User) error {
	var in struct {
		URL string `json:"url"`
	}
	if err := readJSON(w, r, &in); err != nil {
		return err
	}
	in.URL = strings.TrimSpace(in.URL)
	if !validShortcutLink(in.URL) {
		return fail(400, "That isn't an iCloud shortcut link. They start with https://www.icloud.com/shortcuts/")
	}
	if err := s.store.SetSetting("shortcut_link", in.URL); err != nil {
		return err
	}
	s.writeJSON(w, r, 200, map[string]string{"url": s.shortcutLink()})
	return nil
}

// DefaultShortcut is the iCloud link of the signed "Save to Fond" Shortcut that ships with Fond (built
// from shortcut/, see shortcut/README.md). It asks for nothing but a person's save link, so every Fond
// can use the same one. A household can still point Fond at a Shortcut of its own in Settings.
const DefaultShortcut = ""

func (s *Server) shortcutLink() string {
	// "shortcut_link" holds a Shortcut that asks for a save link. (The older "shortcut_url" asked for an
	// address and a key; those Shortcuts keep working on the phones that have them, but aren't offered.)
	if own := s.store.Setting("shortcut_link"); own != "" {
		return own
	}
	return DefaultShortcut
}
