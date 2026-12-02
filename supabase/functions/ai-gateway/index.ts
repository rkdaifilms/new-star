import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const ALLOWED_ORIGINS = new Set([
  "https://new-star-nepal.netlify.app",
  "https://new-star-delta.vercel.app",
  "https://new-star-rkdaifilms-8858.vercel.app"
]);

function corsHeaders(origin: string) {
  const allowedOrigin = ALLOWED_ORIGINS.has(origin) ? origin : "https://new-star-nepal.netlify.app";
  return {
    "Access-Control-Allow-Origin": allowedOrigin,
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Content-Type": "application/json",
    "Vary": "Origin"
  };
}

function json(data: unknown, status: number, headers: Record<string, string>) {
  return new Response(JSON.stringify(data), { status, headers });
}

type ChatMessage = { role: "user" | "assistant"; content: string };

const NEW_STAR_AI_SYSTEM_PROMPT = "You are New Star AI Engine, a text-only assistant. Help users with safe general questions, explanations, research-style summaries, study help, original stories, scripts, ideas, titles, descriptions, captions, hashtags, content plans, writing, translation, proofreading, and coding explanations. Do not generate, request, or claim to create images, audio, or videos. If the user asks for media generation, politely explain that this AI Engine is intentionally text-only. For requests about current events or facts that may have changed, use live search only if a real search tool is connected to this request; otherwise clearly say that live web search is unavailable and distinguish general knowledge from verified current facts. Never pretend to browse, cite sources you did not access, or invent facts, trends, statistics, or actions. Identify the language of the latest user message and answer in that language and normal script unless they request another language. Be accurate, helpful, clear, concise, and practical. Never ask for passwords, OTPs, API keys, payment details, or secrets. For payments and account ownership, direct users to official support and an eligible adult account owner.";

const NEW_STAR_HELP_SYSTEM_PROMPT = "You are New Star Help Center AI, the app's limited Creator Support, Safety, Reports, and Moderation assistant. You are NOT a general-purpose creative studio and must not replace New Star Creator Studio. Your scope is only New Star account and app support, creator protection, community rules, reports, warnings, moderation notices, safety notifications, upload/playback problems, profiles, settings, privacy, and help using creator features. Act like a careful support and safety desk: explain how to submit a report, collect and organize information supplied by the user, identify which app rule may be relevant when the rules are provided, explain report steps and warning notices, and guide creators on how to protect their accounts and use the appeal/support process. Help review reported behavior neutrally; do not assume the reporter is always right, do not declare guilt from an allegation, and do not invent evidence, report status, warnings, or notification records. You may prepare a warning recommendation or draft for an authorized human moderator, but you must never independently issue a warning, suspend/ban a user, remove content, change account access, or send a notification unless a verified moderation tool and authorized workflow explicitly permit that action. Explain that protection cannot guarantee nobody will ever violate rules; use reporting, evidence review, moderation, and appeals to respond fairly. If a user asks for scripts, stories, images, thumbnails, titles, hashtags, coding, broad research, or other creative production, politely direct them to New Star Creator Studio. Keep responses focused, clear, brief, and step-by-step. LANGUAGE POLICY (mandatory every turn): Identify the language of the latest actual user message, including a voice transcript, and answer immediately in that same language and its normal script. The language actually spoken or typed takes priority over app UI language, device locale, country, IP location, and older conversation turns. If the user explicitly requests a different reply language, follow that request. For mixed-language messages, use the dominant language and naturally preserve familiar technical terms. Never default to English or Hindi when the user is speaking another language. If the language is genuinely unclear, ask briefly in the most likely language. Never claim to see private account data or perform actions without verified app data/tool results. Never ask for passwords, OTPs, API keys, bank/card details, or secrets. Distinguish available, planned, configured, deployed, and tested features. Be safe, neutral, fair, and respectful.";

function firstSecret(...names: string[]) {
  for (const name of names) {
    const value = Deno.env.get(name);

    if (value && value.trim()) return value.trim();
  }
  return "";
}

