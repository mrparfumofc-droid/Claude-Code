/* Liz Vendas 2 — interface do app (roda dentro do WebView; conversa com o Android pela ponte LizNative). */
(function () {
  'use strict';

  const N = window.LizNative || null;
  const $ = (s, el) => (el || document).querySelector(s);
  const $$ = (s, el) => Array.from((el || document).querySelectorAll(s));
  const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const guardado = (k, v) => { try { if (v === undefined) return JSON.parse(localStorage.getItem('liz_' + k)); localStorage.setItem('liz_' + k, JSON.stringify(v)); } catch (e) { return null; } };

  /* ───────── Ponte com o Android ───────── */
  let seq = 0;
  const pendentes = {};
  window.__res = function (id, status, corpo) {
    const p = pendentes[id];
    if (!p) return;
    delete pendentes[id];
    let j = null;
    try { j = corpo ? JSON.parse(corpo) : null; } catch (e) { j = null; }
    if (status >= 200 && status < 300) p.ok(j);
    else p.erro({ status: status, msg: (j && j.message) || (status === 0 ? 'Sem internet. Tente de novo.' : 'Erro ' + status) });
  };
  function chamar(metodo, caminho, corpo) {
    return new Promise((ok, erro) => {
      const id = ++seq;
      pendentes[id] = { ok, erro };
      if (N) N.req(id, metodo, caminho, corpo ? JSON.stringify(corpo) : '');
      else window.__mock(id, metodo, caminho, corpo);
    });
  }
  const api = {
    get: (c) => chamar('GET', c),
    post: (c, b) => chamar('POST', c, b || {}),
  };
  function falhou(e) {
    if (e && e.status === 401) { sair(true); return; }
    aviso((e && e.msg) || 'Algo deu errado', true);
  }
  const nativo = {
    abrir: (u) => (N ? N.abrir(u) : window.open(u, '_blank')),
    copiar: (t, msg) => { if (N) N.copiar(t); else if (navigator.clipboard) navigator.clipboard.writeText(t); aviso(msg || 'Copiado'); },
    versao: () => (N ? N.versao() : 'prévia'),
  };

  /* ───────── Formatação ───────── */
  const brl = (v) => (Number(v) || 0).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
  const brlNum = (v) => (Number(v) || 0).toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  const curto = (v) => {
    v = Number(v) || 0;
    if (v >= 1e6) return 'R$ ' + (v / 1e6).toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + ' mi';
    if (v >= 1e4) return 'R$ ' + (v / 1e3).toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + ' mil';
    return 'R$ ' + v.toLocaleString('pt-BR', { maximumFractionDigits: 0 });
  };
  const inteiro = (v) => (Number(v) || 0).toLocaleString('pt-BR');
  const pad = (n) => String(n).padStart(2, '0');
  function quando(ts) {
    if (!ts) return '';
    const d = new Date(ts * 1000), agora = new Date();
    const s = (agora - d) / 1000;
    if (s < 60) return 'agora';
    if (s < 3600) return 'há ' + Math.floor(s / 60) + ' min';
    const h = pad(d.getHours()) + ':' + pad(d.getMinutes());
    const ontem = new Date(agora); ontem.setDate(agora.getDate() - 1);
    if (d.toDateString() === agora.toDateString()) return 'hoje ' + h;
    if (d.toDateString() === ontem.toDateString()) return 'ontem ' + h;
    return pad(d.getDate()) + '/' + pad(d.getMonth() + 1) + (d.getFullYear() !== agora.getFullYear() ? '/' + String(d.getFullYear()).slice(2) : '') + ' ' + h;
  }
  const dataCurta = (ts) => { if (!ts) return '—'; const d = new Date(ts * 1000); return pad(d.getDate()) + '/' + pad(d.getMonth() + 1) + '/' + d.getFullYear(); };
  const plural = (n, um, varios) => inteiro(n) + ' ' + (Number(n) === 1 ? um : varios);
  const primeiroNome = (n) => String(n || '').trim().split(/\s+/)[0] || '';
  const capitalizar = (n) => String(n || '').toLowerCase().replace(/(^|\s)\S/g, (c) => c.toUpperCase());
  const ehPix = (t) => /pix/i.test(t || '');
  const tel = (t) => {
    let d = String(t || '').replace(/\D/g, '');
    if (!d) return '';
    if (d.length <= 11) d = '55' + d.replace(/^0+/, '');
    return d;
  };

  const STATUS = {
    processing: { n: 'Pago · a enviar', curto: 'A enviar', cor: '#C04E01', claro: '#FBE6D3', txt: 'Pagamento aprovado. Separe e envie.' },
    completed: { n: 'Concluído', curto: 'Concluído', cor: '#2D8A63', claro: '#DDF1E7', txt: 'Enviado / finalizado.' },
    pending: { n: 'Aguardando pagamento', curto: 'Aguardando', cor: '#A8741A', claro: '#F8ECD2', txt: 'Cliente ainda não pagou.' },
    'on-hold': { n: 'Em espera', curto: 'Em espera', cor: '#A8741A', claro: '#F8ECD2', txt: 'Pedido parado para conferência.' },
    cancelled: { n: 'Cancelado', curto: 'Cancelado', cor: '#6B7779', claro: '#ECEAE5', txt: 'Pedido cancelado, estoque devolvido.' },
    failed: { n: 'Pagamento recusado', curto: 'Recusado', cor: '#9C2F55', claro: '#F7E1E8', txt: 'O pagamento não passou.' },
    refunded: { n: 'Reembolsado', curto: 'Reembolsado', cor: '#1F5F8B', claro: '#DFEBF4', txt: 'Valor devolvido ao cliente.' },
    'checkout-draft': { n: 'Rascunho', curto: 'Rascunho', cor: '#7D8A8B', claro: '#ECEAE5', txt: '' },
  };
  const st = (s, nome) => STATUS[s] || { n: nome || s, curto: nome || s, cor: '#4A5759', claro: '#ECEAE5', txt: '' };
  const selo = (s, nome) => { const x = st(s, nome); return `<span class="selo" style="--cor-s:${x.cor};--fundo-s:${x.claro}">${esc(x.curto)}</span>`; };
  const CORES_AV = [['#FBE6D3', '#A94401'], ['#DDF1E7', '#1E6B4B'], ['#DFEBF4', '#1F5F8B'], ['#F7E1E8', '#9C2F55'], ['#F8ECD2', '#8A5C0E'], ['#DCEBE8', '#12403C']];
  const corAv = (s) => { let h = 0; for (const c of String(s)) h = (h * 31 + c.charCodeAt(0)) >>> 0; return CORES_AV[h % CORES_AV.length]; };
  const iniciais = (n) => { const p = String(n || '?').trim().split(/\s+/); return ((p[0] || '?')[0] + (p.length > 1 ? p[p.length - 1][0] : '')).toUpperCase(); };

  const IC = {
    seta: '<svg viewBox="0 0 24 24"><path d="M7 17 17 7M9 7h8v8"/></svg>',
    voltar: '<svg viewBox="0 0 24 24"><path d="M15 5l-7 7 7 7"/></svg>',
    atualizar: '<svg viewBox="0 0 24 24"><path d="M20 11a8 8 0 1 0-2.3 5.7M20 4v7h-7"/></svg>',
    busca: '<svg viewBox="0 0 24 24"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>',
    wpp: '<svg viewBox="0 0 24 24"><path d="M4 20l1.3-4A8 8 0 1 1 8.2 19z"/><path d="M9 8.8c0 3.3 2.7 6.2 6 6.2l1.2-1.6-2-1-1 .9c-1-.5-2-1.5-2.5-2.5l.9-1-1-2z"/></svg>',
    tel: '<svg viewBox="0 0 24 24"><path d="M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2"/></svg>',
    mail: '<svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="14" rx="3"/><path d="m4 7 8 6 8-6"/></svg>',
    copiar: '<svg viewBox="0 0 24 24"><rect x="8" y="8" width="12" height="12" rx="3"/><path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2"/></svg>',
    trocar: '<svg viewBox="0 0 24 24"><path d="M4 8h13l-3-3M20 16H7l3 3"/></svg>',
    sobe: '<svg viewBox="0 0 12 12"><path d="M6 2 11 8H1z"/></svg>',
    desce: '<svg viewBox="0 0 12 12"><path d="M6 10 1 4h10z"/></svg>',
    recuperar: '<svg viewBox="0 0 24 24"><path d="M4 12a8 8 0 1 0 3-6.2M4 4v5h5"/><path d="M12 8v4l3 2"/></svg>',
    cupom: '<svg viewBox="0 0 24 24"><path d="M3 9V6a1 1 0 0 1 1-1h16a1 1 0 0 1 1 1v3a3 3 0 0 0 0 6v3a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1v-3a3 3 0 0 0 0-6z"/><path d="M14 5v14" stroke-dasharray="2 2.5"/></svg>',
    saude: '<svg viewBox="0 0 24 24"><path d="M3 12h4l2-5 4 10 2-5h6"/></svg>',
    sino: '<svg viewBox="0 0 24 24"><path d="M6 16V11a6 6 0 1 1 12 0v5l2 2H4z"/><path d="M10 21h4"/></svg>',
    loja: '<svg viewBox="0 0 24 24"><path d="M4 9 5.5 4h13L20 9M4 9h16v11H4zM4 9a2.7 2.7 0 0 0 5.3 0 2.7 2.7 0 0 0 5.4 0 2.7 2.7 0 0 0 5.3 0M10 20v-5h4v5"/></svg>',
    baixar: '<svg viewBox="0 0 24 24"><path d="M12 4v11m0 0 4.5-4.5M12 15l-4.5-4.5M5 20h14"/></svg>',
    painel: '<svg viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="16" rx="3"/><path d="M3 9h18M8 13h3M8 16h6"/></svg>',
    sair: '<svg viewBox="0 0 24 24"><path d="M14 4h4a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-4M10 16l-4-4 4-4M6 12h10"/></svg>',
  };

  /* ───────── Aviso (toast) e folha ───────── */
  let tAviso;
  function aviso(txt, erro) {
    const a = $('#aviso');
    a.textContent = txt;
    a.className = 'on' + (erro ? ' erro' : '');
    clearTimeout(tAviso);
    tAviso = setTimeout(() => (a.className = ''), 2600);
  }
  function abrirFolha(html, montar) {
    const f = $('#folha');
    f.innerHTML = '<div class="alca"></div>' + html;
    $('#folha-fundo').classList.add('on');
    requestAnimationFrame(() => f.classList.add('on'));
    if (montar) montar(f);
  }
  function fecharFolha() {
    $('#folha').classList.remove('on');
    $('#folha-fundo').classList.remove('on');
  }
  window.__aviso = aviso;
  $('#folha-fundo').addEventListener('click', fecharFolha);
  const folhaAberta = () => $('#folha').classList.contains('on');
  function confirmar(titulo, texto, botao, perigo) {
    return new Promise((ok) => {
      abrirFolha(`<h3>${esc(titulo)}</h3><p class="sub">${esc(texto)}</p>
        <div style="display:grid;gap:8px"><button class="btn ${perigo ? 'lar' : 'pri'}" data-s>${esc(botao)}</button><button class="btn sec" data-n>Voltar</button></div>`,
      (f) => {
        $('[data-s]', f).onclick = () => { fecharFolha(); ok(true); };
        $('[data-n]', f).onclick = () => { fecharFolha(); ok(false); };
      });
    });
  }

  /* ───────── Páginas empilhadas ───────── */
  const pilha = [];
  function abrirPag(titulo, corpoHtml, montar, extraTopo) {
    const p = document.createElement('section');
    p.className = 'pag';
    p.innerHTML = `<div class="pag-topo"><button class="voltar" aria-label="Voltar">${IC.voltar}</button><h2>${esc(titulo)}</h2>${extraTopo || ''}</div><div class="pag-corpo">${corpoHtml}</div>`;
    $('#pilha').appendChild(p);
    pilha.push(p);
    $('.voltar', p).onclick = voltarPag;
    requestAnimationFrame(() => requestAnimationFrame(() => p.classList.add('on')));
    if (montar) montar(p);
    return p;
  }
  function voltarPag() {
    const p = pilha.pop();
    if (!p) return;
    p.classList.remove('on');
    setTimeout(() => p.remove(), 340);
    if (p._aoFechar) p._aoFechar();
  }
  window.__voltar = function () {
    if (folhaAberta()) { fecharFolha(); return true; }
    if (pilha.length) { voltarPag(); return true; }
    if ($('.entrada')) return false;
    if (S.aba !== 'home') { trocarAba('home'); return true; }
    return false;
  };

  /* ───────── Estado e abas ───────── */
  const S = {
    aba: 'home',
    periodo: guardado('periodo') || 'hoje',
    ped: { status: 'todos', busca: '', pagina: 1 },
    prod: { filtro: 'ativos', busca: '', pagina: 1 },
    cli: { filtro: 'todos', busca: '', ordem: 'recente', pagina: 1 },
    carregado: {},
  };
  const ABAS = ['home', 'pedidos', 'produtos', 'clientes', 'ferramentas'];
  const telas = $('#telas');
  ABAS.forEach((a) => {
    const d = document.createElement('div');
    d.className = 'tela' + (a === 'home' ? ' on' : '');
    d.id = 't-' + a;
    telas.appendChild(d);
    puxarParaAtualizar(d, () => carregarAba(a, true));
  });
  $$('#menu button').forEach((b) => (b.onclick = () => {
    if (S.aba === b.dataset.aba) { $('#t-' + S.aba).scrollTo({ top: 0, behavior: 'smooth' }); return; }
    trocarAba(b.dataset.aba);
  }));
  function trocarAba(a) {
    while (pilha.length) voltarPag();
    S.aba = a;
    $$('#menu button').forEach((b) => b.classList.toggle('on', b.dataset.aba === a));
    $$('.tela').forEach((t) => t.classList.toggle('on', t.id === 't-' + a));
    if (!S.carregado[a]) carregarAba(a);
  }
  function carregarAba(a, forcar) {
    S.carregado[a] = true;
    if (a === 'home') return home(forcar);
    if (a === 'pedidos') { S.ped.pagina = 1; return pedidos(); }
    if (a === 'produtos') { S.prod.pagina = 1; return produtos(); }
    if (a === 'clientes') { S.cli.pagina = 1; return clientes(); }
    if (a === 'ferramentas') return ferramentas();
  }

  function puxarParaAtualizar(el, acao) {
    let y0 = null, dy = 0, ind = null;
    el.addEventListener('touchstart', (e) => { if (el.scrollTop <= 0) { y0 = e.touches[0].clientY; dy = 0; } }, { passive: true });
    el.addEventListener('touchmove', (e) => {
      if (y0 == null) return;
      dy = e.touches[0].clientY - y0;
      if (dy > 0 && el.scrollTop <= 0) {
        if (!ind) { ind = document.createElement('div'); ind.className = 'puxar'; el.prepend(ind); }
        const h = Math.min(70, dy * 0.45);
        ind.style.height = h + 'px';
        ind.textContent = h >= 60 ? 'Solte para atualizar' : 'Puxe para atualizar';
      }
    }, { passive: true });
    el.addEventListener('touchend', () => {
      if (ind) {
        const disparar = parseFloat(ind.style.height) >= 60;
        ind.style.transition = 'height .2s'; ind.style.height = '0px';
        const i = ind; ind = null; setTimeout(() => i.remove(), 220);
        if (disparar) acao();
      }
      y0 = null;
    });
  }

  function debounce(fn, ms) { let t; return (...a) => { clearTimeout(t); t = setTimeout(() => fn(...a), ms); }; }
  const esqueleto = (n, h) => Array.from({ length: n }, () => `<div class="esq" style="height:${h}px"></div>`).join('');

  /* ═════════════════════ INÍCIO ═════════════════════ */
  const PERIODOS = [['hoje', 'Hoje'], ['7', '7 dias'], ['15', '15 dias'], ['30', '30 dias'], ['tudo', 'Tudo']];
  const ROTULO_P = { hoje: 'Vendido hoje', 7: 'Últimos 7 dias', 15: 'Últimos 15 dias', 30: 'Últimos 30 dias', tudo: 'Desde o início' };
  const ANTERIOR_P = { hoje: 'ontem até agora', 7: '7 dias antes', 15: '15 dias antes', 30: '30 dias antes' };
  let ultimoHome = 0;

  function saudacao() {
    const h = new Date().getHours();
    return h < 5 ? 'Boa madrugada' : h < 12 ? 'Bom dia' : h < 18 ? 'Boa tarde' : 'Boa noite';
  }

  function home(forcar) {
    const t = $('#t-home');
    if (!t.dataset.montado) {
      t.dataset.montado = 1;
      t.innerHTML = `
        <header class="topo"><div class="topo-linha">
          <div><div class="ola">${saudacao()} · <b>Liz Cosméticos</b></div><h1 class="titulo">Painel de vendas</h1></div>
          <button class="btn-redondo" id="h-atualizar" aria-label="Atualizar">${IC.atualizar}</button>
        </div><div style="margin-top:6px"><span class="ao-vivo" id="h-vivo">carregando…</span></div></header>
        <div class="periodos" id="h-periodos">${PERIODOS.map(([k, n]) => `<button data-p="${k}" class="${S.periodo === k ? 'on' : ''}">${n}</button>`).join('')}</div>
        <div id="h-corpo"></div>`;
      $('#h-atualizar').onclick = () => home(true);
      $$('#h-periodos button').forEach((b) => (b.onclick = () => {
        S.periodo = b.dataset.p; guardado('periodo', S.periodo);
        $$('#h-periodos button').forEach((x) => x.classList.toggle('on', x === b));
        home(true);
      }));
    }
    const corpo = $('#h-corpo');
    if (!corpo.innerHTML || forcar === 'limpo') corpo.innerHTML = `<div style="padding:12px 14px;display:grid;gap:10px">${esqueleto(1, 250)}${esqueleto(2, 108)}</div>`;
    $('#h-atualizar').classList.add('girando');
    const p = S.periodo;
    api.get('painel?p=' + p).then((d) => {
      if (p !== S.periodo) return;
      ultimoHome = Date.now();
      desenharHome(d);
      const v = $('#h-vivo'); v.className = 'ao-vivo'; v.textContent = 'ao vivo · atualizado ' + quando(Math.floor(Date.now() / 1000)).replace('agora', 'agora mesmo');
      const b = $('#badge-ped'); b.textContent = d.a_enviar; b.classList.toggle('on', d.a_enviar > 0);
    }).catch((e) => { falhou(e); const v = $('#h-vivo'); v.className = 'ao-vivo off'; v.textContent = 'sem conexão'; })
      .finally(() => $('#h-atualizar').classList.remove('girando'));
  }

  function desenharHome(d) {
    const p = d.periodo;
    let delta = '';
    if (d.anterior) {
      const a = d.anterior.receita;
      if (a > 0) {
        const pct = Math.round(((d.receita - a) / a) * 100);
        const sobe = pct >= 0;
        delta = `<span class="delta ${sobe ? 'sobe' : 'desce'}">${sobe ? IC.sobe : IC.desce}${Math.abs(pct)}%<span style="font-weight:600;opacity:.8">&nbsp;vs ${ANTERIOR_P[p]}</span></span>`;
      } else if (d.receita > 0) delta = '<span class="delta sobe">novo</span>';
    }
    const valorStr = brlNum(d.receita).split(',');
    const serie = d.serie || [];
    const meio = serie.length > 2 ? serie[Math.floor((serie.length - 1) / 2)].rotulo : '';
    const tot = (d.pix.pix + d.pix.cartao) || 0;
    const pctPix = tot ? Math.round((d.pix.pix / tot) * 100) : 0;
    const aprov = d.aprovacao;
    const maxP = Math.max(1, ...(d.top_produtos || []).map((x) => x.receita));
    const maxE = Math.max(1, ...(d.top_estados || []).map((x) => x.receita));

    $('#h-corpo').innerHTML = `
      <section class="heroi">
        <div class="heroi-rot">${ROTULO_P[p]}</div>
        <div class="heroi-valor"><small>R$</small>${valorStr[0]}<small>,${valorStr[1]}</small></div>
        <div class="heroi-sub"><span><b>${plural(d.pedidos, 'pedido pago', 'pedidos pagos')}</b></span><span>ticket <b>${brl(d.ticket)}</b></span>${delta}</div>
        <div class="grafico" id="h-graf"></div>
        <div class="eixo"><span>${esc(serie[0] ? serie[0].rotulo : '')}</span><span>${esc(meio)}</span><span>${esc(serie.length > 1 ? serie[serie.length - 1].rotulo : '')}</span></div>
      </section>
      ${(d.alertas || []).length ? `<div class="alertas">${d.alertas.map((a, i) => `<button class="alerta ${a.nivel}" data-al="${i}"><span class="ic">!</span><span><b>${esc(a.titulo)}</b><p>${esc(a.texto)}</p></span></button>`).join('')}</div>` : ''}
      <div class="secao"><h3>Resumo</h3></div>
      <div class="grade">
        <button class="tile laranja" data-ir="pedidos:processing"><span class="seta">${IC.seta}</span>
          <span class="t-rot">Para enviar</span><span><span class="t-val">${inteiro(d.a_enviar)}</span><span class="t-det">${d.a_enviar ? 'pedidos pagos esperando' : 'tudo enviado'}</span></span></button>
        <button class="tile ${aprov == null || aprov >= 50 ? 'menta' : 'amora'}" data-ir="saude"><span class="seta">${IC.seta}</span>
          <span class="t-rot">Pagamentos aprovados</span><span><span class="t-val">${aprov == null ? '—' : aprov + '%'}</span>
          <span class="t-det">${d.pedidos} de ${d.pedidos + d.perdidos} fechados</span>${aprov == null ? '' : `<div class="barrinha"><i style="width:${aprov}%"></i></div>`}</span></button>
        <button class="tile amora" data-ir="recuperar"><span class="seta">${IC.seta}</span>
          <span class="t-rot">Vendas perdidas</span><span><span class="t-val">${curto(d.valor_perdido)}</span><span class="t-det">${plural(d.perdidos, 'cancelada ou recusada', 'canceladas ou recusadas')}</span></span></button>
        <button class="tile mar" data-ir="clientes"><span class="seta">${IC.seta}</span>
          <span class="t-rot">Clientes</span><span><span class="t-val">${inteiro(d.clientes.novos)}<span style="font-size:15px;font-weight:600"> novos</span></span><span class="t-det">${plural(d.clientes.recorrentes, 'compra de quem voltou', 'compras de quem voltou')} · ${plural(d.itens, 'item', 'itens')}</span></span></button>
      </div>
      ${tot ? `<div class="secao"><h3>Pix ou cartão</h3></div>
      <div class="cartao"><div class="divisao"><i style="flex:${d.pix.pix || 0.0001}"></i><i style="flex:${d.pix.cartao || 0.0001}"></i></div>
        <div class="legenda"><span><span class="pt" style="background:var(--menta)"></span>Pix · ${pctPix}%<b>${brl(d.pix.pix)}</b></span><span style="text-align:right"><span class="pt" style="background:var(--mar)"></span>Cartão · ${100 - pctPix}%<b>${brl(d.pix.cartao)}</b></span></div></div>` : ''}
      ${(d.top_produtos || []).length ? `<div class="secao"><h3>Mais vendidos</h3><a data-ir="produtos:mais_vendidos">ver todos</a></div>
      <div class="cartao"><div class="ranking">${d.top_produtos.map((x) => `<button class="rk" data-prod="${x.id}">${x.img ? `<img src="${esc(x.img)}" loading="lazy" alt="">` : '<span class="sem-img"></span>'}
        <span><span class="nome">${esc(x.nome)}</span><div class="barra"><i style="width:${Math.max(4, (x.receita / maxP) * 100)}%"></i></div></span>
        <span class="val">${curto(x.receita)}<span>${plural(x.qtd, 'un.', 'un.')}</span></span></button>`).join('')}</div></div>` : ''}
      ${(d.top_estados || []).length ? `<div class="secao"><h3>Onde mais vende</h3></div>
      <div class="cartao estados">${d.top_estados.map((x) => `<div class="uf"><b>${esc(x.uf)}</b><div class="barra"><i style="width:${Math.max(3, (x.receita / maxE) * 100)}%"></i></div><span>${curto(x.receita)}</span></div>`).join('')}</div>` : ''}
      <div class="secao"><h3>Últimas vendas</h3><a data-ir="pedidos">ver pedidos</a></div>
      <div class="lista" style="padding-top:0">${(d.ultimas || []).length ? d.ultimas.map(cartaoPedido).join('') : '<div class="vazio"><b>Sem vendas ainda</b>As vendas aprovadas aparecem aqui.</div>'}</div>`;

    grafico($('#h-graf'), serie);
    ligarCliques($('#h-corpo'));
    $$('[data-al]').forEach((b) => (b.onclick = () => { const a = d.alertas[b.dataset.al]; irPara(a.acao); }));
  }

  function irPara(alvo) {
    if (!alvo) return;
    const [a, f] = alvo.split(':');
    if (a === 'pedidos') { S.ped.status = f || 'todos'; S.ped.busca = ''; S.carregado.pedidos = false; trocarAba('pedidos'); }
    else if (a === 'produtos') { S.prod.filtro = f || 'ativos'; S.carregado.produtos = false; trocarAba('produtos'); }
    else if (a === 'clientes') trocarAba('clientes');
    else if (a === 'saude') { trocarAba('ferramentas'); pagSaude(); }
    else if (a === 'recuperar') { trocarAba('ferramentas'); pagRecuperar(); }
  }
  function ligarCliques(raiz) {
    $$('[data-ir]', raiz).forEach((b) => (b.onclick = () => irPara(b.dataset.ir)));
    $$('[data-ped]', raiz).forEach((b) => (b.onclick = () => abrirPedido(b.dataset.ped)));
    $$('[data-prod]', raiz).forEach((b) => (b.onclick = () => abrirProduto(b.dataset.prod)));
    $$('[data-cli]', raiz).forEach((b) => (b.onclick = () => abrirCliente(b.dataset.cli)));
  }

  /* Gráfico de área feito à mão (SVG), com toque para ver o valor. */
  function grafico(el, serie) {
    if (!el) return;
    const W = 360, H = 118, topo = 18, base = 8;
    const n = serie.length;
    if (!n) { el.innerHTML = ''; return; }
    const max = Math.max(1, ...serie.map((s) => s.r));
    const pts = serie.map((s, i) => [n === 1 ? W / 2 : (i * W) / (n - 1), H - base - (s.r / max) * (H - topo - base)]);
    let linha = `M${pts[0][0]},${pts[0][1]}`;
    for (let i = 0; i < pts.length - 1; i++) {
      const p0 = pts[i - 1] || pts[i], p1 = pts[i], p2 = pts[i + 1], p3 = pts[i + 2] || p2;
      const c1 = [p1[0] + (p2[0] - p0[0]) / 6, Math.min(H - base, p1[1] + (p2[1] - p0[1]) / 6)];
      const c2 = [p2[0] - (p3[0] - p1[0]) / 6, Math.min(H - base, p2[1] - (p3[1] - p1[1]) / 6)];
      linha += ` C${c1[0].toFixed(1)},${c1[1].toFixed(1)} ${c2[0].toFixed(1)},${c2[1].toFixed(1)} ${p2[0].toFixed(1)},${p2[1].toFixed(1)}`;
    }
    const area = linha + ` L${W},${H} L0,${H} Z`;
    const ult = pts[pts.length - 1];
    el.innerHTML = `<svg viewBox="0 0 ${W} ${H}" preserveAspectRatio="none">
      <defs><linearGradient id="ga" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#EFD7AB" stop-opacity=".42"/><stop offset="1" stop-color="#EFD7AB" stop-opacity="0"/></linearGradient></defs>
      <path d="${area}" fill="url(#ga)"/>
      <path d="${linha}" fill="none" stroke="#EFD7AB" stroke-width="2.4" vector-effect="non-scaling-stroke" stroke-linejoin="round"/>
      <line id="g-guia" x1="0" x2="0" y1="0" y2="${H}" stroke="rgba(255,255,255,.35)" stroke-width="1" vector-effect="non-scaling-stroke" style="display:none"/>
    </svg>
    <span class="g-ponto" style="position:absolute;width:11px;height:11px;border-radius:50%;background:#EFD7AB;box-shadow:0 0 0 4px rgba(239,215,171,.25);left:calc(${(ult[0] / W) * 100}% - 5.5px);top:${ult[1] - 5.5}px"></span>`;
    const ponto = $('.g-ponto', el), guia = $('#g-guia', el);
    let dica = null;
    const mostrar = (x) => {
      const r = el.getBoundingClientRect();
      const rel = Math.min(1, Math.max(0, (x - r.left) / r.width));
      const i = n === 1 ? 0 : Math.round(rel * (n - 1));
      const pt = pts[i], s = serie[i];
      ponto.style.left = `calc(${(pt[0] / W) * 100}% - 5.5px)`; ponto.style.top = pt[1] - 5.5 + 'px';
      guia.setAttribute('x1', pt[0]); guia.setAttribute('x2', pt[0]); guia.style.display = '';
      if (!dica) { dica = document.createElement('div'); dica.className = 'dica'; el.appendChild(dica); }
      dica.innerHTML = `${brl(s.r)}<span>${esc(s.rotulo)} · ${plural(s.n, 'pedido', 'pedidos')}</span>`;
      const px = (pt[0] / W) * r.width;
      dica.style.left = Math.min(r.width - 60, Math.max(60, px)) + 'px';
    };
    el.addEventListener('touchstart', (e) => mostrar(e.touches[0].clientX), { passive: true });
    el.addEventListener('touchmove', (e) => mostrar(e.touches[0].clientX), { passive: true });
    el.addEventListener('click', (e) => mostrar(e.clientX));
  }

  function cartaoPedido(o) {
    const x = st(o.status, o.status_nome);
    return `<button class="ped" data-ped="${o.id}" style="--cor:${x.cor}">
      ${o.thumb ? `<img class="mini" src="${esc(o.thumb)}" loading="lazy" alt="">` : '<span class="mini"></span>'}
      <span style="min-width:0"><span class="l1">#${esc(o.numero)} · ${quando(o.data)}${o.pagto ? ` · <b style="color:${ehPix(o.pagto) ? 'var(--menta)' : 'var(--mar)'}">${ehPix(o.pagto) ? 'Pix' : 'Cartão'}</b>` : ''}</span>
        <span class="l2" style="display:block">${esc(capitalizar(o.cliente) || 'Sem nome')}</span>
        <span class="l3" style="display:block">${esc([o.cidade && o.cidade + (o.uf ? '/' + o.uf : ''), plural(o.itens, 'item', 'itens')].filter(Boolean).join(' · '))}</span></span>
      <span class="dir"><span class="valor" style="display:block">${brl(o.total)}</span>${selo(o.status, o.status_nome)}</span></button>`;
  }

  /* ═════════════════════ PEDIDOS ═════════════════════ */
  const FILTROS_PED = [['todos', 'Todos'], ['processing', 'A enviar'], ['pending', 'Aguardando'], ['on-hold', 'Em espera'], ['completed', 'Concluídos'], ['cancelled', 'Cancelados'], ['failed', 'Recusados']];

  function pedidos(mais) {
    const t = $('#t-pedidos');
    if (!t.dataset.montado) {
      t.dataset.montado = 1;
      t.innerHTML = `<header class="topo"><div class="ola">Liz Cosméticos</div><h1 class="titulo">Pedidos</h1></header>
        <div class="busca">${IC.busca}<input id="p-busca" type="search" placeholder="Nome, nº do pedido, cidade, telefone"></div>
        <div class="chips" id="p-chips"></div><div class="lista" id="p-lista"></div><div id="p-mais"></div>`;
      $('#p-busca').addEventListener('input', debounce((e) => { S.ped.busca = e.target.value.trim(); S.ped.pagina = 1; pedidos(); }, 380));
    }
    $('#p-busca').value = S.ped.busca;
    if (!mais) $('#p-lista').innerHTML = esqueleto(5, 78);
    const q = `pedidos?status=${encodeURIComponent(S.ped.status)}&busca=${encodeURIComponent(S.ped.busca)}&pagina=${S.ped.pagina}`;
    api.get(q).then((d) => {
      const c = d.contagens || {};
      $('#p-chips').innerHTML = FILTROS_PED.filter(([k]) => k === 'todos' || c[k] || k === S.ped.status).map(([k, n]) => {
        const x = st(k);
        return `<button class="chip ${S.ped.status === k ? 'on' : ''}" data-f="${k}">${k !== 'todos' ? `<span class="bol" style="background:${x.cor}"></span>` : ''}${n}<em>${inteiro(c[k] || 0)}</em></button>`;
      }).join('');
      $$('#p-chips .chip').forEach((b) => (b.onclick = () => { S.ped.status = b.dataset.f; S.ped.pagina = 1; pedidos(); }));
      const html = d.pedidos.map(cartaoPedido).join('');
      if (mais) $('#p-lista').insertAdjacentHTML('beforeend', html);
      else $('#p-lista').innerHTML = html || `<div class="vazio"><b>Nenhum pedido aqui</b>${S.ped.busca ? 'Tente buscar de outro jeito.' : 'Quando entrar, aparece nesta lista.'}</div>`;
      ligarCliques($('#p-lista'));
      $('#p-mais').innerHTML = d.mais ? '<button class="mais">Carregar mais</button>' : '';
      if (d.mais) $('#p-mais .mais').onclick = () => { S.ped.pagina++; pedidos(true); };
    }).catch(falhou);
  }

  function abrirPedido(id) {
    const pag = abrirPag('Pedido', `<div style="padding:4px 14px;display:grid;gap:10px">${esqueleto(1, 150)}${esqueleto(3, 120)}</div>`);
    const carregar = () => api.get('pedido/' + id).then((o) => desenharPedido(pag, o)).catch((e) => { falhou(e); voltarPag(); });
    pag._recarregar = carregar;
    carregar();
  }

  function desenharPedido(pag, o) {
    $('h2', pag).textContent = 'Pedido #' + o.numero;
    const x = st(o.status, o.status_nome);
    const c = o.cliente, e = o.endereco;
    const fone = tel(c.telefone);
    const endTxt = [e.rua && e.rua + (e.numero ? ', ' + e.numero : ''), e.comp, e.bairro, e.cidade && e.cidade + (e.uf ? '/' + e.uf : ''), e.cep && 'CEP ' + e.cep].filter(Boolean).join('\n');
    $('.pag-corpo', pag).innerHTML = `
      <div class="cab-status" style="--cor:${x.cor}">
        <button class="trocar" id="o-trocar">${IC.trocar} Mudar status</button>
        <div class="rot">Status</div><div class="st">${esc(x.n)}</div>
        <div class="val">${brl(o.total)}</div>
        <div class="meta">${esc(quando(o.criado))}${o.pagto ? ' · ' + esc(o.pagto) : ''}${o.parcelas && o.parcelas !== 'Pix' ? ' · ' + esc(o.parcelas) : ''}</div>
      </div>
      <div class="bloco"><h4>Cliente</h4>
        <div style="display:flex;gap:12px;align-items:center">${avatar(c.nome)}<div style="min-width:0"><b style="font-size:16px">${esc(capitalizar(c.nome))}</b><div style="font-size:13px;color:var(--tinta-2);word-break:break-all">${esc(c.email)}</div></div></div>
        <div class="acoes">
          <button class="acao wpp" data-a="wpp" ${fone ? '' : 'disabled'}>${IC.wpp}WhatsApp</button>
          <button class="acao tel" data-a="tel" ${fone ? '' : 'disabled'}>${IC.tel}Ligar</button>
          <button class="acao mail" data-a="mail" ${c.email ? '' : 'disabled'}>${IC.mail}E-mail</button>
          <button class="acao copiar" data-a="end">${IC.copiar}Endereço</button>
        </div>
        <dl class="kv" style="margin-top:14px">${c.telefone ? `<dt>Telefone</dt><dd>${esc(c.telefone)}</dd>` : ''}${c.cpf ? `<dt>CPF</dt><dd>${esc(c.cpf)}</dd>` : ''}</dl>
      </div>
      <div class="bloco"><h4>Entrega</h4><div class="endereco">${esc(endTxt).replace(/\n/g, '<br>')}</div>
        <dl class="kv" style="margin-top:12px"><dt>Frete</dt><dd>${esc(o.frete_nome || '—')}${o.frete ? ' · ' + brl(o.frete) : ' · grátis'}</dd></dl></div>
      <div class="bloco"><h4>${plural(o.itens.reduce((s, i) => s + i.qtd, 0), 'item', 'itens')}</h4>
        ${o.itens.map((i) => `<div class="item"${i.produto ? ` data-prod="${i.produto}"` : ''}>${i.img ? `<img src="${esc(i.img)}" loading="lazy" alt="">` : '<span class="sem-img"></span>'}
          <div style="min-width:0"><div class="n">${esc(i.nome)}</div><div class="m">${esc([i.sku && 'SKU ' + i.sku, i.meta].filter(Boolean).join(' · '))}</div></div>
          <div class="v">${brl(i.total)}<span>${i.qtd} × ${brl(i.unit)}</span></div></div>`).join('')}
        <div class="totais"><div><span>Produtos</span><span>${brl(o.subtotal)}</span></div>
          ${o.desconto ? `<div class="desc"><span>Descontos${o.cupons.length ? ' (' + esc(o.cupons.join(', ').toUpperCase()) + ')' : ''}</span><span>− ${brl(o.desconto)}</span></div>` : ''}
          <div><span>Frete</span><span>${o.frete ? brl(o.frete) : 'grátis'}</span></div>
          <div class="tot"><span>Total</span><span>${brl(o.total)}</span></div></div>
      </div>
      <div class="bloco"><h4>Pagamento</h4><dl class="kv">
        <dt>Forma</dt><dd>${esc(o.pagto || '—')}</dd>
        ${o.parcelas && o.parcelas !== 'Pix' ? `<dt>Parcelas</dt><dd>${esc(o.parcelas)}</dd>` : ''}
        <dt>Pago em</dt><dd>${o.pago ? esc(quando(o.pago)) : 'não pago'}</dd>
        ${o.transacao ? `<dt>Transação</dt><dd style="font-size:12.5px">${esc(o.transacao)}</dd>` : ''}
        ${o.origem ? `<dt>Origem</dt><dd>${esc(o.origem)}</dd>` : ''}
      </dl></div>
      ${o.obs ? `<div class="bloco"><h4>Recado do cliente</h4><div style="font-size:14px">${esc(o.obs)}</div></div>` : ''}
      <div class="bloco"><h4>Histórico</h4>
        <div class="nova-nota"><input id="o-nota" placeholder="Anotação interna (só você vê)"><button class="btn pri peq" id="o-salvar-nota">Salvar</button></div>
        <div class="linha-tempo" style="margin-top:14px">${o.notas.map((n) => `<div class="ev ${n.cliente ? 'cli' : ''}"><i></i><div><p>${esc(n.texto)}</p><span>${esc(quando(n.data))}${n.cliente ? ' · enviado ao cliente' : ''}</span></div></div>`).join('') || '<span style="color:var(--tinta-3)">Sem registros.</span>'}</div>
      </div>
      ${proximoPasso(o)}`;
    ligarCliques(pag);
    $('#o-trocar', pag).onclick = () => folhaStatus(o, pag);
    const passo = $('#o-passo', pag);
    if (passo) passo.onclick = () => mudarStatus(o, passo.dataset.s, pag);
    $$('.acao', pag).forEach((b) => (b.onclick = () => {
      const a = b.dataset.a;
      if (a === 'wpp') nativo.abrir('https://wa.me/' + fone);
      if (a === 'tel') nativo.abrir('tel:+' + fone);
      if (a === 'mail') nativo.abrir('mailto:' + c.email + '?subject=' + encodeURIComponent('Seu pedido #' + o.numero + ' na Liz Cosméticos'));
      if (a === 'end') nativo.copiar(capitalizar(c.nome) + '\n' + endTxt, 'Endereço copiado');
    }));
    $('#o-salvar-nota', pag).onclick = () => {
      const v = $('#o-nota', pag).value.trim();
      if (!v) return;
      api.post('pedido/' + o.id + '/nota', { texto: v }).then(() => { aviso('Anotação salva'); pag._recarregar(); }).catch(falhou);
    };
  }

  function proximoPasso(o) {
    if (o.status === 'processing') return `<div class="rodape-fixo"><button class="btn lar" id="o-passo" data-s="completed">Marcar como enviado</button></div>`;
    return '';
  }

  function folhaStatus(o, pag) {
    const ops = ['processing', 'completed', 'on-hold', 'pending', 'cancelled'];
    abrirFolha(`<h3>Mudar status</h3><p class="sub">Pedido #${esc(o.numero)} · ${brl(o.total)}</p><div class="opcoes">${ops.map((s) => {
      const x = st(s);
      return `<button class="op ${o.status === s ? 'atual' : ''}" data-s="${s}"><span class="bol" style="background:${x.cor}"></span><span>${esc(x.n)}<small>${esc(x.txt)}</small></span></button>`;
    }).join('')}</div>`, (f) => {
      $$('.op', f).forEach((b) => (b.onclick = () => { fecharFolha(); if (b.dataset.s !== o.status) mudarStatus(o, b.dataset.s, pag); }));
    });
  }

  async function mudarStatus(o, novo, pag) {
    const x = st(novo);
    const textos = {
      completed: ['Marcar como enviado?', 'O pedido vai para Concluído e o cliente recebe o e-mail de pedido concluído.'],
      cancelled: ['Cancelar este pedido?', 'O estoque dos produtos volta para a loja. Se o cliente já pagou, o estorno é feito na InfinitePay.'],
      processing: ['Marcar como pago?', 'Use só se você conferiu o pagamento. O pedido vai para "a enviar".'],
    };
    const tx = textos[novo] || ['Mudar para ' + x.n + '?', 'O status do pedido #' + o.numero + ' será trocado.'];
    if (!(await confirmar(tx[0], tx[1], 'Sim, mudar', novo === 'cancelled'))) return;
    api.post('pedido/' + o.id + '/status', { status: novo }).then(() => {
      aviso('Status: ' + x.n);
      pag._recarregar();
      S.carregado.pedidos = false; S.carregado.home = false;
      if (S.aba === 'pedidos') pedidos();
    }).catch(falhou);
  }

  /* ═════════════════════ PRODUTOS ═════════════════════ */
  const FILTROS_PROD = [['ativos', 'Ativos', 'ativos'], ['inativos', 'Inativos', 'inativos'], ['sem_estoque', 'Sem estoque', 'sem_estoque'], ['mais_vendidos', 'Mais vendidos', null], ['todos', 'Todos', 'total']];

  function produtos(mais) {
    const t = $('#t-produtos');
    if (!t.dataset.montado) {
      t.dataset.montado = 1;
      t.innerHTML = `<header class="topo"><div class="ola">Liz Cosméticos</div><h1 class="titulo">Produtos</h1></header>
        <div class="busca">${IC.busca}<input id="pr-busca" type="search" placeholder="Nome do produto ou SKU"></div>
        <div class="chips" id="pr-chips"></div><div class="grade-prod" id="pr-lista"></div><div id="pr-mais"></div>`;
      $('#pr-busca').addEventListener('input', debounce((e) => { S.prod.busca = e.target.value.trim(); S.prod.pagina = 1; produtos(); }, 450));
    }
    if (!mais) $('#pr-lista').innerHTML = esqueleto(6, 240);
    const q = `produtos?filtro=${S.prod.filtro}&busca=${encodeURIComponent(S.prod.busca)}&pagina=${S.prod.pagina}`;
    api.get(q).then((d) => {
      const c = d.contagens || {};
      $('#pr-chips').innerHTML = FILTROS_PROD.map(([k, n, ck]) => `<button class="chip ${S.prod.filtro === k ? 'on' : ''}" data-f="${k}">${n}${ck ? `<em>${inteiro(c[ck] || 0)}</em>` : ''}</button>`).join('');
      $$('#pr-chips .chip').forEach((b) => (b.onclick = () => { S.prod.filtro = b.dataset.f; S.prod.pagina = 1; produtos(); }));
      const html = d.itens.map(cartaoProduto).join('');
      if (mais) $('#pr-lista').insertAdjacentHTML('beforeend', html);
      else $('#pr-lista').innerHTML = html || `<div class="vazio" style="grid-column:span 2"><b>Nada encontrado</b>Tente outro nome ou filtro.</div>`;
      ligarCliques($('#pr-lista'));
      $('#pr-mais').innerHTML = d.mais ? '<button class="mais">Carregar mais</button>' : '';
      if (d.mais) $('#pr-mais .mais').onclick = () => { S.prod.pagina++; produtos(true); };
    }).catch(falhou);
  }

  function estoqueTxt(p) {
    if (!p.tem) return '<span class="est zero"><span class="bol"></span>Sem estoque</span>';
    if (p.estoque == null) return '<span class="est"><span class="bol"></span>Em estoque</span>';
    return `<span class="est${p.estoque <= 0 ? ' zero' : ''}"><span class="bol"></span>${plural(p.estoque, 'unidade', 'unidades')}</span>`;
  }
  function cartaoProduto(p) {
    const inativo = p.status !== 'publish';
    return `<button class="prod" data-prod="${p.id}"><div class="foto">${p.img ? `<img src="${esc(p.img)}" loading="lazy" alt="">` : ''}
      ${inativo ? '<span class="selo" style="--cor-s:#6B7779;--fundo-s:#ECEAE5">Inativo</span>' : p.promo ? '<span class="selo" style="--cor-s:#fff;--fundo-s:#C04E01">Promo</span>' : ''}</div>
      <div class="info"><div class="nome">${esc(p.nome)}</div>
        <div class="preco"><b>${brl(p.atual || p.preco)}</b>${p.promo ? `<s>${brl(p.preco)}</s>` : ''}</div>${estoqueTxt(p)}</div></button>`;
  }

  function abrirProduto(id) {
    const pag = abrirPag('Produto', `<div style="padding:4px 14px;display:grid;gap:10px">${esqueleto(1, 300)}${esqueleto(2, 120)}</div>`);
    api.get('produto/' + id).then((p) => desenharProduto(pag, p)).catch((e) => { falhou(e); voltarPag(); });
  }

  function campoDinheiro(nome, rot, v, ph) {
    return `<div class="campo"><label>${rot}</label><div class="ent"><span>R$</span><input inputmode="decimal" name="${nome}" value="${v == null ? '' : brlNum(v)}" placeholder="${ph || ''}"></div></div>`;
  }
  function campoEstoque(nome, rot, v) {
    return `<div class="campo"><label>${rot}</label><div class="passo"><button type="button" data-d="-1">−</button><input inputmode="numeric" name="${nome}" value="${v == null ? '' : v}" placeholder="—"><button type="button" data-d="1">+</button></div></div>`;
  }
  const lerNum = (s) => { s = String(s || '').trim(); if (!s) return ''; return s.replace(/\./g, '').replace(',', '.'); };

  function desenharProduto(pag, p) {
    $('h2', pag).textContent = 'Produto';
    const ativo = p.status === 'publish';
    const variavel = p.tipo === 'variable';
    $('.pag-corpo', pag).innerHTML = `
      <div class="galeria">${(p.imgs || []).map((u) => `<img src="${esc(u)}" alt="">`).join('') || '<div class="esq" style="width:100%;aspect-ratio:1"></div>'}</div>
      <div class="prod-nome">${esc(p.nome)}</div>
      <div class="prod-meta">${ativo ? selo('completed').replace('Concluído', 'Ativo na loja') : '<span class="selo">Inativo</span>'}
        ${p.sku ? `<span class="selo">SKU ${esc(p.sku)}</span>` : ''}<span class="selo" style="--cor-s:#C04E01;--fundo-s:#FBE6D3">${plural(p.vendas, 'venda', 'vendas')}</span>
        ${p.gtin ? `<span class="selo">EAN ${esc(p.gtin)}</span>` : ''}</div>
      <div class="bloco" id="pp-form"><h4>Preço e estoque</h4>
        ${variavel ? `<div style="font-size:13.5px;color:var(--tinta-2)">Este produto tem ${plural(p.variacoes.length, 'variação', 'variações')}. Edite cada uma abaixo.</div>` : `
        <div class="campos">${campoDinheiro('preco', 'Preço', p.preco)}${campoDinheiro('promo', 'Promoção', p.promo, 'sem promo')}</div>
        <div class="campos" style="margin-top:10px">${campoEstoque('estoque', 'Estoque', p.estoque)}<div class="campo"><label>Na loja agora</label><div class="ent" style="background:#fff"><b class="num" style="font-size:18px">${brl(p.atual)}</b></div></div></div>`}
        <div class="chave" style="margin-top:14px"><span><b>Produto ativo</b><small>${ativo ? 'Aparece na loja' : 'Escondido da loja'}</small></span><button class="toggle ${ativo ? 'on' : ''}" id="pp-ativo" aria-label="Ativo"></button></div>
      </div>
      ${variavel ? `<div class="bloco"><h4>Variações</h4>${p.variacoes.map((v) => `<div class="var" data-v="${v.id}">
          <div class="vt"><span>${esc(v.nome || 'Variação')}</span>${v.tem ? '' : '<span class="selo" style="--cor-s:#9C2F55;--fundo-s:#F7E1E8">Sem estoque</span>'}</div>
          <div class="campos">${campoDinheiro('preco', 'Preço', v.preco)}${campoDinheiro('promo', 'Promo', v.promo, '—')}${campoEstoque('estoque', 'Estoque', v.estoque)}</div>
          <button class="btn sec peq" style="margin-top:8px;width:100%" data-salvar-v="${v.id}">Salvar variação</button></div>`).join('')}</div>` : ''}
      ${p.cats.length ? `<div class="bloco"><h4>Categorias</h4><div style="display:flex;flex-wrap:wrap;gap:6px">${p.cats.map((c) => `<span class="selo">${esc(c)}</span>`).join('')}</div></div>` : ''}
      ${p.desc ? `<div class="bloco"><h4>Descrição</h4><div class="texto-desc" id="pp-desc">${esc(p.desc)}</div><button class="link" id="pp-mais-desc" style="margin-top:6px">ler tudo</button></div>` : ''}
      <div class="linhas"><button data-link="${esc(p.link)}"><span>Ver na loja</span><small>abre o site</small></button><button data-link="${esc(p.admin)}"><span>Editar tudo no painel</span><small>fotos, textos, SEO</small></button></div>
      ${variavel ? '' : '<div class="rodape-fixo"><button class="btn pri" id="pp-salvar" disabled>Salvar alterações</button></div>'}`;

    const form = $('#pp-form', pag);
    $$('.passo button', pag).forEach((b) => (b.onclick = () => {
      const i = $('input', b.parentNode);
      i.value = Math.max(0, (parseInt(i.value, 10) || 0) + parseInt(b.dataset.d, 10));
      i.dispatchEvent(new Event('input', { bubbles: true }));
    }));
    const salvar = $('#pp-salvar', pag);
    if (salvar) {
      form.addEventListener('input', () => (salvar.disabled = false));
      salvar.onclick = () => {
        const corpo = { preco: lerNum($('[name=preco]', form).value), promo: lerNum($('[name=promo]', form).value) };
        const est = $('[name=estoque]', form).value.trim();
        if (est !== '') corpo.estoque = est;
        enviarProduto(pag, p.id, corpo);
      };
    }
    $$('[data-salvar-v]', pag).forEach((b) => (b.onclick = () => {
      const box = b.closest('.var');
      const corpo = { variacao: b.dataset.salvarV, preco: lerNum($('[name=preco]', box).value), promo: lerNum($('[name=promo]', box).value) };
      const est = $('[name=estoque]', box).value.trim();
      if (est !== '') corpo.estoque = est;
      enviarProduto(pag, p.id, corpo);
    }));
    $('#pp-ativo', pag).onclick = async (e) => {
      const novo = !e.currentTarget.classList.contains('on');
      if (!novo && !(await confirmar('Desativar produto?', 'Ele some da loja até você ativar de novo.', 'Desativar', true))) return;
      enviarProduto(pag, p.id, { ativo: novo });
    };
    const md = $('#pp-mais-desc', pag);
    if (md) md.onclick = () => { $('#pp-desc', pag).classList.add('aberto'); md.remove(); };
    $$('[data-link]', pag).forEach((b) => (b.onclick = () => b.dataset.link && nativo.abrir(b.dataset.link)));
  }

  function enviarProduto(pag, id, corpo) {
    const b = $('#pp-salvar', pag);
    if (b) { b.disabled = true; b.textContent = 'Salvando…'; }
    api.post('produto/' + id, corpo).then((p) => {
      aviso('Produto salvo');
      desenharProduto(pag, p);
      S.carregado.produtos = false;
    }).catch((e) => { falhou(e); if (b) { b.disabled = false; b.textContent = 'Salvar alterações'; } });
  }

  /* ═════════════════════ CLIENTES ═════════════════════ */
  const FILTROS_CLI = [['todos', 'Todos'], ['compraram', 'Compraram'], ['nao_finalizaram', 'Não finalizaram'], ['voltaram', 'Voltaram a comprar']];
  const avatar = (nome, tam) => { const [f, c] = corAv(nome); return `<span class="av" style="background:${f};color:${c}${tam ? `;width:${tam}px;height:${tam}px;font-size:${tam / 2.6}px;border-radius:${tam / 3}px` : ''}">${esc(iniciais(nome))}</span>`; };

  function clientes(mais) {
    const t = $('#t-clientes');
    if (!t.dataset.montado) {
      t.dataset.montado = 1;
      t.innerHTML = `<header class="topo"><div class="ola">Liz Cosméticos</div><h1 class="titulo">Clientes</h1></header>
        <div class="busca">${IC.busca}<input id="c-busca" type="search" placeholder="Nome, e-mail, cidade ou telefone"></div>
        <div class="chips" id="c-chips"></div>
        <div class="ordenar">Ordenar <button data-o="recente">Recentes</button><button data-o="gasto">Quem mais comprou</button></div>
        <div class="lista" id="c-lista"></div><div id="c-mais"></div>`;
      $('#c-busca').addEventListener('input', debounce((e) => { S.cli.busca = e.target.value.trim(); S.cli.pagina = 1; clientes(); }, 380));
      $$('.ordenar button', t).forEach((b) => (b.onclick = () => { S.cli.ordem = b.dataset.o; S.cli.pagina = 1; clientes(); }));
    }
    $$('.ordenar button', t).forEach((b) => b.classList.toggle('on', b.dataset.o === S.cli.ordem));
    if (!mais) $('#c-lista').innerHTML = esqueleto(6, 70);
    api.get(`clientes?filtro=${S.cli.filtro}&ordem=${S.cli.ordem}&busca=${encodeURIComponent(S.cli.busca)}&pagina=${S.cli.pagina}`).then((d) => {
      const c = d.contagens || {};
      $('#c-chips').innerHTML = FILTROS_CLI.map(([k, n]) => `<button class="chip ${S.cli.filtro === k ? 'on' : ''}" data-f="${k}">${n}<em>${inteiro(c[k] || 0)}</em></button>`).join('');
      $$('#c-chips .chip').forEach((b) => (b.onclick = () => { S.cli.filtro = b.dataset.f; S.cli.pagina = 1; clientes(); }));
      const html = d.itens.map((x) => `<button class="cli" data-cli="${esc(x.chave)}">${avatar(x.nome)}
        <span style="min-width:0"><span class="n" style="display:block">${esc(capitalizar(x.nome) || x.email)}</span><span class="s" style="display:block">${esc([x.cidade && x.cidade + (x.uf ? '/' + x.uf : ''), quando(x.ultimo)].filter(Boolean).join(' · '))}</span></span>
        <span class="dir">${x.pagos ? `<b>${brl(x.gasto)}</b><span>${plural(x.pagos, 'pedido', 'pedidos')}</span>` : `<b style="color:var(--amora);font-size:13px">não finalizou</b><span>${plural(x.tentativas, 'tentativa', 'tentativas')}</span>`}</span></button>`).join('');
      if (mais) $('#c-lista').insertAdjacentHTML('beforeend', html);
      else $('#c-lista').innerHTML = html || '<div class="vazio"><b>Ninguém por aqui</b>Tente outro filtro.</div>';
      ligarCliques($('#c-lista'));
      $('#c-mais').innerHTML = d.mais ? '<button class="mais">Carregar mais</button>' : '';
      if (d.mais) $('#c-mais .mais').onclick = () => { S.cli.pagina++; clientes(true); };
    }).catch(falhou);
  }

  function abrirCliente(chave) {
    const pag = abrirPag('Cliente', `<div style="padding:4px 14px;display:grid;gap:10px">${esqueleto(1, 140)}${esqueleto(3, 80)}</div>`);
    api.get('cliente?chave=' + encodeURIComponent(chave)).then((c) => {
      const fone = tel(c.telefone);
      $('.pag-corpo', pag).innerHTML = `
        <div class="bloco" style="margin-top:4px;display:flex;gap:14px;align-items:center">${avatar(c.nome, 60)}
          <div style="min-width:0"><div style="font-family:Bricolage;font-weight:700;font-size:21px;line-height:1.1">${esc(capitalizar(c.nome))}</div>
          <div style="font-size:13px;color:var(--tinta-2);margin-top:3px">${esc([c.cidade && c.cidade + '/' + c.uf, 'cliente desde ' + dataCurta(c.primeiro)].filter(Boolean).join(' · '))}</div></div></div>
        <div class="grade" style="margin-top:10px">
          <div class="tile pessego" style="min-height:92px"><span class="t-rot">Total comprado</span><span class="t-val">${curto(c.gasto)}</span></div>
          <div class="tile menta" style="min-height:92px"><span class="t-rot">Pedidos pagos</span><span class="t-val">${inteiro(c.pagos)}<span style="font-size:14px;font-weight:600"> de ${inteiro(c.tentativas)}</span></span></div>
          <div class="tile mar" style="min-height:92px"><span class="t-rot">Ticket médio</span><span class="t-val">${c.ticket ? curto(c.ticket) : '—'}</span></div>
          <div class="tile ouro" style="min-height:92px"><span class="t-rot">Último pedido</span><span class="t-val" style="font-size:20px">${esc(quando(c.ultimo))}</span></div>
        </div>
        <div class="bloco"><h4>Contato</h4>
          <div class="acoes" style="margin-top:0">
            <button class="acao wpp" data-a="wpp" ${fone ? '' : 'disabled'}>${IC.wpp}WhatsApp</button>
            <button class="acao tel" data-a="tel" ${fone ? '' : 'disabled'}>${IC.tel}Ligar</button>
            <button class="acao mail" data-a="mail" ${c.email ? '' : 'disabled'}>${IC.mail}E-mail</button>
            <button class="acao copiar" data-a="copiar">${IC.copiar}Copiar</button></div>
          <dl class="kv" style="margin-top:14px">${c.telefone ? `<dt>Telefone</dt><dd>${esc(c.telefone)}</dd>` : ''}${c.email ? `<dt>E-mail</dt><dd style="font-size:13px">${esc(c.email)}</dd>` : ''}${c.cpf ? `<dt>CPF</dt><dd>${esc(c.cpf)}</dd>` : ''}</dl>
          ${c.endereco ? `<div class="endereco" style="margin-top:12px;padding-top:12px;border-top:1px solid var(--linha)">${esc(c.endereco)}</div>` : ''}</div>
        <div class="secao"><h3>Pedidos</h3></div>
        <div class="lista" style="padding-top:0">${c.pedidos.map(cartaoPedido).join('')}</div>`;
      ligarCliques(pag);
      $$('.acao', pag).forEach((b) => (b.onclick = () => {
        const a = b.dataset.a;
        if (a === 'wpp') nativo.abrir('https://wa.me/' + fone);
        if (a === 'tel') nativo.abrir('tel:+' + fone);
        if (a === 'mail') nativo.abrir('mailto:' + c.email);
        if (a === 'copiar') nativo.copiar([capitalizar(c.nome), c.telefone, c.email].filter(Boolean).join('\n'), 'Contato copiado');
      }));
    }).catch((e) => { falhou(e); voltarPag(); });
  }

  /* ═════════════════════ FERRAMENTAS ═════════════════════ */
  function ferramentas() {
    const t = $('#t-ferramentas');
    t.innerHTML = `<header class="topo"><div class="ola">Liz Cosméticos</div><h1 class="titulo">Ferramentas</h1></header>
      <div class="ferr">
        <button class="tile laranja" data-f="recuperar" style="border-radius:20px"><span class="ic" style="background:rgba(255,255,255,.18)">${IC.recuperar}</span><span><b>Recuperar vendas</b><span id="f-rec">quem não pagou ou largou o carrinho</span></span></button>
        <button class="tile pessego" data-f="cupons" style="border-radius:20px"><span class="ic">${IC.cupom}</span><span><b>Cupons</b><span>criar, copiar, apagar</span></span></button>
        <button class="tile menta" data-f="saude" style="border-radius:20px" id="f-saude-t"><span class="ic">${IC.saude}</span><span><b>Saúde da loja</b><span id="f-saude">pagamentos, e-mails, envio</span></span></button>
        <button class="tile mar" data-f="avisos" style="border-radius:20px"><span class="ic">${IC.sino}</span><span><b>Aviso de venda</b><span>som e notificação</span></span></button>
      </div>
      <div class="linhas">
        <button data-f="atualizar"><span style="display:flex;gap:12px;align-items:center">${ic2(IC.baixar, '#12403C', '#DCEBE8')}<span>Atualizar o app<small style="display:block" id="f-ver">versão ${esc(nativo.versao())}</small></span></span><small id="f-ver-st">procurar</small></button>
        <button data-f="loja"><span style="display:flex;gap:12px;align-items:center">${ic2(IC.loja, '#A94401', '#FBE6D3')}<span>Abrir a loja</span></span><small>lizcosmeticos.com</small></button>
        <button data-f="painel"><span style="display:flex;gap:12px;align-items:center">${ic2(IC.painel, '#1F5F8B', '#DFEBF4')}<span>Painel completo do site</span></span><small>wp-admin</small></button>
        <button data-f="sair"><span style="display:flex;gap:12px;align-items:center">${ic2(IC.sair, '#9C2F55', '#F7E1E8')}<span>Sair deste celular</span></span><small></small></button>
      </div>
      <div class="versao">Liz Vendas · feito para a Liz Cosméticos</div>`;
    $$('[data-f]', t).forEach((b) => (b.onclick = () => {
      const f = b.dataset.f;
      if (f === 'recuperar') pagRecuperar();
      if (f === 'cupons') pagCupons();
      if (f === 'saude') pagSaude();
      if (f === 'avisos') folhaAvisos();
      if (f === 'atualizar') procurarVersao(true);
      if (f === 'loja') nativo.abrir('https://lizcosmeticos.com/');
      if (f === 'painel') nativo.abrir('https://lizcosmeticos.com/wp-admin/admin.php?page=liz-painel');
      if (f === 'sair') confirmar('Sair deste celular?', 'Para entrar de novo você vai precisar do código que fica no painel do site (Painel Liz › App no celular).', 'Sair', true).then((s) => s && sair(false));
    }));
    api.get('recuperar?dias=7').then((d) => { const e = $('#f-rec'); if (e) e.textContent = d.total ? `${curto(d.valor)} parados · 7 dias` : 'nada pendente em 7 dias'; }).catch(() => {});
    api.get('saude').then((d) => {
      const ruins = d.itens.filter((i) => !i.ok).length;
      const e = $('#f-saude'); if (e) e.textContent = ruins ? plural(ruins, 'ponto pede atenção', 'pontos pedem atenção') : 'tudo funcionando';
      const tt = $('#f-saude-t'); if (tt && ruins) tt.className = 'tile amora';
    }).catch(() => {});
  }
  const ic2 = (svg, cor, fundo) => `<span style="width:36px;height:36px;border-radius:11px;display:grid;place-items:center;background:${fundo};color:${cor};flex:none">${svg.replace('<svg ', '<svg style="width:19px;height:19px;fill:none;stroke:currentColor;stroke-width:2;stroke-linecap:round;stroke-linejoin:round" ')}</span>`;

  /* Recuperar vendas: lista + WhatsApp com cupom individual de 10% */
  const MSG_PADRAO = 'Oi, {nome}! Tudo bem? Aqui é da Liz Cosméticos 💛\n\nVi que você escolheu {produtos} e o pedido não foi finalizado. Separei um cupom de 10% só pra você: *{cupom}* (vale por 48 horas).\n\nÉ só finalizar por aqui: {link}';
  function pagRecuperar() {
    let dias = 7;
    const feitos = guardado('rec_feitos') || {};
    const pag = abrirPag('Recuperar vendas', `
      <div class="chips" id="r-dias" style="padding-top:2px">${[[1, 'Hoje e ontem'], [3, '3 dias'], [7, '7 dias'], [15, '15 dias'], [30, '30 dias']].map(([d, n]) => `<button class="chip ${d === 7 ? 'on' : ''}" data-d="${d}">${n}</button>`).join('')}</div>
      <div id="r-corpo"><div style="padding:6px 14px;display:grid;gap:10px">${esqueleto(1, 90)}${esqueleto(4, 120)}</div></div>`, null,
      '<button class="btn sec peq" id="r-msg">Mensagem</button>');
    $('#r-msg', pag).onclick = editarMensagem;
    $$('#r-dias .chip', pag).forEach((b) => (b.onclick = () => { dias = +b.dataset.d; $$('#r-dias .chip', pag).forEach((x) => x.classList.toggle('on', x === b)); carregar(); }));
    function carregar() {
      api.get('recuperar?dias=' + dias).then((d) => {
        $('#r-corpo', pag).innerHTML = `
          <div class="resumo-rec"><b>${brl(d.valor)}</b><span>${plural(d.total, 'pessoa não finalizou', 'pessoas não finalizaram')} · toque em WhatsApp: o app cria um cupom de 10% só para ela e abre a conversa pronta.</span></div>
          <div class="lista">${d.itens.map((x, i) => {
            const k = (x.email || x.telefone) + '|' + x.quando;
            return `<div class="rec ${feitos[k] ? 'feito' : ''}" data-i="${i}">
              <div class="topo-rec"><div style="min-width:0"><div class="n">${esc(capitalizar(x.nome) || x.email)}</div>
                <div class="s">${esc(x.status)}${x.numero ? ' #' + esc(x.numero) : ''} · ${esc(quando(x.quando))}${feitos[k] ? ' · <b style="color:var(--menta)">já chamado</b>' : ''}</div></div><div class="v">${brl(x.valor)}</div></div>
              ${x.itens ? `<div class="itens">${esc(x.itens)}</div>` : ''}
              <div class="bts"><button class="btn peq" style="background:#DDF5E6;color:#127A3E;flex:1" data-w ${tel(x.telefone) ? '' : 'disabled'}>WhatsApp com 10%</button><button class="btn sec peq" data-c>Copiar e-mail</button></div></div>`;
          }).join('') || '<div class="vazio"><b>Nada para recuperar</b>Ninguém largou pedido nesse período.</div>'}</div>`;
        $$('.rec', pag).forEach((el) => {
          const x = d.itens[el.dataset.i];
          const k = (x.email || x.telefone) + '|' + x.quando;
          const bw = $('[data-w]', el);
          bw.onclick = () => {
            bw.disabled = true; bw.textContent = 'Criando cupom…';
            api.post('recuperar/cupom', { email: x.email, pct: 10 }).then((c) => {
              const prods = (x.itens || '').split(', ').slice(0, 2).join(' e ') || 'alguns produtos';
              const msg = (guardado('rec_msg') || MSG_PADRAO).replace(/\{nome\}/g, primeiroNome(capitalizar(x.nome)) || '').replace(/\{produtos\}/g, prods).replace(/\{cupom\}/g, c.codigo).replace(/\{link\}/g, x.link || 'https://lizcosmeticos.com/');
              feitos[k] = Date.now(); guardado('rec_feitos', feitos);
              el.classList.add('feito'); bw.disabled = false; bw.textContent = 'Abrir de novo';
              nativo.abrir('https://wa.me/' + tel(x.telefone) + '?text=' + encodeURIComponent(msg));
            }).catch((e) => { falhou(e); bw.disabled = false; bw.textContent = 'WhatsApp com 10%'; });
          };
          $('[data-c]', el).onclick = () => nativo.copiar(x.email, 'E-mail copiado');
        });
      }).catch(falhou);
    }
    carregar();
  }
  function editarMensagem() {
    abrirFolha(`<h3>Mensagem de recuperação</h3><p class="sub">Use {nome}, {produtos}, {cupom} e {link}. O app troca pelos dados de cada cliente. Você confere tudo no WhatsApp antes de enviar.</p>
      <textarea class="msg" id="m-txt">${esc(guardado('rec_msg') || MSG_PADRAO)}</textarea>
      <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:10px"><button class="btn sec" id="m-pad">Voltar ao padrão</button><button class="btn pri" id="m-ok">Salvar</button></div>`, (f) => {
      $('#m-ok', f).onclick = () => { guardado('rec_msg', $('#m-txt', f).value); fecharFolha(); aviso('Mensagem salva'); };
      $('#m-pad', f).onclick = () => { $('#m-txt', f).value = MSG_PADRAO; };
    });
  }

  /* Cupons */
  function pagCupons() {
    const pag = abrirPag('Cupons', `<div class="lista" id="cp-lista" style="padding-top:4px">${esqueleto(4, 66)}</div>
      <div class="rodape-fixo"><button class="btn lar" id="cp-novo">+ Criar cupom</button></div>`);
    $('#cp-novo', pag).onclick = () => novoCupom(carregar);
    function carregar() {
      api.get('cupons').then((d) => {
        const tipo = (c) => (c.tipo === 'percent' ? inteiro(c.valor) + '% de desconto' : brl(c.valor) + ' de desconto');
        $('#cp-lista', pag).innerHTML = d.itens.map((c, i) => `<button class="cupom ${c.vencido ? 'vencido' : ''}" data-i="${i}" style="width:100%;text-align:left">
          <span class="cod">${esc(c.codigo)}</span><span class="info"><b>${tipo(c)}${c.frete ? ' + frete grátis' : ''}</b>
          <span>${plural(c.usos, 'uso', 'usos')}${c.limite ? ' de ' + c.limite : ''} · ${c.expira ? (c.vencido ? 'venceu ' : 'vale até ') + dataCurta(c.expira) : 'sem validade'}${c.minimo ? ' · mín. ' + brl(c.minimo) : ''}</span></span></button>`).join('') || '<div class="vazio"><b>Nenhum cupom</b>Crie o primeiro no botão abaixo.</div>';
        $$('.cupom', pag).forEach((b) => (b.onclick = () => {
          const c = d.itens[b.dataset.i];
          abrirFolha(`<h3>${esc(c.codigo)}</h3><p class="sub">${tipo(c)}</p><div style="display:grid;gap:8px"><button class="btn pri" id="k-cop">Copiar código</button><button class="btn sec" id="k-del" style="color:var(--amora)">Apagar cupom</button></div>`, (f) => {
            $('#k-cop', f).onclick = () => { nativo.copiar(c.codigo, 'Cupom copiado'); fecharFolha(); };
            $('#k-del', f).onclick = async () => {
              fecharFolha();
              if (!(await confirmar('Apagar ' + c.codigo + '?', 'Quem ainda não usou não vai conseguir usar. Ele vai para a lixeira do site.', 'Apagar', true))) return;
              api.post('cupom/' + c.id + '/excluir').then(() => { aviso('Cupom apagado'); carregar(); }).catch(falhou);
            };
          });
        }));
      }).catch(falhou);
    }
    carregar();
  }
  function novoCupom(depois) {
    abrirFolha(`<h3>Novo cupom</h3><p class="sub">Vale só um cupom por compra.</p>
      <div style="display:grid;gap:10px">
        <div class="campo"><label>Código</label><div class="ent"><input id="n-cod" style="text-transform:uppercase;letter-spacing:.06em" placeholder="EX: LIZ10"></div></div>
        <div class="chips" style="padding:0" id="n-tipo"><button class="chip on" data-t="percent">Porcentagem (%)</button><button class="chip" data-t="fixo">Valor fixo (R$)</button></div>
        <div class="campos"><div class="campo"><label>Desconto</label><div class="ent"><input id="n-val" inputmode="decimal" placeholder="10"><span id="n-un">%</span></div></div>
          <div class="campo"><label>Vale por (dias)</label><div class="ent"><input id="n-dias" inputmode="numeric" placeholder="sem fim"></div></div></div>
        <div class="campos"><div class="campo"><label>Limite de usos</label><div class="ent"><input id="n-lim" inputmode="numeric" placeholder="sem limite"></div></div>
          <div class="campo"><label>Compra mínima</label><div class="ent"><span>R$</span><input id="n-min" inputmode="decimal" placeholder="0"></div></div></div>
        <button class="btn lar" id="n-ok">Criar cupom</button></div>`, (f) => {
      let tipo = 'percent';
      $$('#n-tipo .chip', f).forEach((b) => (b.onclick = () => { tipo = b.dataset.t; $$('#n-tipo .chip', f).forEach((x) => x.classList.toggle('on', x === b)); $('#n-un', f).textContent = tipo === 'percent' ? '%' : 'R$'; }));
      $('#n-ok', f).onclick = () => {
        const corpo = { codigo: $('#n-cod', f).value, tipo: tipo === 'percent' ? 'percent' : 'fixo', valor: lerNum($('#n-val', f).value), dias: $('#n-dias', f).value, limite: $('#n-lim', f).value, minimo: lerNum($('#n-min', f).value) };
        api.post('cupom', corpo).then((c) => { fecharFolha(); aviso('Cupom ' + c.codigo + ' criado'); depois(); }).catch(falhou);
      };
    });
  }

  /* Saúde da loja */
  function pagSaude() {
    const pag = abrirPag('Saúde da loja', `<div style="padding:4px 14px">${esqueleto(1, 320)}</div>`);
    api.get('saude').then((d) => {
      $('.pag-corpo', pag).innerHTML = `
        ${d.alertas.length ? `<div class="alertas" style="padding-top:4px">${d.alertas.map((a) => `<div class="alerta ${a.nivel}"><span class="ic">!</span><span><b>${esc(a.titulo)}</b><p>${esc(a.texto)}</p></span></div>`).join('')}</div>` : ''}
        <div class="linhas">${d.itens.map((i) => `<div class="saude ${i.ok ? 'ok' : 'x'}"><span class="bol">${i.ok ? '✓' : '!'}</span><span><b>${esc(i.nome)}</b><span>${esc(i.texto)}</span></span></div>`).join('')}</div>
        <div class="versao">Conferido ${esc(quando(Math.floor(Date.now() / 1000)))}</div>`;
    }).catch((e) => { falhou(e); voltarPag(); });
  }

  /* Avisos de venda (som/notificação no Android) */
  function folhaAvisos() {
    abrirFolha(`<h3>Aviso de venda</h3><p class="sub">O celular toca um som a cada venda aprovada, mesmo com o app fechado.</p>
      <div class="opcoes">
        <button class="op" id="a-som"><span class="bol" style="background:var(--laranja)"></span><span>Tocar o som de teste<small>para conferir o volume</small></span></button>
        <button class="op" id="a-aj"><span class="bol" style="background:var(--mar)"></span><span>Ajustes da notificação<small>som, vibração, tela bloqueada</small></span></button>
        <button class="op" id="a-bat"><span class="bol" style="background:var(--menta)"></span><span>Não deixar o celular desligar o aviso<small>libera o app da economia de bateria</small></span></button>
      </div>`, (f) => {
      $('#a-som', f).onclick = () => { if (N) N.somTeste(); aviso('Tocando o som de venda'); };
      $('#a-aj', f).onclick = () => N && N.ajustesAviso();
      $('#a-bat', f).onclick = () => N && N.bateria();
    });
  }

  /* Atualização do app */
  window.__versao = function (numero, estado) {
    const s = $('#f-ver-st');
    if (estado === 'nada') { if (s) s.textContent = 'já é a mais nova'; return; }
    if (estado === 'baixando') { aviso('Baixando a versão ' + numero + '…'); if (s) s.textContent = 'baixando…'; return; }
    if (estado === 'pronta') { aviso('Confirme a instalação na tela'); if (s) s.textContent = 'confirme na tela'; return; }
    if (estado === 'erro') { if (s) s.textContent = 'não baixou, toque de novo'; }
  };
  function procurarVersao() {
    const s = $('#f-ver-st'); if (s) s.textContent = 'procurando…';
    if (N) N.atualizar(); else window.__versao(0, 'nada');
  }

  /* ═════════════════════ Entrada (pareamento) ═════════════════════ */
  function telaEntrada(msg) {
    if ($('.entrada')) return;
    const d = document.createElement('div');
    d.className = 'entrada';
    d.innerHTML = `<div class="marca">Liz<br><span>Vendas</span></div>
      <p>Digite o código de 10 letras que aparece no painel do site, em <b>Painel Liz › App no celular</b>.</p>
      <input id="e-cod" maxlength="10" autocomplete="off" autocapitalize="characters" spellcheck="false" placeholder="··········">
      <button class="btn" id="e-ok">Entrar</button><div class="erro" id="e-erro">${esc(msg || '')}</div>
      <div class="dica">O código liga só este celular. Para tirar o acesso, gere um código novo no painel.</div>`;
    $('#app').appendChild(d);
    const ir = () => {
      const c = $('#e-cod').value.toUpperCase().replace(/[^A-Z0-9]/g, '');
      if (c.length < 10) { $('#e-erro').textContent = 'O código tem 10 letras e números.'; return; }
      $('#e-ok').disabled = true; $('#e-ok').textContent = 'Conferindo…';
      parear(c).then(() => { d.remove(); iniciar(); }).catch((e) => {
        $('#e-ok').disabled = false; $('#e-ok').textContent = 'Entrar';
        $('#e-erro').textContent = e.status === 403 ? 'Código não aceito. Confira no painel.' : e.status === 429 ? 'Muitas tentativas. Espere 1 hora.' : e.msg;
      });
    };
    $('#e-ok').onclick = ir;
    $('#e-cod').addEventListener('keydown', (e) => e.key === 'Enter' && ir());
  }
  function parear(codigo) {
    return new Promise((ok, erro) => {
      const id = ++seq;
      pendentes[id] = { ok, erro };
      if (N) N.parear(id, codigo); else window.__mock(id, 'PAREAR', codigo);
    });
  }
  function sair(expirou) {
    if (N) N.sair();
    while (pilha.length) voltarPag();
    fecharFolha();
    S.carregado = {};
    $$('.tela').forEach((t) => { t.innerHTML = ''; delete t.dataset.montado; });
    telaEntrada(expirou ? 'O acesso foi trocado no site. Digite o código novo.' : '');
  }

  /* ═════════════════════ Início do app ═════════════════════ */
  function iniciar() {
    S.carregado = {};
    trocarAba('home');
    setInterval(() => {
      if (document.hidden || $('.entrada')) return;
      if (S.aba === 'home' && !pilha.length && Date.now() - ultimoHome > 55000) home();
    }, 15000);
  }
  window.__voltouAoApp = function () { if (!$('.entrada') && S.aba === 'home' && Date.now() - ultimoHome > 20000) home(); };

  function boot() {
    if (!N) { const s = document.createElement('script'); s.src = 'mock.js'; s.onload = () => iniciar(); document.body.appendChild(s); return; }
    if (N.temToken()) { iniciar(); return; }
    const antigo = N.codigoSalvo();
    if (antigo) {
      parear(antigo).then(() => iniciar()).catch((e) => telaEntrada(e.status === 0 ? 'Sem internet. Conecte e tente de novo.' : 'Digite o código do painel.'));
    } else telaEntrada('');
  }
  boot();
})();
