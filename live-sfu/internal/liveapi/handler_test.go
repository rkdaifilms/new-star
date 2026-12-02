package liveapi

import (
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestHealth(t *testing.T) {
	cfg := Config{}
	handler := NewHandler(cfg)
	recorder := httptest.NewRecorder()
	handler.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/healthz", nil))
	if recorder.Code != http.StatusOK {
		t.Fatalf("health status = %d, want %d", recorder.Code, http.StatusOK)
	}
}

func TestTokenRequiresSupabaseBearer(t *testing.T) {
	cfg := Config{}
	handler := NewHandler(cfg)
	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(http.MethodPost, "/v1/live/token", nil)
	handler.ServeHTTP(recorder, request)
	if recorder.Code != http.StatusUnauthorized {
		t.Fatalf("token status = %d, want %d", recorder.Code, http.StatusUnauthorized)
	}
}

func TestRoleAndRoomValidation(t *testing.T) {
	cfg := Config{}
	handler := NewHandler(cfg)
	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(http.MethodPost, "/v1/live/token", strings.NewReader(`{"room_id":"bad","role":"admin"}`))
	request.Header.Set("Authorization", "Bearer this-is-a-long-enough-test-token")
	handler.ServeHTTP(recorder, request)
	if recorder.Code != http.StatusBadRequest {
		t.Fatalf("token status = %d, want %d", recorder.Code, http.StatusBadRequest)
	}
}