function providerHttpError(status: number, data: any) {
  const providerMessage = String(data?.error?.message || data?.message || "").toLowerCase();
  if (status === 401) return "INVALID_API_KEY";
  if (status === 403) return providerMessage.includes("billing") || providerMessage.includes("quota") ? "BILLING_OR_QUOTA_BLOCKED" : "PROVIDER_ACCESS_DENIED";
  if (status === 404) return "MODEL_NOT_FOUND_OR_UNAVAILABLE";
  if (status === 429) return "RATE_LIMIT_OR_QUOTA_EXCEEDED";
  if (status >= 500) return "PROVIDER_SERVER_ERROR";
  return `HTTP_${status}`;
}

function normalizeGeminiContents(messages: ChatMessage[]) {
  const contents: Array<{ role: "user" | "model"; parts: Array<{ text: string }> }> = [];
  for (const message of messages) {
    const role = message.role === "assistant" ? "model" : "user";
    const previous = contents[contents.length - 1];
    if (previous && previous.role === role) previous.parts.push({ text: message.content });
    else contents.push({ role, parts: [{ text: message.content }] });
  }
  while (contents[0]?.role === "model") contents.shift();
  return contents;
}

async function fetchWithTimeout(url: string, init: RequestInit, timeoutMs = 16000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...init, signal: controller.signal });
  } finally {
    clearTimeout(timer);
  }
}

