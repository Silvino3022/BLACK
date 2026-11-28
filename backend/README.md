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
- O Worker limita o corpo bruto da requisição a 24 KB, valida o JSON e limita o tamanho do histórico enviado.
- Para ativar limitação de chamadas por IP, crie no Cloudflare um **Rate Limiting binding** chamado `BLACK_RATE_LIMITER` e associe uma regra adequada ao seu plano. O Worker aplica esse binding quando ele está configurado; sem o binding, essa camada extra fica desativada.
- Configure também limites de uso/custos no Cloudflare e no Google AI Studio antes de disponibilizar o Worker publicamente.
- O CORS é aberto para permitir o WebView Android; a autorização é feita pelo token.
- Não envie dados pessoais ou segredos em mensagens.
- Use o BLACK para aprendizado e testes em sistemas próprios ou com autorização explícita.


## Módulos OSINT, Kali e segurança do BLACK

O catálogo do aplicativo é uma seleção curada de fontes públicas, documentação e ferramentas defensivas. Ele não representa a totalidade do OSINT4ALL nem instala ou executa automaticamente todos os pacotes do Kali. Para a lista completa e atualizada de pacotes Kali, consulte https://www.kali.org/tools/. No Android, a compatibilidade depende do Termux, da arquitetura e das permissões do sistema.

O BLACK prioriza consultas passivas de domínio (RDAP, DNS, certificados e reputação), auditoria de ativos próprios, análise de código/dependências e laboratórios educacionais. Ferramentas de rastreamento de pessoas, enumeração de perfis pessoais (incluindo Sherlock), coleta de dados privados, exploração não autorizada, roubo de credenciais e automação ofensiva não são integradas. Nmap e ferramentas de teste só devem ser usadas em redes e sistemas próprios ou explicitamente autorizados.


## BLACK INTEL — spyware e ferramentas de vigilância documentadas

O aplicativo inclui um diretório educativo de pesquisas públicas sobre Pegasus (NSO Group), Predator (Intellexa/Cytrox), FinFisher/FinSpy, Hacking Team/Remote Control System e Candiru, além de fontes públicas de CISA, UK NCSC, Citizen Lab, Amnesty Security Lab, Google Threat Analysis Group, EFF, Apple e Access Now.

Este diretório não distribui vazamentos, binários, payloads, exploits, credenciais, kits de intrusão nem software de vigilância. O objetivo é estudar contexto histórico, relatórios técnicos publicados, indicadores defensivos e orientações de proteção. Não há execução de spyware nem acesso a dispositivos de terceiros.


## Publicação e teste do Worker
- No painel Cloudflare, crie ou abra o Worker, cole o conteúdo de `worker.js` e publique.
- Cadastre `GEMINI_API_KEY` e `BLACK_ACCESS_TOKEN) como **Secrets** (não como texto no código). Use uma chave Gemini própria e um token longo e exclusivo.
- Em **Settings → Variables and Secrets → Bindings**, adicione um Rate Limiting binding com o nome exato `BLACK_RATE_LIMITER`. Configure uma regra conservadora por IP para o endpoint do Worker. O limite concreto depende das opções do plano Cloudflare; valide a regra no painel.
- Publique novamente e teste no próprio BLACK com a URL HTTPS do Worker e o token correspondente.
- Respostas esperadas: sem credenciais válidas, `401`; sem secrets no Worker, `503`; excesso conforme regra de rate limit, `429`; chamada válida, `200` com `reply`.
- O rate limiting é opcional no código, mas recomendado antes de disponibilizar o endpoint. O token compartilhado no APK não substitui autenticação individual e pode ser extraído de aparelho comprometido.


## Hospedagem sem custo mensal — modo serverless

Para o perfil de orçamento zero, a opção inicial documentada é Cloudflare Workers Free. Ela hospeda o Worker HTTPS do BLACK, mas **não fornece uma máquina virtual Linux**. Portanto, não executa Kali Linux, Sherlock, Termux, SSH ou ferramentas de sistema como se fosse uma VPS.

A documentação oficial consultada informa para Workers Free até 100.000 requisições por dia e 10 ms de CPU por invocação. Esses limites podem mudar; confirme no painel antes de publicar. A cota, disponibilidade e eventual cobrança da API Gemini são independentes da hospedagem Cloudflare.

### Ativação
1. O titular da conta, com apoio de um responsável quando necessário, cria o Worker no painel Cloudflare.
2. Publica o arquivo `backend/worker.js`.
3. Cadastra `GEMINI_API_KEY` e `BLACK_ACCESS_TOKEN` como Secrets no painel.
4. Configura rate limiting quando disponível no plano e verifica os limites de uso.
5. Copia a URL HTTPS do Worker e configura-a no módulo BLACK CHAT.
6. Testa a resposta no app. Não compartilhe secrets em mensagens, capturas de tela ou commits.

O modo gratuito serverless é uma etapa inicial. Um servidor Linux persistente exigiria uma VPS/host Linux separado e não está provisionado neste repositório.
