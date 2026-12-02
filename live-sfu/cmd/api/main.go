package main

import (
	"log"
	"net/http"
	"os"
	"time"

	"github.com/rkdaifilms/new-star/live-sfu/internal/liveapi"
)

func main() {
	cfg, err := liveapi.LoadConfig()
	if err != nil {
		log.Fatalf("configuration: %v", err)
	}

	server := &http.Server{
		Addr:              cfg.ListenAddress,
		Handler:           liveapi.NewHandler(cfg),
		ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout:       10 * time.Second,
		WriteTimeout:      15 * time.Second,
		IdleTimeout:       60 * time.Second,
	}

	log.Printf("New Star LIVE API listening on %s", cfg.ListenAddress)
	if err := server.ListenAndServe(); err != nil && err != http.ErrServerClosed {
		log.Printf("server stopped: %v", err)
		os.Exit(1)
	}
}