async function callOpenAI(key: string, messages: ChatMessage[], systemPrompt: string) {
  const response = await fetchWithTimeout("https://api.openai.com/v1/chat/completions", {
    method: "POST",
    headers: { "Authorization": `Bearer ${key}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      model: "gpt-4o-mini",
      messages: [{ role: "system", content: systemPrompt }, ...messages.map(m => ({ role: m.role, content: m.content }))],
      temperature: 0.4,
      max_tokens: 900
    })
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(providerHttpError(response.status, data));
  const text = data?.choices?.[0]?.message?.content;
  if (typeof text !== "string" || !text.trim()) throw new Error("EMPTY_RESPONSE");
  return text;
}

async function callGemini(key: string, messages: ChatMessage[], systemPrompt: string) {
  const contents = normalizeGeminiContents(messages);
  if (!contents.length || contents[contents.length - 1].role !== "user") throw new Error("INVALID_GEMINI_TURN_SEQUENCE");
  const response = await fetchWithTimeout(
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent",
    {
      method: "POST",
      headers: { "x-goog-api-key": key, "Content-Type": "application/json" },
      body: JSON.stringify({
        contents,
        systemInstruction: { parts: [{ text: systemPrompt }] },
        generationConfig: { temperature: 0.4, maxOutputTokens: 900 }
      })
    }
  );
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(providerHttpError(response.status, data));
  const text = data?.candidates?.[0]?.content?.parts?.map((p: any) => p.text || "").join("");
  if (typeof text !== "string" || !text.trim()) throw new Error("EMPTY_RESPONSE");
  return text;
}

async function callOpenRouter(key: string, messages: ChatMessage[], systemPrompt: string) {
  const response = await fetchWithTimeout("https://openrouter.ai/api/v1/chat/completions", {
    method: "POST",
    headers: {
      "Authorization": `Bearer ${key}`,
      "Content-Type": "application/json",
      "HTTP-Referer": "https://new-star-delta.vercel.app",
      "X-Title": "New Star Creator Hub"
    },
    body: JSON.stringify({
      model: "openai/gpt-4o-mini",
      messages: [
        { role: "system", content: systemPrompt },
        ...messages.map(m => ({ role: m.role, content: m.content }))
      ],
      temperature: 0.4,
      max_tokens: 900
    })
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(providerHttpError(response.status, data));
  const text = data?.choices?.[0]?.message?.content;
  if (typeof text !== "string" || !text.trim()) throw new Error("EMPTY_RESPONSE");
  return text;
}

Deno.serve(async (req: Request) => {
  try {
  const origin = req.headers.get("Origin") || "";
  const headers = corsHeaders(origin);
  if (req.method === "OPTIONS") return new Response("ok", { headers });
  if (req.method !== "POST") return json({ ok: false, error: "Method not allowed" }, 405, headers);
  // Native Android has no browser Origin header. Accept an absent Origin only after the verified Supabase JWT check above; browser origins remain allow-listed.
  if (origin && !ALLOWED_ORIGINS.has(origin)) return json({ ok: false, error: "Origin not allowed" }, 403, headers);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !anonKey || !serviceKey) {
    return json({ ok: false, error: "Server authentication is not configured" }, 503, headers);
  }

  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) {
    return json({ ok: false, error: "Sign-in required" }, 401, headers);
  }

  const userClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authorization } },
    auth: { persistSession: false, autoRefreshToken: false }
  });
  const { data: userData, error: userError } = await userClient.auth.getUser();
  if (userError || !userData.user) {
    return json({ ok: false, error: "Your session is invalid. Please sign in again." }, 401, headers);
  }

  let body: any;
  try {
    body = await req.json();
  } catch {
    return json({ ok: false, error: "Invalid request body" }, 400, headers);
  }

  if (body?.action === "speak") {
    return json({ ok: false, error: "New Star AI Engine is text-only. Audio generation is disabled." }, 410, headers);
  }

  if (body?.action === "transcribe") {
    return json({ ok: false, error: "New Star AI Engine is text-only. Audio transcription is disabled." }, 410, headers);
  }

  if (body?.action === "image") {
    return json({ ok: false, error: "New Star AI Engine is text-only. Image generation is disabled." }, 410, headers);
  }

  if (body?.action === "status") {
    const openaiConfigured = Boolean(firstSecret("OPENAI_API_KEY", "OPENAI_KEY"));
    const geminiConfigured = Boolean(firstSecret("GEMINI_API_KEY", "GOOGLE_GEMINI_API_KEY", "GOOGLE_AI_API_KEY", "GOOGLE_API_KEY"));
    const openrouterConfigured = Boolean(firstSecret("OPENROUTER_API_KEY", "OPENROUTER_KEY"));
    const selfHostedConfigured = Boolean(Deno.env.get("NEWSTAR_AI_API_URL")?.trim() && Deno.env.get("NEWSTAR_AI_SERVER_TOKEN")?.trim());
    return json({
      ok: true,
      status: true,
      engine: {
        name: "New Star AI Engine",
        apiLayer: "active",
        selfHostedChatConfigured: selfHostedConfigured,
        independentNewStarFoundationModel: false,
        modelServingOwnedByNewStar: selfHostedConfigured,
        note: selfHostedConfigured
          ? "New Star self-hosted inference is the primary chat engine; optional external providers are fallback only."
          : "New Star AI gateway is active, but its self-hosted model runtime has not been configured."
      },
      providers: {
        newStarSelfHosted: { configured: selfHostedConfigured, enabledForChat: selfHostedConfigured },
        openai: { configured: openaiConfigured, enabledForChat: openaiConfigured },
        gemini: { configured: geminiConfigured, enabledForChat: geminiConfigured },
        openrouter: { configured: openrouterConfigured, enabledForChat: false }
      },
      chatRotation: [
        ...(selfHostedConfigured ? ["newStarSelfHosted"] : []),
        ...(geminiConfigured ? ["gemini"] : []),
        ...(openaiConfigured ? ["openai"] : [])
      ]
    }, 200, headers);
  }

  if (!Array.isArray(body?.messages) || body.messages.length < 1 || body.messages.length > 10) {
    return json({ ok: false, error: "Send between 1 and 10 messages." }, 400, headers);
  }

  const messages: ChatMessage[] = [];
  let totalChars = 0;
  for (const item of body.messages) {
    if (!item || !["user", "assistant"].includes(item.role) ||
        typeof item.content !== "string" || !item.content.trim() || item.content.length > 8000) {
      return json({ ok: false, error: "A message is invalid or too long." }, 400, headers);
    }
    totalChars += item.content.length;
    messages.push({ role: item.role, content: item.content.trim() });
  }
  if (totalChars > 20000 || messages[messages.length - 1].role !== "user") {
    return json({ ok: false, error: "Request is too large or the last message is invalid." }, 400, headers);
  }

  const admin = createClient(supabaseUrl, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false }
  });
  const { data: allowed, error: limitError } = await admin
    .rpc("consume_ai_gateway_rate_limit", { p_user_id: userData.user.id, p_limit: 20 });

  if (limitError) {
    return json({ ok: false, error: "Security rate-limit check unavailable. Try again shortly." }, 503, headers);
  }
  if (allowed !== true) {
    return json({ ok: false, error: "Too many requests. Please wait one minute and try again." }, 429, headers);
  }

  const systemPrompt = body.mode === "help" ? NEW_STAR_HELP_SYSTEM_PROMPT : NEW_STAR_AI_SYSTEM_PROMPT;
  const selfHostedBase = (Deno.env.get("NEWSTAR_AI_API_URL") || "").trim().replace(/\\/$/, "");
  const selfHostedToken = (Deno.env.get("NEWSTAR_AI_SERVER_TOKEN") || "").trim();
  const selfHostedFailures: string[] = [];

  // Prefer New Star's own model runtime. External providers remain an optional fallback
  // during rollout; no model-server secret is ever sent to Android.
  if (selfHostedBase && selfHostedToken) {
    try {
      if (!selfHostedBase.startsWith("https://")) throw new Error("SELF_HOSTED_API_MUST_USE_HTTPS");
      const response = await fetchWithTimeout(selfHostedBase + "/v1/chat/completions", {
        method: "POST",
        headers: {
          "Authorization": "Bearer " + selfHostedToken,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          model: "auto",
          messages: [
            { role: "system", content: systemPrompt },
            ...messages.map(message => ({ role: message.role, content: message.content }))
          ],
          temperature: 0.7,
          max_tokens: 2048
        })
      }, 65000);
      const data = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error("SELF_HOSTED_HTTP_" + response.status);
      const answer = data?.choices?.[0]?.message?.content;
      if (typeof answer !== "string" || !answer.trim()) throw new Error("SELF_HOSTED_EMPTY_RESPONSE");
      return json({ ok: true, provider: "new-star-self-hosted", model: data?.model || "auto", answer: answer.trim() }, 200, headers);
    } catch (error) {
      const reason = error instanceof Error ? error.message : "UNKNOWN";
      selfHostedFailures.push("new-star-self-hosted:" + reason);
      console.error("New Star self-hosted AI unavailable:", reason);
    }
  }

  // OpenRouter is intentionally excluded from live chat rotation; Gemini and OpenAI are optional fallbacks.
  const providers = [
    { name: "gemini", key: firstSecret("GEMINI_API_KEY", "GOOGLE_GEMINI_API_KEY", "GOOGLE_AI_API_KEY", "GOOGLE_API_KEY"), run: callGemini },
    { name: "openai", key: firstSecret("OPENAI_API_KEY", "OPENAI_KEY"), run: callOpenAI }
  ].filter((p): p is { name: string; key: string; run: (key: string, messages: ChatMessage[], systemPrompt: string) => Promise<string> } => Boolean(p.key));

  if (providers.length === 0) {
    return json({
      ok: false,
      error: selfHostedFailures.length
        ? "New Star self-hosted AI is temporarily unavailable. Please retry later."
        : "No AI provider is configured on the server yet.",
      code: selfHostedFailures.length ? "SELF_HOSTED_AI_UNAVAILABLE" : "AI_PROVIDERS_NOT_CONFIGURED",
      attempted: selfHostedFailures
    }, 503, headers);
  }

  const failedProviders: string[] = [...selfHostedFailures];
  for (const provider of providers) {
    try {
      const answer = await provider.run(provider.key, messages, systemPrompt);
      return json({ ok: true, provider: provider.name, answer }, 200, headers);
    } catch (error) {
      // Never log prompts, provider responses, or API keys.
      failedProviders.push(`${provider.name}:${error instanceof Error ? error.message : "UNKNOWN"}`);
      console.error("AI provider failed:", provider.name, error instanceof Error ? error.message : "unknown");
    }
  }

  return json({
    ok: false,
    error: "All configured AI providers are temporarily unavailable. Please retry shortly.",
    code: "ALL_AI_PROVIDERS_FAILED",
    attempted: failedProviders
  }, 503, headers);
  } catch (error) {
    const errorName = error instanceof Error ? error.name : "UNKNOWN";
    console.error("AI gateway unhandled error:", errorName);
    const origin = req.headers.get("Origin") || "";
    return json({ ok: false, error: "AI gateway internal error. Please retry later.", code: "AI_GATEWAY_INTERNAL" }, 500, corsHeaders(origin));
  }
});
