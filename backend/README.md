# Backend Gemini do BLACK

O APK conversa com este Worker, que chama o Gemini no servidor. Nenhuma chave de API é incluída no APK.

## Configuração no Cloudflare
1. Crie um Worker e publique o conteúdo de `worker.js`.
2. Em **Settings → Variables and Secrets**, crie dois secrets:
   - `GEMINI_API_KEY`: sua chave do Google AI Studio.
   - `BLACK_ACCESS_TOKEN`: um token aleatório longo, criado por você. Não reutilize a chave Gemini.
3. Publique novamente o Worker após cadastrar os secrets.
4. Copie a URL HTTPS do Worker.
5. No BLACK, abra BLACK CHAT, informe a URL e o mesmo token de acesso e toque em SALVAR. Em seguida, toque em **TESTAR IA** para validar a comunicação com o Worker e o Gemini.

Não envie nenhuma dessas credenciais no chat nem as grave no GitHub. Se a chave Gemini já foi compartilhada, revogue-a e crie outra.

## Endpoint
`POST /api/chat` com `Authorization: Bearer <BLACK_ACCESS_TOKEN>`. O endpoint aceita `{"message":"..."}` para uma mensagem simples ou `{"messages":[{"role":"user|assistant","text":"..."}]}` com até 12 mensagens recentes; resposta `{"reply":"..."}`. O APK 2.4.0 envia o contexto recente para manter continuidade na conversa.

## Segurança e limites
- O token de acesso reduz chamadas não autorizadas, mas não é autenticação forte de usuário: ele fica armazenado localmente no aparelho e pode ser extraído de um dispositivo comprometido.
- Configure rate limiting e limites de uso/custos no Cloudflare e no Google AI Studio antes de disponibilizar o Worker publicamente.
- O CORS é aberto para permitir o WebView Android; a autorização é feita pelo token.
- Não envie dados pessoais ou segredos em mensagens.
- Use o BLACK para aprendizado e testes em sistemas próprios ou com autorização explícita.
