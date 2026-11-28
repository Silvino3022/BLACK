# BLACK — Android nativo

Projeto inicial do assistente BLACK para Android, feito com Kotlin e uma interface local em WebView.

## Compilar
O GitHub Actions compila automaticamente um APK de depuração em cada push para `main`, ou manualmente pela aba **Actions**.

1. Abra **Actions**.
2. Escolha **Build BLACK APK**.
3. Toque em **Run workflow**.
4. Quando terminar, baixe o artefato **BLACK-debug-apk**.

## Estado atual
Esta é a primeira base instalável: painel local, chat demonstrativo e atalhos de módulos. A conexão com Gemini, voz contínua, automações nativas e OSINT ainda não estão implementadas.

Não coloque chaves de API no aplicativo. Uma futura integração de IA deve usar um backend seguro.
