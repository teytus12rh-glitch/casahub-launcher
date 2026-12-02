# CasaHub Central (Launcher de Parede para Tablet Lenovo)

Desenvolvido por **Leandro Corrêa** (`@teytus12`)

## O que este APK faz
- **Modo Launcher (Horizontal/Paisagem):** Mantém a tela ligada na parede em modo painel.
- **Relógio gigante + Clima em tempo real:** Previsão gratuita via Open-Meteo (padrão Ourinhos/SP, editável na engrenagem).
- **Sensor de Portão por Voz (eWeLink):** Lê as notificações do eWeLink e fala em português *"Atenção, o portão foi aberto"* / *"O portão foi fechado"*, além de exibir um alerta visual na tela.
- **Timers de Cozinha:** Botões rápidos (+5m, +10m, +15m, +30m) com aviso sonoro e por voz ao zerar.
- **Gemini Live + Ok Google:** Botão direto para o Gemini Live e compatibilidade total com o **"Ok Google"** nativo usando sua assinatura atual.
- **Atalhos rápidos:** Google Home, Câmeras, YouTube Music / Spotify e eWeLink.

## Como gerar o APK pelo GitHub Actions
1. Crie um repositório novo no GitHub e envie todos os arquivos desta pasta.
2. Abra a aba **Actions** no GitHub e execute o workflow **Build CasaHub Launcher APK** (ou ele rodará automaticamente no push).
3. Ao concluir, baixe o artefato **CasaHubLauncher-Debug-APK** e instale o `app-debug.apk` no tablet Lenovo.

## Permissões no tablet após instalar
1. Toque no botão amarelo **Ativar Leitura do eWeLink** no topo da tela e dê acesso às notificações para o **CasaHub Aviso de Portão**.
2. Nas configurações do painel (ícone de engrenagem), toque em **Definir como Launcher Padrão do Tablet** para que ele fique fixo como tela inicial.
