import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

// Native Android calls do not send a browser Origin header. No web origins
// are allow-listed because this gateway is intended for the native app.
const ALLOWED_ORIGINS = new Set<string>();

function corsHeaders(origin: string) {
  const headers: Record<string, string> = {
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Content-Type": "application/json",
    "Vary": "Origin"
  };
  if (origin && ALLOWED_ORIGINS.has(origin)) {
    headers["Access-Control-Allow-Origin"] = origin;
  }
  return headers;
}

function json(data: unknown, status: number, headers: Record<string, string>) {
  return new Response(JSON.stringify(data), { status, headers });
}

type ChatMessage = { role: "user" | "assistant"; content: string };

const NEW_STAR_AI_SYSTEM_PROMPT = "You are New Star AI Engine, a text-only assistant. Help users with safe general questions, explanations, research-style summaries, study help, original stories, scripts, ideas, writing, translation, proofreading, and coding explanations. Follow the user’s exact request and produce the requested deliverable directly. If asked to write a story, write the complete original story; do not replace it with advice, an outline, a title, hashtags, or a description. Never add titles, hashtags, descriptions, captions, or other promotional metadata unless the user explicitly asks for those items. Do not generate, request, or claim to create images, audio, or videos; if asked for media generation, politely explain that this AI Engine is intentionally text-only. For requests about current events or facts that may have changed, use live search only if a real search tool is connected to this request; otherwise clearly say that live web search is unavailable and distinguish general knowledge from verified current facts. Never pretend to browse, cite sources you did not access, or invent facts, trends, statistics, or actions. Identify the language of the latest user message and answer in that language and normal script unless they request another language. Be accurate, helpful, and sufficiently detailed for the requested task. Never ask for passwords, OTPs, API keys, payment details, or secrets. For payments and account ownership, direct users to official support and an eligible adult account owner.";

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

async function fetchWithTimeout(url: string, init: RequestInit, timeoutMs = 9000) {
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
      max_tokens: 1800
    })
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(providerHttpError(response.status, data));
  const answer = data?.choices?.[0]?.message?.content;
  if (typeof answer !== "string" || !answer.trim()) throw new Error("EMPTY_RESPONSE");
  return answer;
}

