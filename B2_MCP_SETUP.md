# New Star Backblaze B2 MCP connector

This is a remote MCP endpoint for the New Star Backblaze B2 bucket. It is separate from the Android upload API.

## Exposed tools

- b2_list_objects: read-only listing under the fixed new-star/ prefix.
- b2_get_object_metadata: read-only metadata lookup under new-star/.
- b2_create_upload_url: creates a five-minute presigned PUT URL under new-star/mcp-uploads/. The file is not uploaded by this call.
- There is deliberately no delete, bucket administration, key-management, or overwrite tool.

## Server-side secrets

An adult project owner/administrator must configure these as Supabase Edge Function secrets. Never commit them or send them in chat:

- B2_ENDPOINT: HTTPS S3 endpoint for the bucket's actual Backblaze region.
- B2_REGION: the region code from the B2 bucket endpoint.
- B2_BUCKET: the exact bucket name.
- B2_KEY_ID: a restricted B2 application key ID.
- B2_APPLICATION_KEY: the matching restricted B2 application key secret.
- B2_MCP_ACCESS_TOKEN: a separate random bearer token with at least 32 characters.

Use a B2 application key restricted to the one bucket and the minimum required permissions. Do not use the account master key. Rotate any credential that was previously pasted into chat.

## Deployment

The Supabase function endpoint will be:

https://uzsusgoetrkujmofxcmb.supabase.co/functions/v1/b2-mcp

Deploy the b2-mcp Edge Function after the server-side secrets have been set. The function's gateway JWT check is disabled only because it validates its own dedicated bearer token before creating the MCP server.

## ChatGPT connection availability

A working endpoint does not automatically create a ChatGPT connection. OpenAI's current Help Center says custom MCP connections are available on ChatGPT Business and Enterprise/Edu; Pro has read/fetch-only support. Free accounts are not listed as eligible. Custom MCP setup is currently on ChatGPT web, not the mobile app.

Therefore this code can be committed and deployed for later eligible MCP clients, but it cannot be attached to the user's current Free ChatGPT account. Do not purchase a plan or service just for this without checking with the account owner.

## Security notes

- Never expose B2 credentials in Android, website JavaScript, GitHub, or chat.
- The MCP bearer token is distinct from the B2 application key.
- The server exposes only one configured bucket and one folder prefix.
- Presigned upload URLs expire after five minutes.
- No delete or bucket/key administration operations are exposed.
