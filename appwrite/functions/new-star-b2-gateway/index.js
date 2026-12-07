import { createClient } from "@supabase/supabase-js";
import {
  S3Client,
  PutObjectCommand,
  CreateMultipartUploadCommand,
  UploadPartCommand,
  CompleteMultipartUploadCommand,
  AbortMultipartUploadCommand,
} from "@aws-sdk/client-s3";
import { getSignedUrl } from "@aws-sdk/s3-request-presigner";
import { randomUUID } from "node:crypto";

const required = ["SUPABASE_URL", "SUPABASE_ANON_KEY", "B2_ENDPOINT", "B2_REGION", "B2_BUCKET", "B2_KEY_ID", "B2_APPLICATION_KEY"];
const missing = required.filter((key) => !process.env[key]);

const supabase = process.env.SUPABASE_URL && process.env.SUPABASE_ANON_KEY
  ? createClient(process.env.SUPABASE_URL, process.env.SUPABASE_ANON_KEY, { auth: { persistSession: false, autoRefreshToken: false } })
  : null;

const s3 = process.env.B2_ENDPOINT && process.env.B2_KEY_ID && process.env.B2_APPLICATION_KEY
  ? new S3Client({
      region: process.env.B2_REGION || "us-east-005",
      endpoint: process.env.B2_ENDPOINT,
      forcePathStyle: true,
      credentials: { accessKeyId: process.env.B2_KEY_ID, secretAccessKey: process.env.B2_APPLICATION_KEY },
    })
  : null;

const json = (res, status, body) => res.json(body, status);

function safeName(value) {
  const cleaned = String(value || "upload.bin").replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 100);
  return cleaned || "upload.bin";
}

async function authenticate(req) {
  const header = req.headers?.authorization || req.headers?.Authorization || "";
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  if (!token || !supabase) throw Object.assign(new Error("Missing or invalid Supabase bearer token"), { status: 401 });
  const { data, error } = await supabase.auth.getUser(token);
  if (error || !data?.user?.id) throw Object.assign(new Error("Supabase session is not valid"), { status: 401 });
  return data.user;
}

function objectKey(userId, filename, kind) {
  const prefix = kind === "image" ? "images" : "videos";
  return `${prefix}/${userId}/${randomUUID()}-${safeName(filename)}`;
}

function assertB2() {
  if (missing.length || !s3) throw Object.assign(new Error("B2 gateway is not configured. Server environment variables are missing."), { status: 503 });
}

export default async ({ req, res, log, error }) => {
  try {
    if (req.method === "GET" && req.path === "/health") {
      return json(res, 200, { ok: true, configured: missing.length === 0, missing });
    }
    if (req.method !== "POST") return json(res, 405, { error: "Method not allowed" });

    const user = await authenticate(req);
    assertB2();
    const body = req.bodyJson || {};
    const action = String(req.path || "").split("/").filter(Boolean).join("/");

    if (action === "upload-url") {
      const size = Number(body.size);
      const contentType = String(body.contentType || "");
      if (!Number.isSafeInteger(size) || size <= 0 || size > 5 * 1024 ** 3) {
        return json(res, 400, { error: "Single-request upload must be a positive size up to 5 GB. Use multipart for larger files." });
      }
      if (!(contentType.startsWith("video/") || contentType.startsWith("image/"))) return json(res, 415, { error: "Only image and video uploads are supported." });
      const key = objectKey(user.id, body.filename, contentType.startsWith("image/") ? "image" : "video");
      const command = new PutObjectCommand({ Bucket: process.env.B2_BUCKET, Key: key, ContentType: contentType, ContentLength: size });
      const uploadUrl = await getSignedUrl(s3, command, { expiresIn: 900 });
      return json(res, 200, { uploadUrl, key, method: "PUT", headers: { "Content-Type": contentType, "Content-Length": String(size) }, expiresIn: 900 });
    }

    if (action === "multipart/create") {
      const contentType = String(body.contentType || "");
      if (!(contentType.startsWith("video/") || contentType.startsWith("image/"))) return json(res, 415, { error: "Only image and video uploads are supported." });
      const key = objectKey(user.id, body.filename, contentType.startsWith("image/") ? "image" : "video");
      const result = await s3.send(new CreateMultipartUploadCommand({ Bucket: process.env.B2_BUCKET, Key: key, ContentType: contentType }));
      return json(res, 200, { key, uploadId: result.UploadId });
    }

    if (action === "multipart/part-url") {
      const key = String(body.key || "");
      const uploadId = String(body.uploadId || "");
      const partNumber = Number(body.partNumber);
      if (!key.startsWith(`videos/${user.id}/`) && !key.startsWith(`images/${user.id}/`)) return json(res, 403, { error: "Upload key does not belong to this user." });
      if (!uploadId || !Number.isInteger(partNumber) || partNumber < 1 || partNumber > 10000) return json(res, 400, { error: "Invalid multipart part request." });
      const command = new UploadPartCommand({ Bucket: process.env.B2_BUCKET, Key: key, UploadId: uploadId, PartNumber: partNumber });
      const uploadUrl = await getSignedUrl(s3, command, { expiresIn: 900 });
      return json(res, 200, { uploadUrl, partNumber, expiresIn: 900 });
    }

    if (action === "multipart/complete") {
      const key = String(body.key || "");
      const uploadId = String(body.uploadId || "");
      const parts = Array.isArray(body.parts) ? body.parts : [];
      if (!key.startsWith(`videos/${user.id}/`) && !key.startsWith(`images/${user.id}/`)) return json(res, 403, { error: "Upload key does not belong to this user." });
      if (!uploadId || !parts.length || parts.some((p) => !Number.isInteger(Number(p.PartNumber)) || !p.ETag)) return json(res, 400, { error: "Invalid multipart completion parts." });
      const sorted = parts.map((p) => ({ PartNumber: Number(p.PartNumber), ETag: String(p.ETag) })).sort((a, b) => a.PartNumber - b.PartNumber);
      const result = await s3.send(new CompleteMultipartUploadCommand({ Bucket: process.env.B2_BUCKET, Key: key, UploadId: uploadId, MultipartUpload: { Parts: sorted } }));
      return json(res, 200, { key, etag: result.ETag || null, location: result.Location || null });
    }

    if (action === "multipart/abort") {
      const key = String(body.key || "");
      const uploadId = String(body.uploadId || "");
      if (!key.startsWith(`videos/${user.id}/`) && !key.startsWith(`images/${user.id}/`)) return json(res, 403, { error: "Upload key does not belong to this user." });
      if (!uploadId) return json(res, 400, { error: "Missing multipart upload ID." });
      await s3.send(new AbortMultipartUploadCommand({ Bucket: process.env.B2_BUCKET, Key: key, UploadId: uploadId }));
      return json(res, 200, { aborted: true });
    }

    return json(res, 404, { error: "Unknown upload action." });
  } catch (e) {
    const status = Number(e?.status) || 500;
    error?.(e?.message || String(e));
    return json(res, status, { error: status >= 500 ? "B2 upload gateway failed. Check server configuration and logs." : e.message });
  }
};
