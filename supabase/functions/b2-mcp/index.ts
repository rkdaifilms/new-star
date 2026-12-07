import "jsr:@supabase/functions-js/edge-runtime.d.ts";

import { McpServer } from "npm:@modelcontextprotocol/sdk@1.25.3/server/mcp.js";
import { WebStandardStreamableHTTPServerTransport } from "npm:@modelcontextprotocol/sdk@1.25.3/server/webStandardStreamableHttp.js";
import {
  HeadObjectCommand,
  ListObjectsV2Command,
  PutObjectCommand,
  S3Client,
} from "npm:@aws-sdk/client-s3@3.883.0";
import { getSignedUrl } from "npm:@aws-sdk/s3-request-presigner@3.883.0";
import { z } from "npm:zod@4.1.13";

const REQUIRED_PREFIX = "new-star/";
const MAX_LIST_KEYS = 100;
const UPLOAD_URL_TTL_SECONDS = 300;

function jsonError(message: string, status: number): Response {
  return Response.json(
    { error: message },
    { status, headers: { "Cache-Control": "no-store" } },
  );
}

function constantTimeEquals(left: string, right: string): boolean {
  const a = new TextEncoder().encode(left);
  const b = new TextEncoder().encode(right);
  let difference = a.length ^ b.length;
  const length = Math.max(a.length, b.length);
  for (let i = 0; i < length; i++) {
    difference |= (a[i] ?? 0) ^ (b[i] ?? 0);
  }
  return difference === 0;
}

function getConfig() {
  const endpoint = Deno.env.get("B2_ENDPOINT")?.trim();
  const region = Deno.env.get("B2_REGION")?.trim();
  const bucket = Deno.env.get("B2_BUCKET")?.trim();
  const keyId = Deno.env.get("B2_KEY_ID")?.trim();
  const applicationKey = Deno.env.get("B2_APPLICATION_KEY")?.trim();
  const accessToken = Deno.env.get("B2_MCP_ACCESS_TOKEN")?.trim();

  if (!endpoint || !region || !bucket || !keyId || !applicationKey || !accessToken) {
    throw new Error("B2 MCP is not configured. Ask the project administrator to set its server-side secrets.");
  }
  if (accessToken.length < 32) {
    throw new Error("B2 MCP access token must be at least 32 characters.");
  }

  const parsedEndpoint = new URL(endpoint);
  if (parsedEndpoint.protocol !== "https:" || !parsedEndpoint.hostname.endsWith(".backblazeb2.com")) {
    throw new Error("B2_ENDPOINT must be the HTTPS S3 endpoint for this Backblaze region.");
  }

  return { endpoint, region, bucket, keyId, applicationKey, accessToken };
}

function makeS3Client(config: ReturnType<typeof getConfig>): S3Client {
  return new S3Client({
    endpoint: config.endpoint,
    region: config.region,
    forcePathStyle: true,
    credentials: {
      accessKeyId: config.keyId,
      secretAccessKey: config.applicationKey,
    },
  });
}

function safeObjectKey(value: string): string {
  const key = value.trim();
  if (
    !key.startsWith(REQUIRED_PREFIX) ||
    key.length > 1024 ||
    key.includes("\\") ||
    key.split("/").some((part) => part === "." || part === "..")
  ) {
    throw new Error("Object key must be inside the new-star/ folder.");
  }
  return key;
}

