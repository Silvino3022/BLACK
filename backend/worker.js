// BLACK Gemini proxy — deploy with Cloudflare Workers.
// Configure GEMINI_API_KEY as a Worker secret; never place it in the APK.
export default {
  async fetch(request, env) {
    const cors = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      "Content-Type": "application/json"
    };
    if (request.method === "OPTIONS") return new Response(null, { headers: cors });
    const url = new URL(request.url);
    if (url.pathname !== "/api/chat" || request.method !== "POST")
      return new Response(JSON.stringify({ error: "Not found" }), { status: 404, headers: cors });
    if (!env.GEMINI_API_KEY)
      return new Response(JSON.stringify({ error: "Server key not configured" }), { status: 503, headers: cors });
    try {
      const body = await request.json();
      const message = typeof body.message === "string" ? body.message.trim() : "";
      if (!message || message.length > 6000)
        return new Response(JSON.stringify({ error: "Invalid message" }), { status: 400, headers: cors });
      const upstream = await fetch("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent", {
        method: "POST",
        headers: { "Content-Type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: "Você é BLACK, um assistente útil que responde em português brasileiro. Ajude com aprendizado, programação e segurança defensiva em sistemas próprios ou autorizados. Não ajude a invadir sistemas, rastrear pessoas ou acessar dados privados." }] },
          contents: [{ role: "user", parts: [{ text: message }] }],
          generationConfig: { temperature: 0.7, maxOutputTokens: 900 }
        })
      });
      const result = await upstream.json();
      if (!upstream.ok) return new Response(JSON.stringify({ error: "Gemini request failed" }), { status: 502, headers: cors });
      const reply = result.candidates?.[0]?.content?.parts?.map(p => p.text || "").join("") || "Não recebi uma resposta.";
      return new Response(JSON.stringify({ reply }), { headers: cors });
    } catch {
      return new Response(JSON.stringify({ error: "Invalid request" }), { status: 400, headers: cors });
    }
  }
};
