package liveapi

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/url"
	"regexp"
	"strings"
	"time"

	"github.com/livekit/protocol/auth"
)

var roomIDPattern = regexp.MustCompile(`^[0-9a-fA-F-]{36}$`)

type Handler struct {
	cfg    Config
	client *http.Client
}

type tokenRequest struct {
	RoomID          string `json:"room_id"`
	Role            string `json:"role"`
	ParticipantName string `json:"participant_name"`
}

type tokenResponse struct {
	OK               bool   `json:"ok"`
	ServerURL        string `json:"server_url"`
	RoomName         string `json:"room_name"`
	ParticipantToken string `json:"participant_token"`
	Identity         string `json:"identity"`
	Role             string `json:"role"`
	ExpiresIn        int    `json:"expires_in"`
}

type supabaseUser struct {
	ID string `json:"id"`
}

type liveRoom struct {
	ID        string `json:"id"`
	CreatorID string `json:"creator_id"`
	IsLive    bool   `json:"is_live"`
	RoomType  string `json:"room_type"`
	StreamMode string `json:"stream_mode"`
}

func NewHandler(cfg Config) http.Handler {
	h := &Handler{
		cfg: cfg,
		client: &http.Client{Timeout: 7 * time.Second},
	}
	mux := http.NewServeMux()
	mux.HandleFunc("GET /healthz", h.health)
	mux.HandleFunc("POST /v1/live/token", h.issueToken)
	return securityHeaders(mux)
}

func securityHeaders(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		next.ServeHTTP(w, r)
	})
}

func (h *Handler) health(w http.ResponseWriter, _ *http.Request) {
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "service": "new-star-live-api"})
}

func (h *Handler) issueToken(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeError(w, http.StatusMethodNotAllowed, "method_not_allowed")
		return
	}
	authorization := strings.TrimSpace(r.Header.Get("Authorization"))
	if !strings.HasPrefix(authorization, "Bearer ") || len(authorization) < 16 {
		writeError(w, http.StatusUnauthorized, "login_required")
		return
	}

	r.Body = http.MaxBytesReader(w, r.Body, 8*1024)
	var input tokenRequest
	decoder := json.NewDecoder(r.Body)
	decoder.DisallowUnknownFields()
	if err := decoder.Decode(&input); err != nil {
		writeError(w, http.StatusBadRequest, "invalid_request")
		return
	}
	input.RoomID = strings.TrimSpace(input.RoomID)
	input.Role = strings.ToLower(strings.TrimSpace(input.Role))
	if !roomIDPattern.MatchString(input.RoomID) || (input.Role != "publisher" && input.Role != "subscriber") {
		writeError(w, http.StatusBadRequest, "invalid_room_or_role")
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 8*time.Second)
	defer cancel()
	user, err := h.verifySupabaseUser(ctx, authorization)
	if err != nil || user.ID == "" {
		writeError(w, http.StatusUnauthorized, "invalid_login")
		return
	}

	room, err := h.loadRoom(ctx, input.RoomID)
	if err != nil {
		writeError(w, http.StatusNotFound, "live_room_not_found")
		return
	}
	if input.Role == "publisher" && room.CreatorID != user.ID {
		allowed, permissionErr := h.hasAdmittedPublisherRole(ctx, room.ID, user.ID)
		if permissionErr != nil || !allowed {
			writeError(w, http.StatusForbidden, "publisher_role_not_allowed")
			return
		}
	}
	if input.Role == "subscriber" && !room.IsLive {
		writeError(w, http.StatusConflict, "live_not_started")
		return
	}
	if input.Role == "publisher" && room.CreatorID == "" {
		writeError(w, http.StatusForbidden, "room_creator_missing")
		return
	}

	roomName := "newstar-" + strings.ToLower(room.ID)
	identity := user.ID
	canPublish := input.Role == "publisher"
	canSubscribe := true
	canPublishData := true
	grant := &auth.VideoGrant{
		RoomJoin:       true,
		Room:           roomName,
		CanPublish:     &canPublish,
		CanSubscribe:   &canSubscribe,
		CanPublishData: &canPublishData,
	}
	if name == "" {
		name = "New Star Creator"
	}
	token := auth.NewAccessToken(h.cfg.LiveKitAPIKey, h.cfg.LiveKitAPISecret).
		AddGrant(grant).
		SetIdentity(identity).
		SetName(name).
		SetValidFor(20 * time.Minute)
	jwt, err := token.ToJWT()
	if err != nil {
		writeError(w, http.StatusInternalServerError, "token_generation_failed")
		return
	}

	name := strings.TrimSpace(input.ParticipantName)
	if len(name) > 64 {
		name = name[:64]
	}

	writeJSON(w, http.StatusOK, tokenResponse{
		OK: true,
		ServerURL: h.cfg.LiveKitPublicURL,
		RoomName: roomName,
		ParticipantToken: jwt,
		Identity: identity,
		Role: input.Role,
		ExpiresIn: 1200,
	})
}

