/* Dados de exemplo só para ver a interface no navegador do PC (o app de verdade não usa este arquivo). */
(function () {
  const agora = Math.floor(Date.now() / 1000);
  const IMG = 'data:image/svg+xml,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><rect width="100" height="100" fill="#F4F2EE"/><rect x="38" y="14" width="24" height="14" rx="3" fill="#C9A66B"/><rect x="26" y="28" width="48" height="58" rx="10" fill="#E8C89A"/><rect x="34" y="48" width="32" height="16" rx="3" fill="#fff" opacity=".7"/></svg>');
  const nomes = ['Mariana Duarte', 'Carlos Henrique Lima', 'beatriz souza', 'Rafael Moreira', 'Fernanda Alves', 'Lucas Teixeira', 'Patrícia Gomes', 'João Pedro Ramos', 'Aline Costa', 'Thiago Nunes'];
  const cidades = [['São Paulo', 'SP'], ['Belo Horizonte', 'MG'], ['Rio de Janeiro', 'RJ'], ['Curitiba', 'PR'], ['Porto Alegre', 'RS'], ['Salvador', 'BA'], ['Goiânia', 'GO']];
  const prods = ['Kérastase Elixir Ultime L’Huile Originale 100ml', 'Creed Aventus Eau de Parfum 100ml', 'Wella Oil Reflections Óleo 100ml', 'Parfums de Marly Layton EDP 125ml', 'La Roche-Posay Anthelios XL FPS 70', 'Lattafa Khamrah EDP 100ml'];
  const sts = ['processing', 'processing', 'completed', 'completed', 'completed', 'cancelled', 'pending', 'failed', 'processing', 'completed'];
  const pedidos = Array.from({ length: 34 }, (_, i) => {
    const c = cidades[i % cidades.length];
    return { id: 21200 - i, numero: String(21200 - i), status: sts[i % sts.length], status_nome: '', total: Math.round((120 + ((i * 137) % 1300)) * 100) / 100, cliente: nomes[i % nomes.length], cidade: c[0], uf: c[1], data: agora - i * 5200 - 600, pagto: i % 3 ? 'InfinitePay - Cartão' : 'InfinitePay - Pix', pix: !(i % 3), itens: 1 + (i % 3), thumb: IMG };
  });
  const serie = (n, rot) => Array.from({ length: n }, (_, i) => ({ rotulo: rot(i), r: Math.max(0, Math.round(800 + 900 * Math.sin(i / 1.7) + ((i * 331) % 700))), n: 1 + (i % 4) }));
  const d = new Date();
  const painel = (p) => {
    const n = { hoje: new Date().getHours() + 1, 7: 7, 15: 15, 30: 30, tudo: 9 }[p];
    const s = serie(n, (i) => (p === 'hoje' ? String(i).padStart(2, '0') + 'h' : p === 'tudo' ? ['abr/26', 'mai/26', 'jun/26', 'jul/26', 'ago/26', 'set/26', 'out/26', 'nov/26', 'dez/26'][i] : (() => { const x = new Date(d); x.setDate(d.getDate() - (n - 1 - i)); return String(x.getDate()).padStart(2, '0') + '/' + String(x.getMonth() + 1).padStart(2, '0'); })()));
    const receita = s.reduce((a, b) => a + b.r, 0);
    const ped = s.reduce((a, b) => a + b.n, 0);
    return {
      periodo: p, receita, pedidos: ped, ticket: receita / ped, itens: ped + 6, tentativas: ped + 31, perdidos: 22, valor_perdido: 7340.5, pendentes: 3, aprovacao: 61,
      anterior: p === 'tudo' ? null : { receita: receita * 0.82, pedidos: ped - 3 }, a_enviar: 4, serie: s,
      pix: { pix: receita * 0.42, cartao: receita * 0.58 }, clientes: { novos: ped - 2, recorrentes: 2 },
      top_produtos: prods.slice(0, 5).map((x, i) => ({ id: 500 + i, nome: x, qtd: 9 - i, receita: 5200 - i * 850, img: IMG })),
      top_estados: [['SP', 6120], ['MG', 3180], ['RJ', 2270], ['RS', 1310], ['SC', 990], ['BA', 450]].map(([uf, r]) => ({ uf, receita: r })),
      ultimas: pedidos.filter((x) => x.status === 'processing' || x.status === 'completed').slice(0, 6),
      alertas: [{ nivel: 'medio', titulo: '2 pedidos pagos há mais de 2 dias sem envio', texto: 'Separe e marque como concluído quando postar.', acao: 'pedidos:processing' }],
    };
  };
  const cont = pedidos.reduce((a, p) => { a[p.status] = (a[p.status] || 0) + 1; return a; }, { todos: pedidos.length });
  const produtos = Array.from({ length: 30 }, (_, i) => ({ id: 500 + i, nome: prods[i % prods.length], img: IMG, preco: 399 + i * 10, promo: i % 4 === 0 ? 349 + i * 10 : null, atual: i % 4 === 0 ? 349 + i * 10 : 399 + i * 10, tipo: i % 7 === 3 ? 'variable' : 'simple', status: i % 9 === 8 ? 'draft' : 'publish', estoque: i % 5 === 2 ? 0 : 1 + (i % 6), tem: i % 5 !== 2, vendas: 30 - i, sku: 'LIZ-' + (1000 + i) }));
  const clientes = nomes.map((n, i) => ({ chave: 'c' + i + '@exemplo.com', nome: n, email: 'c' + i + '@exemplo.com', telefone: '(11) 9' + (8000 + i) + '-12' + i + i, cidade: cidades[i % 7][0], uf: cidades[i % 7][1], pagos: i % 4 === 3 ? 0 : 1 + (i % 3), gasto: i % 4 === 3 ? 0 : 300 + i * 211, tentativas: 1 + (i % 3), ultimo: agora - i * 40000, primeiro: agora - i * 400000 }));

  function responder(id, status, obj) { setTimeout(() => window.__res(id, status, JSON.stringify(obj)), 250 + Math.random() * 300); }
  window.__mock = function (id, metodo, caminho, corpo) {
    if (metodo === 'PAREAR') return responder(id, 200, { token: 'x' });
    const [rota, qs] = caminho.split('?');
    const q = Object.fromEntries(new URLSearchParams(qs || ''));
    if (rota === 'painel') return responder(id, 200, painel(q.p || 'hoje'));
    if (rota === 'pedidos') {
      let l = pedidos.filter((p) => !q.status || q.status === 'todos' || p.status === q.status);
      if (q.busca) l = l.filter((p) => (p.cliente + p.numero + p.cidade).toLowerCase().includes(q.busca.toLowerCase()));
      return responder(id, 200, { contagens: cont, total: l.length, pagina: 1, mais: false, pedidos: l });
    }
    let m;
    if ((m = rota.match(/^pedido\/(\d+)$/))) {
      const p = pedidos.find((x) => x.id == m[1]) || pedidos[0];
      return responder(id, 200, Object.assign({}, p, {
        criado: p.data, pago: p.status === 'processing' || p.status === 'completed' ? p.data + 60 : 0, concluido: 0, parcelas: p.pix ? 'Pix' : '3x', transacao: 'a1b2c3d4e5', cupons: ['liz10'], subtotal: p.total + 20, desconto: 35.9, frete: 15.9, frete_nome: 'J&T Express', origem: 'google',
        obs: '', cliente: { nome: p.cliente, email: 'cliente@exemplo.com', telefone: '(11) 98888-7777', cpf: '000.000.000-00' },
        endereco: { rua: 'Rua das Flores', numero: '120', comp: 'Apto 31', bairro: 'Centro', cidade: p.cidade, uf: p.uf, cep: '01000-000' },
        itens: [{ nome: prods[0], qtd: 1, unit: p.total - 30, total: p.total - 30, img: IMG, sku: 'LIZ-1000', produto: 500, meta: '' }, { nome: prods[2], qtd: 2, unit: 25, total: 50, img: IMG, sku: 'LIZ-1002', produto: 502, meta: 'Tamanho: 100ml' }],
        notas: [{ data: p.data + 60, texto: 'InfinitePay: pagamento aprovado (Pix).', cliente: false }, { data: p.data, texto: 'Pedido criado pelo site.', cliente: false }],
      }));
    }
    if (rota === 'produtos') {
      let l = produtos.filter((p) => (q.filtro === 'inativos' ? p.status !== 'publish' : q.filtro === 'sem_estoque' ? !p.tem : q.filtro === 'todos' || q.filtro === 'mais_vendidos' ? true : p.status === 'publish'));
      if (q.busca) l = l.filter((p) => p.nome.toLowerCase().includes(q.busca.toLowerCase()));
      return responder(id, 200, { contagens: { ativos: 5592, inativos: 3, sem_estoque: 6, total: 5595 }, total: l.length, pagina: 1, mais: false, itens: l });
    }
    if ((m = rota.match(/^produto\/(\d+)$/))) {
      const p = produtos.find((x) => x.id == m[1]) || produtos[0];
      const out = Object.assign({}, p, corpo && corpo.preco ? { preco: +corpo.preco } : {}, corpo && 'ativo' in corpo ? { status: corpo.ativo ? 'publish' : 'draft' } : {}, {
        gtin: '3474636610235', link: 'https://lizcosmeticos.com/', admin: 'https://lizcosmeticos.com/wp-admin/', imgs: [IMG, IMG], gerido: true, cats: ['Cabelo', 'Kérastase'], peso: '0.3',
        desc: 'Óleo capilar multiuso que nutre, dá brilho e protege contra o calor.\n\nModo de uso: aplique de 2 a 3 gotas nos fios úmidos ou secos.',
        variacoes: p.tipo === 'variable' ? [{ id: 9001, nome: '50ml', sku: 'X-50', preco: 289, promo: null, estoque: 3, tem: true }, { id: 9002, nome: '100ml', sku: 'X-100', preco: 459, promo: 419, estoque: 0, tem: false }] : [],
      });
      return responder(id, 200, out);
    }
    if (rota === 'clientes') {
      let l = clientes.filter((c) => (q.filtro === 'compraram' ? c.pagos : q.filtro === 'nao_finalizaram' ? !c.pagos : q.filtro === 'voltaram' ? c.pagos > 1 : true));
      if (q.ordem === 'gasto') l = l.slice().sort((a, b) => b.gasto - a.gasto);
      return responder(id, 200, { contagens: { todos: 94, compraram: 41, nao_finalizaram: 53, voltaram: 3 }, total: l.length, pagina: 1, mais: false, itens: l });
    }
    if (rota === 'cliente') {
      const c = clientes.find((x) => x.chave === q.chave) || clientes[0];
      return responder(id, 200, Object.assign({}, c, { cpf: '000.000.000-00', endereco: 'Rua das Flores, 120 - Centro · ' + c.cidade + '/' + c.uf + ' · CEP 01000-000', ticket: c.pagos ? c.gasto / c.pagos : 0, pedidos: pedidos.slice(0, 3) }));
    }
    if (rota === 'cupons') return responder(id, 200, { total: 3, itens: [{ id: 1, codigo: 'LIZ10', tipo: 'percent', valor: 10, usos: 12, limite: 0, expira: 0, vencido: false, frete: false, minimo: 0 }, { id: 2, codigo: 'FRETEZERO', tipo: 'fixed_cart', valor: 25, usos: 3, limite: 50, expira: agora + 86400 * 5, vencido: false, frete: true, minimo: 300 }, { id: 3, codigo: 'BLACK15', tipo: 'percent', valor: 15, usos: 40, limite: 0, expira: agora - 86400 * 9, vencido: true, frete: false, minimo: 0 }] });
    if (rota === 'cupom' || /excluir$/.test(rota)) return responder(id, 200, { codigo: String((corpo && corpo.codigo) || '').toUpperCase(), ok: true });
    if (rota === 'recuperar') return responder(id, 200, { dias: +q.dias, total: 4, valor: 1830.4, itens: clientes.slice(3, 7).map((c, i) => ({ origem: i % 2 ? 'carrinho' : 'pedido', id: i, numero: i % 2 ? '' : String(21170 + i), status: i % 2 ? 'Carrinho abandonado' : 'Cancelado', nome: c.nome, email: c.email, telefone: c.telefone, valor: 300 + i * 220, quando: agora - i * 30000, itens: prods.slice(i, i + 2).join(', '), link: 'https://lizcosmeticos.com/' })) });
    if (rota === 'recuperar/cupom') return responder(id, 200, { codigo: 'VOLTA7KQ2M', pct: 10, expira: agora + 172800 });
    if (rota === 'saude') return responder(id, 200, { itens: [{ nome: 'Formas de pagamento ativas', ok: true, texto: 'InfinitePay (Pix e cartão)' }, { nome: 'Pagamentos aprovados (24 h)', ok: true, texto: '3 de 5 pedidos aprovados' }, { nome: 'E-mails da loja', ok: false, texto: 'Falhando: cliente não recebe confirmação nem cupom de recuperação' }, { nome: 'Recuperação de carrinho', ok: true, texto: 'E-mails automáticos com cupom de 10% (1 h e 24 h)' }, { nome: 'Pedidos pagos esperando envio', ok: true, texto: '4 pedidos' }], alertas: [] });
    if (/status$|nota$/.test(rota)) return responder(id, 200, { ok: true });
    responder(id, 404, { message: 'rota de exemplo não existe' });
  };
})();
