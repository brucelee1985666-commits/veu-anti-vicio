# Véu — Filtro Anti-Vício (Android)

App Android leve e focado em **manter as cores originais dos apps** e **só o conteúdo de quem você acompanha**, tampando áreas viciantes (Status/Stories, Reels/Shorts/TikTok, Feed sugerido/Explorar e Em alta/Autoplay) com um véu discreto.

## O que o app faz
1. **Lê seu uso real no aparelho** (`UsageStatsManager`) para mostrar onde você mais passa tempo — tudo fica apenas localmente no celular, sem servidor.
2. **Mantém as cores originais dos apps** — nenhum modo cinza ou filtro de cor forçado.
3. **Filtra áreas viciantes** em Instagram, YouTube, TikTok, Kwai, X e Facebook usando `AccessibilityService` + sobreposição suave (`SYSTEM_ALERT_WINDOW`).
4. **Pergunta inteligente baseada no nível de clique**:
   - Cliques 1–2: aviso ocasional (libera por 3 min se quiser).
   - Cliques 3–4: lembra das tentativas repetidas (libera por 2 min).
   - Cliques 5+: **pausa de respiração de 5 segundos** antes de permitir abrir.

## Como instalar no Android
1. Baixe o APK direto no celular: **[veu-anti-vicio-v1.0.apk](https://github.com/brucelee1985666-commits/veu-anti-vicio/raw/main/releases/veu-anti-vicio-v1.0.apk)**
2. Abra o arquivo baixado no celular e permita **Instalar apps desconhecidos** se o Android pedir.
3. Abra o **Véu** e ative as 3 permissões guiadas na tela inicial:
   - **Acesso ao uso do aparelho**
   - **Sobreposição na tela**
   - **Filtro automático (Acessibilidade)**

> **Dica para Android 13, 14 e 15:** se a opção *Acessibilidade* aparecer bloqueada como "Configuração restrita", abra **Configurações → Apps → Véu → menu ⋮ (canto superior direito) → Permitir configurações restritas**, e depois volte para ativar o serviço.

## Aviso sobre compatibilidade
Apps como Instagram, YouTube e TikTok mudam seus IDs internos periodicamente. O Véu combina busca por ID e texto em português/inglês para cobrir o máximo de versões sem alterar suas contas nem enviar dados para fora do aparelho.

## Compilar do código-fonte
Requisitos: Java 11+ e Android SDK (`android-35` + `build-tools 35.0.0`).
```bash
chmod +x build.sh
./build.sh
```
O APK assinado será gerado em `build/veu-anti-vicio-v1.0.apk`.