function buildServer(config: ReturnType<typeof getConfig>, s3: S3Client): McpServer {
  const server = new McpServer({
    name: "new-star-backblaze-b2",
    version: "1.0.0",
  });

  server.registerTool(
    "b2_list_objects",
    {
      title: "List New Star B2 files",
      description: "List files only inside the New Star new-star/ folder. This tool is read-only.",
      inputSchema: {
        prefix: z.string().max(500).optional(),
        maxKeys: z.number().int().min(1).max(MAX_LIST_KEYS).default(50),
        continuationToken: z.string().max(4096).optional(),
      },
      annotations: { readOnlyHint: true, destructiveHint: false, openWorldHint: false },
    },
    async ({ prefix, maxKeys, continuationToken }) => {
      const safePrefix = prefix
        ? safeObjectKey(prefix.endsWith("/") ? prefix : prefix + "/")
        : REQUIRED_PREFIX;
      const result = await s3.send(new ListObjectsV2Command({
        Bucket: config.bucket,
        Prefix: safePrefix,
        MaxKeys: maxKeys,
        ContinuationToken: continuationToken,
      }));
      const objects = (result.Contents ?? []).map((item) => ({
        key: item.Key ?? "",
        sizeBytes: item.Size ?? 0,
        lastModified: item.LastModified?.toISOString() ?? null,
        etag: item.ETag ?? null,
      }));
      return {
        content: [{
          type: "text",
          text: JSON.stringify({
            bucket: config.bucket,
            prefix: safePrefix,
            objects,
            isTruncated: result.IsTruncated ?? false,
            nextContinuationToken: result.NextContinuationToken ?? null,
          }),
        }],
      };
    },
  );

  server.registerTool(
    "b2_get_object_metadata",
    {
      title: "Get New Star B2 file metadata",
      description: "Read metadata for one object inside the New Star new-star/ folder. This tool does not download or modify the file.",
      inputSchema: { key: z.string().min(1).max(1024) },
      annotations: { readOnlyHint: true, destructiveHint: false, openWorldHint: false },
    },
    async ({ key }) => {
      const objectKey = safeObjectKey(key);
      const result = await s3.send(new HeadObjectCommand({
        Bucket: config.bucket,
        Key: objectKey,
      }));
      return {
        content: [{
          type: "text",
          text: JSON.stringify({
            key: objectKey,
            sizeBytes: result.ContentLength ?? null,
            contentType: result.ContentType ?? null,
            lastModified: result.LastModified?.toISOString() ?? null,
            etag: result.ETag ?? null,
            metadata: result.Metadata ?? {},
          }),
        }],
      };
    },
  );

  server.registerTool(
    "b2_create_upload_url",
    {
      title: "Create a temporary New Star B2 upload URL",
      description: "Create a single-use-in-practice, five-minute presigned upload URL for a video or image under new-star/mcp-uploads/. Creating the URL does not upload a file. No delete or overwrite tools are exposed.",
      inputSchema: {
        fileName: z.string().min(1).max(160),
        contentType: z.enum([
          "video/mp4",
          "video/webm",
          "video/quicktime",
          "image/jpeg",
          "image/png",
          "image/webp",
          "image/gif",
        ]),
      },
      annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false },
    },
    async ({ fileName, contentType }) => {
      const normalizedName = fileName
        .normalize("NFKC")
        .replace(/[^A-Za-z0-9._-]/g, "_")
        .replace(/^\.+/, "")
        .slice(0, 120);
      if (!normalizedName) throw new Error("File name is not valid.");

      const key = REQUIRED_PREFIX + "mcp-uploads/" + crypto.randomUUID() + "-" + normalizedName;
      const command = new PutObjectCommand({
        Bucket: config.bucket,
        Key: key,
        ContentType: contentType,
      });
      const uploadUrl = await getSignedUrl(s3, command, {
        expiresIn: UPLOAD_URL_TTL_SECONDS,
      });
      return {
        content: [{
          type: "text",
          text: JSON.stringify({
            key,
            method: "PUT",
            contentType,
            expiresInSeconds: UPLOAD_URL_TTL_SECONDS,
            uploadUrl,
            note: "Upload the file bytes with HTTP PUT and the exact Content-Type. The URL expires in five minutes.",
          }),
        }],
      };
    },
  );


  server.registerTool(
    "b2_write_text_file",
    {
      title: "Write a New Star text file to B2",
      description: "Write a small text, Markdown, or JSON file under new-star/mcp-uploads/notes/. This creates a new uniquely named object; it does not overwrite or delete existing files.",
      inputSchema: {
        fileName: z.string().min(1).max(120),
        content: z.string().min(1).max(32000),
        contentType: z.enum(["text/plain", "text/markdown", "application/json"]),
      },
      annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false },
    },
    async ({ fileName, content, contentType }) => {
      const normalizedName = fileName
        .normalize("NFKC")
        .replace(/[^A-Za-z0-9._-]/g, "_")
        .replace(/^\\.+/, "")
        .slice(0, 100);
      if (!normalizedName) throw new Error("File name is not valid.");
      const key = REQUIRED_PREFIX + "mcp-uploads/notes/" + crypto.randomUUID() + "-" + normalizedName;
      const result = await s3.send(new PutObjectCommand({
        Bucket: config.bucket,
        Key: key,
        Body: content,
        ContentType: contentType,
      }));
      return {
        content: [{
          type: "text",
          text: JSON.stringify({
            written: true,
            key,
            contentType,
            sizeBytes: new TextEncoder().encode(content).length,
            etag: result.ETag ?? null,
          }),
        }],
      };
    },
  );

  return server;
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") {
    return new Response(null, {
      status: 204,
      headers: {
        "Access-Control-Allow-Origin": "https://chatgpt.com",
        "Access-Control-Allow-Methods": "POST, GET, DELETE, OPTIONS",
        "Access-Control-Allow-Headers": "authorization, content-type, mcp-session-id, mcp-protocol-version, accept",
        "Access-Control-Expose-Headers": "mcp-session-id, mcp-protocol-version",
        "Vary": "Origin",
      },
    });
  }

  let config: ReturnType<typeof getConfig>;
  try {
    config = getConfig();
  } catch (error) {
    console.error("B2 MCP configuration error:", error);
    return jsonError("B2 MCP is not configured by the project administrator.", 503);
  }

  const authorization = request.headers.get("Authorization") ?? "";
  const suppliedToken = authorization.startsWith("Bearer ")
    ? authorization.slice("Bearer ".length).trim()
    : "";
  if (!suppliedToken || !constantTimeEquals(suppliedToken, config.accessToken)) {
    return new Response(JSON.stringify({ error: "Unauthorized" }), {
      status: 401,
      headers: {
        "Content-Type": "application/json",
        "Cache-Control": "no-store",
        "WWW-Authenticate": 'Bearer realm="New Star B2 MCP"',
      },
    });
  }

  if (!["POST", "GET", "DELETE"].includes(request.method)) {
    return jsonError("Method not allowed.", 405);
  }

  const s3 = makeS3Client(config);
  const server = buildServer(config, s3);
  const transport = new WebStandardStreamableHTTPServerTransport({ sessionIdGenerator: undefined });

  try {
    await server.connect(transport);
    return await transport.handleRequest(request);
  } catch (error) {
    console.error("B2 MCP request failed:", error);
    return jsonError("B2 MCP request failed. Check the server logs.", 500);
  }
});
