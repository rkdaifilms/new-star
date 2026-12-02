# New Star self-hosted LIVE SFU

This folder contains the New Star LIVE token API and a self-hosted LiveKit SFU deployment. LiveKit is the open-source WebRTC media server; New Star owns the deployment, API credentials, Supabase authorization checks, and client integration. No Cloudflare Realtime SFU credentials are used by this service.

## Architecture

- Supabase Auth validates the Android user's access token at `/auth/v1/user`.
- The API reads `live_rooms` with the server-only service-role key.
- The room creator and admitted LIVE stage participants (host, guest, moderator) can receive publisher tokens; viewers can only subscribe.
- A subscriber token is issued only after the room is marked live.
- The API signs a short-lived (20 minute) LiveKit token. The API secret never goes into Android.
- LiveKit carries realtime audio/video. Supabase remains the source of truth for room metadata, chat, gifts, and participants.

## API

`GET /healthz`

`POST /v1/live/token`

Headers:
`Authorization: Bearer <Supabase access token>`
`Content-Type: application/json`

Request:
```json
{
  "room_id": "UUID_FROM_live_rooms",
  "role": "publisher",
  "participant_name": "Creator"
}
```

Roles are `publisher` (room creator only) and `subscriber` (active LIVE room only).

Response:
```json
{
  "ok": true,
  "server_url": "wss://live.example.com",
  "room_name": "newstar-<room-uuid>",
  "participant_token": "<short-lived-signed-token>",
  "identity": "<verified-supabase-user-id>",
  "role": "publisher",
  "expires_in": 1200
}
```

## Host requirements

Use a separate Linux VPS/dedicated server with a public IPv4 address, Docker Compose v2, a domain, and HTTPS/WSS reverse proxy. The phone is a client, not the SFU host. The 8 GB RAM on the phone does not determine server capacity.

Open the following inbound ports on the host firewall:

- TCP 443 (HTTPS/WSS reverse proxy)
- TCP 7881 (WebRTC TCP fallback)
- UDP 50000-60000 (WebRTC media)

If embedded TURN/TLS is enabled later, configure a separate TURN DNS name and certificate and open the configured TURN ports. Do not expose Redis or port 8091 publicly. The API should be reverse-proxied behind HTTPS.

## Start

1. Copy `.env.example` to `.env` and fill it on the server. Never commit `.env`.
2. Point `live.example.com` at the server and configure a TLS reverse proxy to LiveKit on port 7880.
3. Set `LIVEKIT_PUBLIC_URL=wss://live.example.com`.
4. Run `docker compose up -d --build`.
5. Check `GET /healthz` through the private API route.

The compose file is a single-node starter for development/small tests. Production capacity, TLS, TURN/TLS, firewall rules, backups, monitoring and load tests must be completed on the selected host before public launch.

## Integration status

The token API is an initial backend boundary. The current Android LIVE transport still uses the previous Cloudflare-specific signaling actions and cannot connect to LiveKit merely by changing a URL. Android must be migrated to the LiveKit Android SDK and request tokens from this API (or a Supabase Edge Function proxy) before LIVE/Gaming LIVE will work end-to-end. Existing Supabase room/chat/gift features are intentionally not modified here.

Gaming screen capture remains Android MediaProjection based. Capturing other apps' playback audio is subject to Android version, user consent, and the source app's playback-capture policy; it cannot be guaranteed for every game/device.
