# New Star AI Engine — self-hosted chat inference

This is New Star's own authenticated inference API and model router. The default deployment runs an Ollama model locally, with a provider-neutral registry/router in front of it. No paid hosted AI API is required for text chat when the local model is running.

## Architecture

- New Star Android continues to call the existing Supabase `ai-gateway` Edge Function.
- The Edge Function verifies the Supabase user, applies the existing per-user rate limit, and sends chat to this self-hosted API first.
- The self-hosted API authenticates the Edge Function with a server-only bearer token.
- The API routes to the Ollama model container over the private Docker network.
- Optional existing Gemini/OpenAI providers remain fallback only during rollout; remove their secrets when local inference has been verified and fallback is no longer wanted.
- Prompts and model responses are not written to the usage log.

## Included

- OpenAI-compatible `POST /v1/chat/completions` and `POST /chat/completions`.
- `GET /health`, `GET /healthz`, and `GET /v1/models`.
- Ollama, OpenAI-compatible and custom JSON adapters.
- Capability/language-aware model registry, bounded fallback, circuit breaker.
- Authenticated server access, optional client API keys, rate limits and privacy-safe usage logs.
- Persistent job queue and worker pool for future long-running generation tasks.
- Unit and HTTP integration tests using local fake upstreams.

## Default local model

The example registry uses `qwen2.5:3b` through Ollama. It is a compact multilingual chat model intended for initial CPU/small-server testing. It is not a New Star-trained foundation model and does not have the capability or quality of a large frontier model. Performance depends on the Linux server CPU/RAM/GPU; a phone's 8 GB RAM does not host this model service.

## Configure and start

On the Linux host, from this directory:

```sh
cp .env.example .env
cp config/models.example.json config/models.json
```

Edit `.env` and set a long random `NEW_STAR_AI_SERVER_TOKEN`. Keep `.env` out of Git. Then:

```sh
docker compose up -d --build
docker compose logs -f ollama-model-init new-star-api
```

The first start downloads the Ollama image and the `qwen2.5:3b` model. Model weights are stored in a persistent Docker volume. The API is bound to `127.0.0.1:8090`; do not expose this port directly to the public internet.

Put an HTTPS reverse proxy in front of the API, for example `https://ai-api.example.com` -> `127.0.0.1:8090`. Configure these Supabase Edge Function secrets:

- `NEWSTAR_AI_API_URL=https://ai-api.example.com`
- `NEWSTAR_AI_SERVER_TOKEN=<same value as NEW_STAR_AI_SERVER_TOKEN in the server .env>`

The Android app continues to use the existing `ai-gateway` function; no API secret is placed in the APK.

## API example

```sh
curl https://ai-api.example.com/v1/chat/completions \
  -H 'Authorization: Bearer YOUR_SERVER_TOKEN' \
  -H 'Content-Type: application/json' \
  -d '{"model":"auto","messages":[{"role":"user","content":"नमस्ते"}]}'
```

## Tests

```sh
python -m unittest discover -s tests -v
```

The GitHub Actions workflow runs these tests and validates the Compose configuration. The tests do not download model weights or call paid APIs.

## Important capability boundary

This first self-hosted runtime currently provides text chat inference. Speech transcription, speech generation, image generation, and 15-second video generation are separate model/runtime workloads and are not yet served by this Ollama chat container. They must be added as separate local model services and generation workers, with GPU and storage capacity assessed before enabling them. The queue/worker foundation is included, but those media-generation workers are not claimed as complete.
