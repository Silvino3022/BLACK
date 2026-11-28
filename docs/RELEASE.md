# BLACK — publicação e versão assinada

## 1. Publicar o backend Gemini
1. Entre no painel Cloudflare e abra **Workers & Pages**.
2. Crie um Worker (ou abra o Worker reservado ao BLACK) e publique o conteúdo de `backend/worker.js`.
3. Em **Settings → Variables and Secrets**, crie os secrets `GEMINI_API_KEY` (chave do Google AI Studio) e `BLACK_ACCESS_TOKEN` (token aleatório longo, exclusivo).
4. Não coloque esses valores no GitHub, no APK, em capturas de tela ou neste chat.
5. Copie a URL HTTPS do Worker. No BLACK, abra CHAT, configure a URL e o mesmo token e use **TESTAR IA**.

## 2. Rate limiting
No Worker, adicione um binding do tipo **Rate Limiting** com o nome exato `BLACK_RATE_LIMITER`. Crie uma regra por IP apropriada ao tráfego esperado e ao plano Cloudflare. Publique novamente. O código já consulta esse binding e responde HTTP 429 quando o limite é excedido. Sem o binding, o Worker continua funcionando sem essa proteção adicional. Também configure limites de gastos/uso no Google AI Studio.

## 3. Criar a chave de assinatura Android
Faça isso em um computador confiável com Java/keytool. Guarde uma cópia segura do arquivo keystore e das senhas: perder a chave pode impedir atualizações compatíveis do mesmo app.
```bash
keytool -genkeypair -v -keystore black-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias black
base64 -w 0 black-release.jks
```
Copie a saída Base64 localmente. Não a publique nem a envie no chat.

## 4. Configurar GitHub Actions Secrets
No repositório GitHub, abra **Settings → Secrets and variables → Actions → New repository secret** e cadastre:
- `ANDROID_KEYSTORE_BASE64`: saída Base64 do arquivo `black-release.jks`.
- `ANDROID_KEYSTORE_PASSWORD`: senha do keystore.
- `ANDROID_KEY_ALIAS`: `black` (ou o alias escolhido).
- `ANDROID_KEY_PASSWORD`: senha da chave.

O workflow `.github/workflows/build-apk.yml` sempre gera o APK de depuração. Quando os quatro secrets existem, também gera e publica o artefato `BLACK-release-signed-apk`. Execute-o em **Actions → Build BLACK APK → Run workflow**. Baixe o artefato de release assinado, não o debug.

## 5. Teste físico obrigatório no POCO X8 Pro
Instale o APK assinado no aparelho e valide manualmente:
- abrir/fechar, reiniciar e atualizar a instalação;
- chat Gemini com pergunta simples, erro de token e backend indisponível;
- voz: conceder microfone somente quando solicitado, falar em português e confirmar transcrição;
- notificações: conceder permissão no Android e validar um lembrete;
- Termux: abrir quando instalado e apresentar alternativa clara quando ausente;
- conferir bateria/armazenamento e comportamento sem conexão;
- verificar que localização, câmera, contatos e SMS continuam sem permissões no manifesto.

Este repositório não consegue executar testes físicos no seu aparelho. Registre modelo/versão Android, resultados e erros sem compartilhar tokens ou dados pessoais.

## Estado de conclusão
A geração de APK assinado depende dos quatro secrets do GitHub. A publicação do Worker depende dos dois secrets do Cloudflare. A validação final depende do teste físico. Não marque o BLACK como pronto para distribuição até que as três etapas tenham sido concluídas.
