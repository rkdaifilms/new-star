package liveapi

import (
	"errors"
	"os"
	"strings"
)

type Config struct {
	ListenAddress       string
	SupabaseURL         string
	SupabaseAnonKey     string
	SupabaseServiceKey  string
	LiveKitPublicURL    string
	LiveKitAPIKey       string
	LiveKitAPISecret    string
}

func LoadConfig() (Config, error) {
	cfg := Config{
		ListenAddress:      env("NEWSTAR_LIVE_API_ADDR", ":8091"),
		SupabaseURL:        strings.TrimRight(os.Getenv("SUPABASE_URL"), "/"),
		SupabaseAnonKey:    strings.TrimSpace(os.Getenv("SUPABASE_ANON_KEY")),
		SupabaseServiceKey: strings.TrimSpace(os.Getenv("SUPABASE_SERVICE_ROLE_KEY")),
		LiveKitPublicURL:   strings.TrimSpace(os.Getenv("LIVEKIT_PUBLIC_URL")),
		LiveKitAPIKey:      strings.TrimSpace(os.Getenv("LIVEKIT_API_KEY")),
		LiveKitAPISecret:   strings.TrimSpace(os.Getenv("LIVEKIT_API_SECRET")),
	}
	if cfg.SupabaseURL == "" || cfg.SupabaseAnonKey == "" || cfg.SupabaseServiceKey == "" {
		return Config{}, errors.New("SUPABASE_URL, SUPABASE_ANON_KEY and SUPABASE_SERVICE_ROLE_KEY are required")
	}
	if cfg.LiveKitPublicURL == "" || cfg.LiveKitAPIKey == "" || cfg.LiveKitAPISecret == "" {
		return Config{}, errors.New("LIVEKIT_PUBLIC_URL, LIVEKIT_API_KEY and LIVEKIT_API_SECRET are required")
	}
	if !strings.HasPrefix(cfg.LiveKitPublicURL, "wss://") && !strings.HasPrefix(cfg.LiveKitPublicURL, "ws://") {
		return Config{}, errors.New("LIVEKIT_PUBLIC_URL must begin with wss:// or ws://")
	}
	return cfg, nil
}

func env(key, fallback string) string {
	if value := strings.TrimSpace(os.Getenv(key)); value != "" {
		return value
	}
	return fallback
}
