# BLACK — arquitetura Linux Server e Google Search

## Arquitetura escolhida
- Aplicativo Android BLACK: interface, voz e abertura de painéis HTTPS.
- Backend Gemini: Cloudflare Worker existente, separado do servidor Linux.
- Servidor Linux: máquina ou VPS que o usuário administra; ainda precisa ser contratada/criada e configurada.
- Rede privada: prefira Tailscale ou WireGuard para limitar o acesso administrativo ao próprio usuário.
- Painel: HTTPS com certificado válido e autenticação própria. Não exponha SSH ou painéis administrativos diretamente à internet sem controles adequados.

## O que foi implementado no app
- Módulo BLACK GOOGLE: pesquisa manual abre Google Search no navegador, sem OAuth e sem acesso a Gmail, Drive ou Fotos.
- Módulo BLACK LINUX SERVER: permite salvar uma origem HTTPS e abrir o painel web do servidor.
- O app não armazena senha do servidor e não oferece shell remoto, execução arbitrária de comandos ou agente de administração nesta etapa.

## O que falta para conectar um servidor real
1. Criar ou escolher um servidor Linux que pertença/esteja sob administração do usuário.
2. Configurar VPN privada e HTTPS.
3. Publicar um painel web de administração com autenticação e permissões mínimas.
4. Informar no BLACK somente a origem HTTPS do painel.
5. Testar acesso pelo aparelho e confirmar que o painel não fica público sem necessidade.

Não envie endereço privado, senhas, chaves SSH ou tokens no chat. Para integrar APIs administrativas no futuro, implemente endpoints limitados e auditáveis (por exemplo, somente status e inventário), autenticação individual, autorização por função, rate limiting e logs. Não crie endpoint genérico que execute comandos de shell enviados pelo app.

## Google Search
O módulo usa uma pesquisa iniciada pelo usuário e abre `https://www.google.com/search`. Não há scraping automatizado, login de conta, OAuth nem acesso a dados pessoais Google. O conteúdo dos resultados é exibido pelo próprio Google no navegador.