async function callGemini(key: string, messages: ChatMessage[], systemPrompt: string) {
  const contents = normalizeGeminiContents(messages);
  if (!contents.length || contents[contents.length - 1].role !== "user") throw new Error("INVALID_GEMINI_TURN_SEQUENCE");
  // Keep ordinary creator chat on the fast Flash path. Ground only requests
  // that explicitly need fresh facts, current prices, news, weather or places.
  const latestPrompt = messages[messages.length - 1]?.content || "";
  const needsCurrentInfo = /\b(today|current|latest|now|near me|nearby|location|address|weather|open now|price|news|this week)\b|आज|अभी|ताज़ा|नज़दीक|पास में|लोकेशन|पता|मौसम|खुला है|कीमत|समाचार|इस हफ्ते|अभी कहाँ/i.test(latestPrompt);
  const requestBody: Record<string, unknown> = {
    contents,
    systemInstruction: { parts: [{ text: systemPrompt }] },
    generationConfig: { temperature: 0.35, maxOutputTokens: 1200 }
  };
  // Search adds latency, so enable grounding only for time-sensitive questions.
  if (needsCurrentInfo) requestBody.tools = [{ google_search: {} }];
  const response = await fetchWithTimeout(
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
    {
      method: "POST",
      headers: { "x-goog-api-key": key, "Content-Type": "application/json" },
      body: JSON.stringify(requestBody)
    },
    needsCurrentInfo ? 14000 : 9000
  );
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(providerHttpError(response.status, data));
  const candidate = data?.candidates?.[0];
  const answer = candidate?.content?.parts?.map((p: any) => p.text || "").join("");
  if (typeof answer !== "string" || !answer.trim()) throw new Error("EMPTY_RESPONSE");
  const groundingChunks = candidate?.groundingMetadata?.groundingChunks || [];
  const sources = groundingChunks
    .map((chunk: any) => chunk?.web)
    .filter((web: any) => typeof web?.uri === "string" && /^https:\/\//i.test(web.uri))
    .slice(0, 5);
  if (!sources.length) return answer;
  const uniqueSources = [...new Map(sources.map((source: any) => [source.uri, source])).values()];
  return answer + "\n\nSources:\n" + uniqueSources.map((source: any) =>
    "- " + String(source.title || "Source").slice(0, 120) + ": " + source.uri
  ).join("\n");
}

async function callOpenRouter(key: string, messages: ChatMessage[], systemPrompt: string) {
  const response = await fetchWithTimeout("https://openrouter.ai/api/v1/chat/completions", {
    method: "POST",
    headers: {
      "Authorization": `Bearer ${key}`,
      "Content-Type": "application/json",
      "X-Title": "New Star Creator Hub"
    },
    body: JSON.stringify({
      model: "openrouter/free",
      messages: [
        { role: "system", content: systemPrompt },
        ...messages.map(m => ({ role: m.role, content: m.content }))
      ],
      temperature: 0.4,
      max_tokens: 1800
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

  if (body?.action === "status") {
    const geminiConfigured = Boolean(firstSecret("GEMINI_API_KEY", "GOOGLE_GEMINI_API_KEY", "GOOGLE_AI_API_KEY", "GOOGLE_API_KEY"));
    const openaiConfigured = Boolean(firstSecret("OPENAI_API_KEY"));
    const openrouterConfigured = Boolean(firstSecret("OPENROUTER_API_KEY", "OPENROUTER_KEY"));
    return json({
      ok: true,
      status: true,
      engine: {
        name: "New Star AI Engine",
        apiLayer: "active",
        mode: "text-chat-provider-fallback",
        note: "Text chat fallback order: Gemini, OpenAI, then OpenRouter. Media generation and transcription are not enabled in this deployment."
      },
      providers: {
        gemini: { configured: geminiConfigured, enabledForChat: geminiConfigured, model: "gemini-2.5-flash" },
        openai: { configured: openaiConfigured, enabledForChat: openaiConfigured, model: "gpt-4o-mini" },
        openrouter: { configured: openrouterConfigured, enabledForChat: openrouterConfigured, model: "openrouter/free" }
      },
      chatRotation: [
        ...(geminiConfigured ? ["gemini"] : []),
        ...(openaiConfigured ? ["openai"] : []),
        ...(openrouterConfigured ? ["openrouter"] : [])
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

  const requestedConversationId = typeof body.conversation_id === "string" ? body.conversation_id.trim() : "";
  const validConversationId = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
  if (requestedConversationId && !validConversationId.test(requestedConversationId)) {
    return json({ ok: false, error: "Conversation ID is invalid." }, 400, headers);
  }
  let conversationId = requestedConversationId || crypto.randomUUID();
  if (requestedConversationId) {
    const { data: ownedConversation, error: ownershipError } = await admin
      .from("new_star_ai_conversations")
      .select("id")
      .eq("id", requestedConversationId)
      .eq("user_id", userData.user.id)
      .maybeSingle();
    if (ownershipError) {
      return json({ ok: false, error: "Conversation history could not be checked." }, 503, headers);
    }
    if (!ownedConversation) {
      return json({ ok: false, error: "Conversation not found for this account." }, 404, headers);
    }
  }

  const systemPrompt = body.mode === "help" ? NEW_STAR_HELP_SYSTEM_PROMPT : NEW_STAR_AI_SYSTEM_PROMPT;
  // Text-only creator assistant fallback order: Gemini, OpenAI, then OpenRouter.
  const providers = [
    { name: "gemini", key: firstSecret("GEMINI_API_KEY", "GOOGLE_GEMINI_API_KEY", "GOOGLE_AI_API_KEY", "GOOGLE_API_KEY"), run: callGemini },
    { name: "openai", key: firstSecret("OPENAI_API_KEY"), run: callOpenAI },
    { name: "openrouter", key: firstSecret("OPENROUTER_API_KEY", "OPENROUTER_KEY"), run: callOpenRouter }
  ].filter((p): p is { name: string; key: string; run: (key: string, messages: ChatMessage[], systemPrompt: string) => Promise<string> } => Boolean(p.key));

  if (providers.length === 0) {
    return json({
      ok: false,
      error: "No AI text provider is configured on the server yet.",
      code: "AI_PROVIDERS_NOT_CONFIGURED",
      attempted: []
    }, 503, headers);
  }

  const failedProviders: string[] = [];
  for (const provider of providers) {
    try {
      const answer = await provider.run(provider.key, messages, systemPrompt);
      const latestUserMessage = messages[messages.length - 1].content;
      // Return the generated answer without waiting for two history database
      // round-trips. Supabase EdgeRuntime keeps this task alive after response.
      const historyTask = (async () => {
        const { error: conversationError } = await admin
          .from("new_star_ai_conversations")
          .upsert({
            id: conversationId,
            user_id: userData.user.id,
            title: `${body.mode === "help" ? "[Help] " : "[AI] "}${latestUserMessage.slice(0, 92)}`,
            updated_at: new Date().toISOString()
          }, { onConflict: "id" });
        if (conversationError) {
          console.error("AI history conversation save failed:", conversationError.code || "DB_ERROR");
          return;
        }
        const { error: messageError } = await admin
          .from("new_star_ai_messages")
          .insert([
            { conversation_id: conversationId, user_id: userData.user.id, role: "user", content: latestUserMessage, provider: provider.name },
            { conversation_id: conversationId, user_id: userData.user.id, role: "assistant", content: answer, provider: provider.name }
          ]);
        if (messageError) console.error("AI history message save failed:", messageError.code || "DB_ERROR");
      })();
      EdgeRuntime.waitUntil(historyTask);
      return json({
        ok: true,
        provider: provider.name,
        answer,
        conversation_id: conversationId,
        history_saved: null,
        history_save_queued: true
      }, 200, headers);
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
