# JG Central — tela inicial para central multimídia

Launcher Android próprio para a central do carro, com 7 interfaces gratuitas. Kotlin puro, sem bibliotecas, APK de ~700 KB, Android 6 a 14.

## Interfaces

## Novos (mapa ao vivo, clima, foto e logo)

| Executivo | Panorama |
|---|---|
| ![](app/src/test/snapshots/images/com.jgcompany.central_TelasOnzeTest_executivo_executivo_uso_2000x1200.png) | ![](app/src/test/snapshots/images/com.jgcompany.central_TelasOnzeTest_panorama_panorama_uso_2000x1200.png) |
| **Widgets** | **Foto** |
| ![](app/src/test/snapshots/images/com.jgcompany.central_TelasOnzeTest_widgets_widgets_uso_2000x1200.png) | ![](app/src/test/snapshots/images/com.jgcompany.central_TelasOnzeTest_foto_foto_uso_2000x1200.png) |

Mapa: OpenStreetMap (grátis, sem chave), segue o GPS e gira com o carro; ruas já vistas ficam guardadas para usar sem internet.
Clima: Open-Meteo (grátis). Foto de fundo e logo do carro: Ajustes › Personalizar.

| Cockpit | Neon | Minimal |
|---|---|---|
| ![](app/src/test/snapshots/images/com.jgcompany.central_TelasTest_cockpit_cockpit_uso_1024x600.png) | ![](app/src/test/snapshots/images/com.jgcompany.central_TelasTest_neon_neon_uso_1024x600.png) | ![](app/src/test/snapshots/images/com.jgcompany.central_TelasTest_minimal_minimal_uso_1024x600.png) |

| Luxo | Cartões | HUD | Dia |
|---|---|---|---|
| ![](app/src/test/snapshots/images/com.jgcompany.central_TelasTest_luxo_luxo_uso_1024x600.png) | ![](app/src/test/snapshots/images/com.jgcompany.central_TelasTest_cards_cards_uso_1024x600.png) | ![](app/src/test/snapshots/images/com.jgcompany.central_TelasTest_hud_hud_uso_1024x600.png) | ![](app/src/test/snapshots/images/com.jgcompany.central_TelasTest_dia_dia_uso_1024x600.png) |

## O que tem
- Velocímetro e rumo pelo GPS da central (pede a permissão de localização no primeiro toque).
- Cartão de música: nome, artista, capa e barra de progresso de qualquer player (Spotify, YouTube Music, rádio da central…). Precisa liberar "acesso às notificações" uma vez; sem isso os botões tocar/pular continuam funcionando.
- Atalhos Navegação, Música, Telefone, Vídeo e Rádio: acha sozinho Waze/Maps, Spotify, o Bluetooth da central etc. **Toque longo** num atalho troca o app.
- Barra com até 7 apps fixos; gaveta com todos os apps e busca (toque longo num app = fixar na barra / usar num atalho).
- Ajustes: relógio 24 h, tela cheia, velocidade máxima do mostrador, permissões, "usar como tela inicial".
- Se ajusta a qualquer resolução (1024x600, 1280x720, 1920x720…).

## Instalar na central
1. No navegador da central, abra a página de Releases do repositório e baixe o `jg-central-N.apk` mais recente.
2. Abra o arquivo; se pedir, permita "instalar apps desconhecidos" para o navegador.
3. Aperte o botão Home e escolha **JG Central** → "Sempre". (Ou em Ajustes do app → "Usar como tela inicial".)

## Gerar o APK
- Push no branch `central-carro` → Actions "JG Central (carro) — gerar APK" → release `jg-central-N` (pré-versão, assinada com a mesma chave dos outros apps).
- No PC: JDK 17 + SDK em `D:\android-tools`. Por causa do "ç" no nome do usuário do Windows, a pasta temporária precisa apontar para `D:\android-tools\tmp` (já configurado em `D:\android-tools\gradle-home\gradle.properties`; exporte `TMP`/`TEMP` também).
- Fotos das telas sem emulador: `gradle :app:recordPaparazziDebug` (gera os PNG em `app/src/test/snapshots`).
