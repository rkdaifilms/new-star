# New Star Backblaze B2 MCP connector

This is a remote MCP endpoint for the New Star Backblaze B2 bucket.

## Bucket settings

- Project: New Star
- Provider: Backblaze B2
- Bucket name: `new-star-media-9811`
- Bucket ID (reference only; S3 calls use the bucket name): `4b9a7a468b3344ebab260c11`
- Region: `us-east-005`
- S3 endpoint: `https://s3.us-east-005.backblazeb2.com`

## MCP endpoint

`https://uzsusgoetrkujmofxcmb.supabase.co/functions/v1/b2-mcp`

## Exposed tools

- `b2_list_objects`: list files only inside the fixed `new-star/` prefix.
- `b2_get_object_metadata`: read metadata for one object inside `new-star/`.
- `b2_write_text_file`: write a new small text, Markdown, or JSON file under `new-star/mcp-uploads/notes/`. Creates a unique object; no overwrite/delete.
- `b2_create_upload_url`: create a five-minute presigned PUT URL under `new-star/mcp-uploads/`. This creates an upload URL only; a separate HTTP PUT of the actual file bytes is still required. This is not a direct video upload tool.

There is deliberately no delete, bucket administration, key-management, or arbitrary overwrite tool.

## Supabase Edge Function secrets

An adult project owner/administrator must configure these as Supabase Edge Function secrets. Never commit them or send them in chat:

- `B2_ENDPOINT=https://s3.us-east-005.backblazeb2.com`
- `B2_REGION=us-east-005`
- `B2_BUCKET=new-star-media-9811`
- `B2_KEY_ID`: restricted B2 application key ID
- `B2_APPLICATION_KEY`: matching restricted B2 application key secret
- `B2_MCP_ACCESS_TOKEN`: a separate random bearer token, at least 32 characters

Use a B2 application key restricted to this bucket and the minimum required read/write permissions. Do not use the account master key. Do not grant delete permission. Rotate any credential previously pasted into chat.

## Deploy

1. Set the six secrets above in Supabase Edge Function secrets.
2. Deploy the `b2-mcp` Edge Function from the `feature/backblaze-b2-storage` branch.
3. Test the endpoint and each tool before relying on it.
4. Keep the bearer token private. It is not the B2 Application Key.

The function's Supabase gateway JWT check is disabled because the function checks its own dedicated bearer token before creating the MCP server. The MCP transport is configured statelessly because a fresh server/transport is created for each HTTP request.

## ChatGPT connection fields (eligible ChatGPT workspaces only)

In ChatGPT web, create a custom MCP server/app and enter:

- Name: `New Star B2 Storage`
- Server URL: `https://uzsusgoetrkujmofxcmb.supabase.co/functions/v1/b2-mcp`
- Authentication: `API Key` / `Bearer` (if offered by the connection screen)
- Bearer value: the same `B2_MCP_ACCESS_TOKEN` configured in Supabase

Do not enter the B2 Application Key in ChatGPT. ChatGPT should receive only the dedicated MCP bearer token.

Current OpenAI Help Center availability: custom MCP server connections are available on ChatGPT Business and Enterprise/Edu on web; Pro has read/fetch-only support. Free is not listed as eligible, and custom MCP setup is not supported in the mobile app. Therefore this cannot currently be connected from the user's ChatGPT Free Android app.

## Important upload limitation

The MCP server can list and inspect objects, create small text files, and create presigned upload URLs. The presigned URL does not itself transfer a video or image. The New Star Android app must upload media bytes separately using the signed URL or its own authenticated upload flow.

## Security

- Never expose B2 credentials in Android, browser JavaScript, GitHub, or chat.
- The MCP bearer token is separate from the B2 application key.
- All object operations are limited to the configured bucket and `new-star/` prefix.
- Presigned upload URLs expire after five minutes.
- No delete or bucket/key administration operations are exposed.
