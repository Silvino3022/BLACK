// BLACK Gemini proxy — Cloudflare Workers.
// Configure GEMINI_API_KEY and BLACK_ACCESS_TOKEN as Worker secrets.
// Never put either secret in the APK or repository.
const jsonHeaders = {
  "Content-Type": "application/json; charset=utf-8",
  "Cache-Control": "no-store",
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization"
};
function json(data, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: jsonHeaders });
}
export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: jsonHeaders });
    const url = new URL(request.url);
    if (url.pathname !== "/api/chat" || request.method !== "POST") return json({ error: "Not found" }, 404);
    if (!env.GEMINI_API_KEY || !env.BLACK_ACCESS_TOKEN) return json({ error: "Backend secrets not configured" }, 503);
    const auth = request.headers.get("Authorization") || "";
    const supplied = auth.startsWith("Bearer ") ? auth.slice(7) : "";
    if (!supplied || supplied.length !== env.BLACK_ACCESS_TOKEN.length || supplied !== env.BLACK_ACCESS_TOKEN)
      return json({ error: "Unauthorized" }, 401);
    if (env.BLACK_RATE_LIMITER) {
      const key = request.headers.get("CF-Connecting-IP") || "unknown-client";
      const result = await env.BLACK_RATE_LIMITER.limit({ key });
      if (!result.success) return json({ error: "Rate limit exceeded. Try again later." }, 429);
    }
    if (request.headers.get("Content-Type")?.split(";")[0].trim() !== "application/json")
      return json({ error: "Content-Type must be application/json" }, 415);
    try {
      const rawBody = await request.text();
      if (new TextEncoder().encode(rawBody).length > 24000) return json({ error: "Request too large" }, 413);
      const body = JSON.parse(rawBody);
      let contents = [];
      if (Array.isArray(body?.messages)) {
        const messages = body.messages.slice(-12);
        for (const item of messages) {
          const role = item?.role === "assistant" ? "model" : item?.role === "user" ? "user" : null;
          const text = typeof item?.text === "string" ? item.text.trim() : "";
          if (!role || !text || text.length > 6000) return json({ error: "Invalid conversation message" }, 400);
          contents.push({ role, parts: [{ text }] });
        }
      } else {
        const message = typeof body?.message === "string" ? body.message.trim() : "";
        if (!message || message.length > 6000) return json({ error: "Invalid message" }, 400);
        contents = [{ role: "user", parts: [{ text: message }] }];
      }
      if (!contents.length || contents[contents.length - 1].role !== "user") return json({ error: "Last message must be from user" }, 400);
      const totalChars = contents.reduce((sum, item) => sum + item.parts[0].text.length, 0);
      if (totalChars > 18000) return json({ error: "Conversation too large" }, 413);
      const upstream = await fetch("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent", {
        method: "POST",
        headers: { "Content-Type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: "Você é BLACK, um assistente útil que responde em português brasileiro. Use o histórico recente para manter o contexto. Ajude com aprendizado, programação e segurança defensiva em sistemas próprios ou autorizados. Não ajude a invadir sistemas, rastrear pessoas ou acessar dados privados." }] },
          contents,
          generationConfig: { temperature: 0.7, maxOutputTokens: 900 }
        })
      });
      const result = await upstream.json();
      if (!upstream.ok) return json({ error: "Gemini request failed", providerStatus: upstream.status }, 502);
      const reply = result.candidates?.[0]?.content?.parts?.map(p => p.text || "").join("") || "Não recebi uma resposta.";
      return json({ reply });
    } catch {
      return json({ error: "Invalid request or upstream unavailable" }, 400);
    }
  }
};
