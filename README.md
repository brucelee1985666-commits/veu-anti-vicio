# Véu 2.1 — Filtro Anti-Vício (Android)

App Android rápido e **sem abstinência**: cobre áreas viciantes com **superfície 100% opaca** (zero transparência, zero vazamento visual) e fecha/volta instantaneamente seções como Reels, Shorts, Explorar e *Para Você* — **adaptado para os apps que você escolher**.

## Download direto no celular (Android 8.0+)
- **[Baixar veu-anti-vicio-v2.1.apk](https://raw.githubusercontent.com/brucelee1985666-commits/veu-anti-vicio/main/releases/veu-anti-vicio-v2.1.apk)**

## O que melhorou na v2.0
- **100% opaco (`PixelFormat.OPAQUE`) e sem texto por padrão:** nada vaza por trás do véu, eliminando o efeito de abstinência/tentação.
- **Muito mais rápido:** `notificationTimeout="0"`, varredura BFS de passagem única (sem consultas lentas repetidas) e interceptação imediata no clique da aba (`Reels`, `Shorts`, `Explorar`, `Para Você`) **antes** da tela aparecer.
- **Adaptado por app:** escolha exatamente quais apps instalados quer filtrar e defina a ação individual de cada um:
  1. **Bloquear e voltar** *(padrão)* — cobre sólido + executa Voltar na hora.
  2. **Cobrir 100% opaco** — tampa a área de ponta a ponta sem vazar nada.
  3. **Fechar o app imediatamente** — volta direto para a tela inicial.
- **Abertura ocasional desligada por padrão** (quando ativada, exige segurar 1s no véu para abrir a pausa adaptativa por nível de clique).
- **Mesma assinatura da v1.0:** instala direto por cima como atualização.

## Como instalar
1. Baixe `veu-anti-vicio-v2.0.apk` pelo link acima e abra no celular.
2. Permita instalar apps desconhecidos se o Android pedir.
3. No app, ative **Acesso ao uso**, **Sobreposição sólida** e **Acessibilidade em tempo real**.
   - **Android 13/14/15:** se Acessibilidade aparecer bloqueada, abra **Configurações → Apps → Véu → menu ⋮ → Permitir configurações restritas**.
4. Toque em **`+ Escolher ou adicionar apps`** e ajuste cada app como preferir.

## Compilar do código-fonte
```bash
chmod +x build.sh
./build.sh
```
