# Backend Gemini do BLACK

O APK não contém a chave Gemini. Este Worker recebe mensagens do app e chama a API Gemini no servidor.

## Implantação
1. Crie um Worker no Cloudflare.
2. Cole o conteúdo de `worker.js`.
3. Cadastre a chave como secret do Worker com o nome `GEMINI_API_KEY` (não use variável pública e não cole a chave no app/repositório).
4. Publique o Worker e copie a URL HTTPS.
5. No BLACK, abra BLACK CHAT, cole a URL HTTPS e toque em SALVAR.

O endpoint esperado é `POST /api/chat` com JSON `{"message":"..." }`; a resposta é `{"reply":"..." }`.

## Segurança e limites
- Não exponha a chave no APK, JavaScript, histórico ou repositório.
- Restrinja uso e monitore consumo no painel do provedor; configure limites e alertas de cobrança.
- Este exemplo é uma base de integração. Antes de uso público, acrescente autenticação, rate limiting, quotas por usuário e validação de origem.
- Não envie dados pessoais ou segredos em mensagens.
- O assistente deve ser usado apenas para aprendizado e sistemas próprios/autorizados.