func (h *Handler) verifySupabaseUser(ctx context.Context, bearer string) (supabaseUser, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, h.cfg.SupabaseURL+"/auth/v1/user", nil)
	if err != nil {
		return supabaseUser{}, err
	}
	req.Header.Set("apikey", h.cfg.SupabaseAnonKey)
	req.Header.Set("Authorization", bearer)
	response, err := h.client.Do(req)
	if err != nil {
		return supabaseUser{}, err
	}
	defer response.Body.Close()
	if response.StatusCode != http.StatusOK {
		return supabaseUser{}, errors.New("supabase auth rejected token")
	}
	var user supabaseUser
	if err := json.NewDecoder(response.Body).Decode(&user); err != nil {
		return supabaseUser{}, err
	}
	if user.ID == "" {
		return supabaseUser{}, errors.New("supabase user ID missing")
	}
	return user, nil
}

func (h *Handler) hasAdmittedPublisherRole(ctx context.Context, roomID, userID string) (bool, error) {
	endpoint := h.cfg.SupabaseURL + "/rest/v1/live_room_participants?room_id=eq." + url.QueryEscape(roomID) +
		"&user_id=eq." + url.QueryEscape(userID) + "&status=eq.admitted&select=user_id,role&limit=1"
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, endpoint, nil)
	if err != nil {
		return false, err
	}
	req.Header.Set("apikey", h.cfg.SupabaseServiceKey)
	req.Header.Set("Authorization", "Bearer "+h.cfg.SupabaseServiceKey)
	response, err := h.client.Do(req)
	if err != nil {
		return false, err
	}
	defer response.Body.Close()
	if response.StatusCode != http.StatusOK {
		return false, fmt.Errorf("supabase participant query returned %d", response.StatusCode)
	}
	var participants []struct {
		UserID string `json:"user_id"`
		Role   string `json:"role"`
	}
	if err := json.NewDecoder(response.Body).Decode(&participants); err != nil {
		return false, err
	}
	if len(participants) != 1 || participants[0].UserID != userID {
		return false, nil
	}
	switch participants[0].Role {
	case "host", "guest", "moderator":
		return true, nil
	default:
		return false, nil
	}
}

func (h *Handler) loadRoom(ctx context.Context, roomID string) (liveRoom, error) {
	endpoint := h.cfg.SupabaseURL + "/rest/v1/live_rooms?id=eq." + url.QueryEscape(roomID) +
		"&select=id,creator_id,is_live,room_type,stream_mode&limit=1"
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, endpoint, nil)
	if err != nil {
		return liveRoom{}, err
	}
	req.Header.Set("apikey", h.cfg.SupabaseServiceKey)
	req.Header.Set("Authorization", "Bearer "+h.cfg.SupabaseServiceKey)
	response, err := h.client.Do(req)
	if err != nil {
		return liveRoom{}, err
	}
	defer response.Body.Close()
	if response.StatusCode != http.StatusOK {
		return liveRoom{}, fmt.Errorf("supabase room query returned %d", response.StatusCode)
	}
	var rooms []liveRoom
	if err := json.NewDecoder(response.Body).Decode(&rooms); err != nil {
		return liveRoom{}, err
	}
	if len(rooms) != 1 || rooms[0].ID == "" {
		return liveRoom{}, errors.New("room not found")
	}
	return rooms[0], nil
}

func writeError(w http.ResponseWriter, status int, code string) {
	writeJSON(w, status, map[string]any{"ok": false, "error": code})
}

func writeJSON(w http.ResponseWriter, status int, value any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(value)
}
