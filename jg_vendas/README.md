# JG Vendas

App Android (Kotlin puro, sem bibliotecas) com o resumo das vendas em tempo real e aviso sonoro a cada venda aprovada.

- **Contas:** 4 do Mercado Livre e 2 lojas wBuy.
- **Tela única:** total do período (hoje, ontem, 7, 15 e 30 dias), comparação com o período anterior, vendas por hora ou por dia, por conta e últimas vendas.
- **Aviso:** o serviço mantém um pedido aberto com o servidor, que só responde quando entra venda nova. Toca `res/raw/venda.mp3`.
- **Atualização:** o app procura nas Releases a tag `jg-vendas-N` mais alta e instala (sem toque no Android 12 ou mais novo, quando o sistema permite).

## Pastas

- `app/` — o app.
- `supabase/functions/vendas/` — função que consulta as lojas (só leitura), guarda os pedidos e devolve o resumo. As tabelas ficam fechadas; só a função acessa.

Nenhuma chave fica neste repositório: o app pede um código de acesso na primeira vez, e os acessos das lojas são entregues à função por um programa que roda no computador do dono.

## Publicar

Push no branch `jg-vendas` → GitHub Actions gera o APK assinado e cria a release `jg-vendas-N`.
