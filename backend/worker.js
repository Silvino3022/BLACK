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
    if (!["/api/chat", "/api/shop-script", "/api/shop-products", "/api/shop-voice"].includes(url.pathname) || request.method !== "POST") return json({ error: "Not found" }, 404);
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
      if (url.pathname === "/api/shop-products") {
        if (!env.SHOPEE_APP_ID || !env.SHOPEE_APP_SECRET)
          return json({ error: "Conecte a Open API de Afiliados Shopee: configure SHOPEE_APP_ID e SHOPEE_APP_SECRET nos secrets do Worker." }, 503);
        const keyword = typeof body?.keyword === "string" ? body.keyword.trim().slice(0, 80) : "";
        if (!keyword) return json({ error: "Informe uma palavra-chave de produto." }, 400);
        const page = Math.max(1, Math.min(10, Number.parseInt(body?.page, 10) || 1));
        const limit = Math.max(1, Math.min(50, Number.parseInt(body?.limit, 10) || 30));
        const graph = {
          query: "query { productOfferV2(keyword: \"" + keyword.replace(/\\/g,"\\\\").replace(/"/g,'\\"') + "\", listType: 1, sortType: 5, page: " + page + ", limit: " + limit + ") { nodes { itemId productName imageUrl priceMin priceMax commissionRate commission sales ratingStar shopName productLink offerLink } pageInfo { hasNextPage } } }"
        };
        const bodyText = JSON.stringify(graph);
        const timestamp = Math.floor(Date.now() / 1000).toString();
        const encoder = new TextEncoder();
        const digest = async (value) => new Uint8Array(await crypto.subtle.digest("SHA-256", encoder.encode(value)));
        const hex = (bytes) => Array.from(bytes, b => b.toString(16).padStart(2, "0")).join("");
        const signature = hex(await digest(env.SHOPEE_APP_ID + timestamp + bodyText + env.SHOPEE_APP_SECRET));
        const shopeeResponse = await fetch("https://open-api.affiliate.shopee.com.br/graphql", {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "Authorization": "SHA256 Credential=" + env.SHOPEE_APP_ID + ", Timestamp=" + timestamp + ", Signature=" + signature
          },
          body: bodyText
        });
        const data = await shopeeResponse.json();
        if (!shopeeResponse.ok || data.errors?.length)
          return json({ error: "A Shopee recusou a consulta. Verifique se sua Open API está liberada e se as credenciais estão corretas.", details: data.errors || undefined }, 502);
        const offers = data.data?.productOfferV2;
        return json({ products: offers?.nodes || [], hasNextPage: !!offers?.pageInfo?.hasNextPage, keyword });
      }
      if (url.pathname === "/api/shop-voice") {
        const text = typeof body?.text === "string" ? body.text.trim().slice(0, 4500) : "";
        if (!text) return json({ error: "Informe o texto da narração." }, 400);
        const upstream = await fetch("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent", {
          method: "POST",
          headers: { "Content-Type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY },
          body: JSON.stringify({
            contents: [{ parts: [{ text: "Leia em português brasileiro, com voz natural, clara, animada e ritmo de anúncio curto. Leia somente o texto a seguir, sem acrescentar palavras: " + text }] }],
            generationConfig: {
              responseModalities: ["AUDIO"],
              speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName: "Kore" } } }
            }
          })
        });
        const result = await upstream.json();
        if (!upstream.ok) return json({ error: "Falha ao gerar narração com Gemini TTS.", providerStatus: upstream.status, details: result.error?.message || undefined }, 502);
        const audioPart = result.candidates?.[0]?.content?.parts?.find(part => part.inlineData?.data)?.inlineData;
        if (!audioPart?.data) return json({ error: "Gemini TTS não retornou áudio." }, 502);
        const binary = atob(audioPart.data);
        let audio = new Uint8Array(binary.length);
        for (let i = 0; i < binary.length; i++) audio[i] = binary.charCodeAt(i);
        const mime = String(audioPart.mimeType || "").toLowerCase();
        if (!mime.includes("wav")) {
          // Gemini TTS returns headerless 16-bit PCM, 24 kHz, mono.
          const wav = new Uint8Array(44 + audio.length);
          const view = new DataView(wav.buffer);
          const write = (offset, value) => { for (let i = 0; i < value.length; i++) wav[offset + i] = value.charCodeAt(i); };
          write(0, "RIFF"); view.setUint32(4, 36 + audio.length, true); write(8, "WAVE"); write(12, "fmt ");
          view.setUint32(16, 16, true); view.setUint16(20, 1, true); view.setUint16(22, 1, true);
          view.setUint32(24, 24000, true); view.setUint32(28, 48000, true); view.setUint16(32, 2, true);
          view.setUint16(34, 16, true); write(36, "data"); view.setUint32(40, audio.length, true); wav.set(audio, 44); audio = wav;
        }
        return new Response(audio, { status: 200, headers: { ...jsonHeaders, "Content-Type": "audio/wav", "Content-Disposition": "inline; filename=black-shop-voice.wav" } });
      }
      if (url.pathname === "/api/shop-script") {
        const productUrl = typeof body?.productUrl === "string" ? body.productUrl.trim() : "";
        let parsedUrl;
        try { parsedUrl = new URL(productUrl); } catch { return json({ error: "Envie um link válido de produto Shopee Brasil." }, 400); }
        const host = parsedUrl.hostname.toLowerCase();
        if (parsedUrl.protocol !== "https:" || !(host === "shopee.com.br" || host.endsWith(".shopee.com.br")))
          return json({ error: "Por segurança, use um link HTTPS de shopee.com.br." }, 400);
        if (productUrl.length > 2000) return json({ error: "Link muito longo." }, 400);

        let product = { url: productUrl, title: "", description: "", image: "", price: "" };
        const supplied = body?.productData && typeof body.productData === "object" ? body.productData : {};
        product.title = typeof supplied.productName === "string" ? supplied.productName.slice(0, 500) : "";
        product.description = [
          typeof supplied.shopName === "string" ? "Loja: " + supplied.shopName.slice(0, 120) : "",
          supplied.sales != null ? "Vendas informadas pela Shopee: " + String(supplied.sales).slice(0, 30) : "",
          supplied.commissionRate != null ? "Comissão informada: " + String(supplied.commissionRate).slice(0, 30) : ""
        ].filter(Boolean).join(" | ");
        product.image = typeof supplied.imageUrl === "string" && supplied.imageUrl.startsWith("https://") ? supplied.imageUrl.slice(0, 2000) : "";
        product.price = supplied.priceMin != null ? String(supplied.priceMin).slice(0, 40) : "";

        product.description = typeof supplied.description === "string" ? supplied.description.slice(0, 1500) : product.description;

        const prompt = [
          "Crie um anúncio curto para afiliado da Shopee Brasil, em português brasileiro.",
          "Retorne SOMENTE JSON válido com as chaves: title, hook, voiceover, scenes, caption, hashtags, cta.",
          "scenes deve ser uma lista de 4 a 6 objetos com durationSeconds, visual, onScreenText.",
          "Não invente preço, desconto, avaliação, estoque, especificações ou resultados. Se não houver dados, não mencione.",
          "Não diga que comprou ou testou o produto. Use linguagem persuasiva, honesta e sem promessas enganosas.",
          "O link de afiliado deve ser mantido pelo usuário; não altere nem invente parâmetros de comissão.",
          "Produto informado: " + JSON.stringify(product),
          "Duração total desejada: aproximadamente 20 a 30 segundos. Formato vertical 9:16."
        ].join("\\n");
        const upstream = await fetch("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent", {
          method: "POST",
          headers: { "Content-Type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY },
          body: JSON.stringify({
            systemInstruction: { parts: [{ text: "Você é diretor criativo de anúncios curtos para afiliados. Seja claro, natural, persuasivo e honesto. Nunca invente características ou ofertas." }] },
            contents: [{ role: "user", parts: [{ text: prompt }] }],
            generationConfig: { temperature: 0.75, maxOutputTokens: 1200, responseMimeType: "application/json" }
          })
        });
        const result = await upstream.json();
        if (!upstream.ok) return json({ error: "Falha ao gerar roteiro com Gemini.", providerStatus: upstream.status }, 502);
        const raw = result.candidates?.[0]?.content?.parts?.map(p => p.text || "").join("") || "";
        try {
          const ad = JSON.parse(raw);
          if (!ad.title || !ad.voiceover || !Array.isArray(ad.scenes)) throw new Error("Invalid output");
          return json({ product, ad });
        } catch { return json({ error: "A IA retornou um roteiro em formato inválido. Tente novamente." }, 502); }
      }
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
