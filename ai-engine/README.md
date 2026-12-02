# New Star AI Engine — text-only assistant

This is New Star's authenticated, text-only assistant API. It is intentionally limited to chat, writing, explanations, research-style summaries, stories, scripts, ideas, titles, descriptions, captions, hashtags, content plans, translation, and coding help. It does not generate images, audio, or videos. The Android app uses the existing Supabase Edge Function as its gateway. A compact Ollama model can be hosted on a regular CPU Linux server; a GPU is not required for basic low-throughput testing, but a separate server is still required if you choose self-hosted inference. Alternatively, configure an external text provider secret in Supabase and skip the Ollama server.

## Architecture

- New Star Android continues to call the existing Supabase `ai-gateway` Edge Function.
- The Edge Function verifies the Supabase user, applies the existing per-user rate limit, and sends chat to this self-hosted API first.
- The self-hosted API authenticates the Edge Function with a server-only bearer token.
- The API routes to the Ollama model container over the private Docker network.
- Optional existing Gemini/OpenAI providers remain fallback only during rollout; remove their secrets when local inference has been verified and fallback is no longer wanted.
- Prompts and model responses are not written to the usage log.
- The runtime is text-only. No image, audio, or video generation workers are started.

## Included

- OpenAI-compatible `POST /v1/chat/completions` and `POST /chat/completions`.
- `GET /health`, `GET /healthz`, and `GET /v1/models`.
- Ollama, OpenAI-compatible and custom JSON adapters.
- Capability/language-aware model registry, bounded fallback, circuit breaker.
- Authenticated server access, optional client API keys, rate limits and privacy-safe usage logs.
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

New Star AI Engine is deliberately text-only. Image generation, audio generation/transcription, and video generation endpoints are disabled in the Supabase gateway. The Compose stack starts only Ollama, the one-time model download job, and the lightweight New Star API; no background media worker is started. The default Qwen 2.5 3B model is compact but response speed still depends on the CPU and RAM of the server hosting it. If no separate server is available, use a configured external text provider through Supabase Edge Function secrets instead; never place provider secrets in the Android APK.
