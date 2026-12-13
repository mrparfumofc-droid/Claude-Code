# JG Vendas

App Android (Kotlin puro, sem bibliotecas) com o resumo das vendas em tempo real e aviso sonoro a cada venda aprovada.

- **Contas:** 4 do Mercado Livre e 2 lojas wBuy.
- **Tela única:** faturamento do período (hoje, ontem, 7, 15 e 30 dias) com comparação, última venda, ritmo por hora ou por dia, contas que estão vendendo e os 5 produtos mais vendidos.
- **Ajustes:** teste do som e conferência do que faz o aviso falhar em silêncio (avisos desligados, bateria restringindo o app).
- **Aviso:** o serviço mantém um pedido aberto com o servidor, que só responde quando entra venda nova. Toca `res/raw/venda.mp3`.
- **Atualização:** o app testa o endereço do próximo build (`releases/download/jg-vendas-N/jg-vendas-N.apk`). O botão "Atualizar" baixa o APK e abre o instalador do Android; em segundo plano, no Android 12 ou mais novo, o app ainda tenta instalar sozinho.

## Pastas

- `app/src/main/java/.../PainelView.kt` e `AjustesView.kt` — o desenho das telas (só recebem dados).
- `app/src/main/java/.../Graficos.kt` — peças desenhadas à mão: cartão principal, gráfico, barra e ponto "ao vivo".
- `app/src/main/java/.../Tema.kt` — medidas, cores e letras (fonte Outfit, licença em `licencas/`).
- `app/src/test/.../TelasTest.kt` — fotos das telas no PC com o código real (`gradle :app:recordPaparazziDebug`).
- `supabase/functions/vendas/` — função que consulta as lojas (só leitura), guarda os pedidos e devolve o resumo. As tabelas ficam fechadas; só a função acessa.

Nenhuma chave fica neste repositório: o app pede um código de acesso na primeira vez, e os acessos das lojas são entregues à função por um programa que roda no computador do dono.

## Publicar

Push no branch `jg-vendas` → GitHub Actions gera o APK assinado e cria a release `jg-vendas-N`.
