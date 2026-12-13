// JG Vendas — junta as vendas das 4 contas do Mercado Livre e das 2 lojas wBuy.
// O app chama esta função a cada 30 s; ela consulta as lojas (cada uma no seu intervalo),
// guarda os pedidos e devolve o resumo. Só leitura nas lojas.
//
// GET  (cabeçalho x-app-code)            → resumo completo do painel
// GET  ?desde=N (cabeçalho x-app-code)   → só as vendas novas depois do aviso N (serviço em segundo plano)
// POST (cabeçalho x-ponte-chave)         → o computador entrega os acessos das lojas
import { createClient } from "npm:@supabase/supabase-js@2.49.4";

declare const EdgeRuntime: { waitUntil(p: Promise<unknown>): void };

const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
  auth: { persistSession: false },
});

const json = (o: unknown, status = 200) =>
  new Response(JSON.stringify(o), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
  });

async function sha256(s: string): Promise<string> {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

let cfg: Record<string, string> | null = null;
let cfgEm = 0;
async function config(): Promise<Record<string, string>> {
  if (!cfg || Date.now() - cfgEm > 60_000) {
    const { data, error } = await db.from("config").select("chave, valor");
    if (error) throw new Error(error.message);
    cfg = Object.fromEntries((data ?? []).map((r) => [r.chave, r.valor]));
    cfgEm = Date.now();
  }
  return cfg;
}

class Falha extends Error {
  espera: number;
  constructor(msg: string, espera = 0) {
    super(msg);
    this.espera = espera;
  }
}

type Loja = {
  id: string;
  canal: string;
  ml_user_id: number | null;
  cred: string;
  expira_em: string | null;
  iniciado: boolean;
  fundo: boolean;
};
type Linha = {
  id: string;
  data: string;
  valor: number;
  status: string;
  cliente: string;
  local: string;
  itens: string;
  sku: string;
  prods: Item[];
  qtd: number;
  pagto: string;
};
// item do pedido, para "mais vendidos": nome, SKU, quantidade e valor total do item
type Item = { n: string; s: string; q: number; v: number };
const itensDe = (prods: { nome: string; sku: string; qtd: number; valor: number }[]): Item[] =>
  prods.map((p) => ({ n: p.nome, s: p.sku, q: p.qtd, v: Math.round(p.valor * 100) / 100 }));

// "2x SKU-A + 1x SKU-B" (só dos itens que têm SKU cadastrado)
const listaSku = (prods: { sku: string; qtd: number }[]) =>
  corta(prods.filter((p) => p.sku).map((p) => `${p.qtd}x ${p.sku}`).join(" + "), 140);

const DIAS_FUNDO = 62;
const corta = (s: string, n: number) => (s.length > n ? s.slice(0, n - 1).trimEnd() + "…" : s);

// ---------- Mercado Livre ----------
const ST_ML: Record<string, string> = {
  paid: "aprovado",
  partially_refunded: "aprovado",
  cancelled: "cancelado",
  invalid: "cancelado",
};
const PG_ML: Record<string, string> = {
  credit_card: "Cartão de crédito",
  debit_card: "Cartão de débito",
  account_money: "Saldo Mercado Pago",
  bank_transfer: "Pix",
  ticket: "Boleto",
  digital_wallet: "Carteira digital",
  consumer_credits: "Mercado Crédito",
};

async function mlGet(token: string, caminho: string) {
  const r = await fetch("https://api.mercadolibre.com" + caminho, {
    headers: { Authorization: "Bearer " + token, Accept: "application/json" },
  });
  if (r.status === 401 || r.status === 403) {
    await r.body?.cancel();
    throw new Falha("Acesso do Mercado Livre recusado: aguardando o computador renovar");
  }
  if (r.status === 429) {
    await r.body?.cancel();
    throw new Falha("Mercado Livre pediu para esperar", 120);
  }
  if (!r.ok) {
    await r.body?.cancel();
    throw new Falha("Mercado Livre respondeu " + r.status);
  }
  return r.json();
}

// deno-lint-ignore no-explicit-any
type Qualquer = any;

async function syncML(l: Loja): Promise<{ itens: Linha[]; uid: number }> {
  if (l.expira_em && new Date(l.expira_em).getTime() < Date.now()) {
    throw new Falha("Acesso do Mercado Livre vencido: aguardando o computador renovar");
  }
  const uid = l.ml_user_id ?? (await mlGet(l.cred, "/users/me")).id;
  const ordens: Qualquer[] = [];
  const base = `/orders/search?seller=${uid}&sort=date_desc&limit=50`;
  if (l.fundo) {
    const desde = new Date(Date.now() - DIAS_FUNDO * 864e5).toISOString().slice(0, 19) + ".000-00:00";
    for (let off = 0; off < 1000; off += 50) {
      const r = await mlGet(l.cred, `${base}&offset=${off}&order.date_created.from=${encodeURIComponent(desde)}`);
      ordens.push(...(r.results ?? []));
      if (!r.results || r.results.length < 50) break;
    }
  } else {
    const r = await mlGet(l.cred, base);
    ordens.push(...(r.results ?? []));
  }
  // carrinho com mais de um anúncio vira um pedido só (pack)
  const grupos = new Map<string, Qualquer[]>();
  for (const o of ordens) {
    const k = String(o.pack_id || o.id);
    if (!grupos.has(k)) grupos.set(k, []);
    grupos.get(k)!.push(o);
  }
  const itens: Linha[] = [];
  for (const [chave, os] of grupos) {
    const st = (o: Qualquer) => ST_ML[o.status] ?? "aguardando";
    const vivos = os.filter((o) => st(o) !== "cancelado");
    const usar = vivos.length ? vivos : os;
    const status = !vivos.length ? "cancelado" : vivos.some((o) => st(o) === "aprovado") ? "aprovado" : "aguardando";
    const prods = usar.flatMap((o) => (o.order_items ?? []).map((i: Qualquer) => ({ nome: String(i.item?.title ?? ""), sku: String(i.item?.seller_sku ?? "").trim(), qtd: Number(i.quantity) || 1, valor: (Number(i.unit_price) || 0) * (Number(i.quantity) || 1) })));
    const pg = usar.flatMap((o) => o.payments ?? []).find((p: Qualquer) => p.status === "approved") ?? (usar[0].payments ?? [])[0];
    itens.push({
      id: chave,
      data: usar.map((o) => String(o.date_created)).sort()[0],
      valor: usar.reduce((s, o) => s + (Number(o.total_amount) || 0), 0),
      status,
      cliente: String(usar[0].buyer?.nickname ?? ""),
      local: "",
      itens: corta(prods.map((p) => `${p.qtd}x ${p.nome}`).join(" + "), 140),
      sku: listaSku(prods),
      prods: itensDe(prods),
      qtd: prods.reduce((s, p) => s + p.qtd, 0) || 1,
      pagto: pg ? (PG_ML[pg.payment_type] ?? "") : "",
    });
  }
  return { itens, uid };
}

// ---------- wBuy ----------
const WB_APROVADO = new Set(["3", "4", "5", "7", "10", "13", "14"]);
const WB_AGUARDANDO = new Set(["1", "2", "11"]);
const ENT: Record<string, string> = { amp: "&", apos: "'", quot: '"', lt: "<", gt: ">", nbsp: " " };
const limpo = (s: unknown) =>
  String(s ?? "")
    .replace(/&(#x?[0-9a-f]+|\w+);/gi, (m, e: string) =>
      e[0] === "#"
        ? String.fromCodePoint(e[1].toLowerCase() === "x" ? parseInt(e.slice(2), 16) : +e.slice(1))
        : (ENT[e.toLowerCase()] ?? m))
    .replace(/\s+/g, " ")
    .trim();
const nomeProprio = (s: string) => {
  const p = s.split(" ")[0] ?? "";
  return p ? p[0].toUpperCase() + p.slice(1).toLowerCase() : "";
};

async function wbuyPagina(auth: string, off: number, qtd: number): Promise<Qualquer[]> {
  const r = await fetch(`https://sistema.sistemawbuy.com.br/api/v1/order?limit=${off},${qtd}`, {
    headers: { Authorization: auth, Accept: "application/json" },
  });
  if (r.status === 429) {
    await r.body?.cancel();
    throw new Falha("A wBuy pediu para esperar (limite de consultas)", 300);
  }
  if (r.status === 401 || r.status === 403) {
    await r.body?.cancel();
    throw new Falha("Chave da wBuy recusada", 600);
  }
  if (!r.ok) {
    await r.body?.cancel();
    throw new Falha("wBuy respondeu " + r.status, 120);
  }
  const j = await r.json();
  return j.data ?? [];
}

function linhaWbuy(p: Qualquer): Linha {
  const sid = String(p.status?.id ?? "");
  const snome = String(p.status?.nome ?? "");
  const status = WB_APROVADO.has(sid)
    ? "aprovado"
    : WB_AGUARDANDO.has(sid)
    ? "aguardando"
    : /cancel|negad|estorn|golpe|devolv/i.test(snome)
    ? "cancelado"
    : "aguardando";
  const c = p.cliente ?? {};
  // na wBuy o tamanho (5ml, 100ml, S/C) vem separado do nome; o SKU é o "código de estoque" (só a Royal Niche preenche)
  const prods: { nome: string; sku: string; qtd: number; valor: number }[] = (p.produtos ?? []).map((x: Qualquer) => {
    const nome = limpo(x.produto);
    const tam = limpo(x.variacaoValor || x.cor);
    return {
      nome: tam && !nome.toLowerCase().includes(tam.toLowerCase()) ? `${nome} (${tam})` : nome,
      sku: limpo(x.cod_estoque),
      qtd: Number(x.qtd) || 1,
      valor: (Number(x.valor) || 0) * (Number(x.qtd) || 1),
    };
  });
  const cidade = limpo(c.cidade);
  return {
    id: String(p.id),
    data: String(p.data).replace(" ", "T") + "-03:00",
    valor: Number(p.valor_total?.total) || 0,
    status,
    cliente: nomeProprio(limpo(c.nome)),
    local: cidade && c.uf ? `${cidade}/${c.uf}` : cidade,
    itens: corta(prods.map((x) => `${x.qtd}x ${x.nome}`).join(" + "), 140),
    sku: listaSku(prods),
    prods: itensDe(prods),
    qtd: prods.reduce((s, x) => s + x.qtd, 0) || 1,
    pagto: limpo(p.pagamento?.tipo),
  };
}

async function syncWbuy(l: Loja): Promise<{ itens: Linha[]; uid: null }> {
  const mapa = new Map<string, Linha>();
  if (l.fundo) {
    const limite = new Date(Date.now() - DIAS_FUNDO * 864e5).toISOString();
    for (let pg = 0; pg < 10; pg++) {
      const lista = await wbuyPagina(l.cred, pg * 100, 100);
      let passou = false;
      for (const p of lista) {
        const x = linhaWbuy(p);
        if (new Date(x.data).toISOString() < limite) passou = true;
        else mapa.set(x.id, x);
      }
      if (lista.length < 100 || passou) break;
      await new Promise((r) => setTimeout(r, 600));
    }
  } else {
    for (const p of await wbuyPagina(l.cred, 0, 30)) {
      const x = linhaWbuy(p);
      mapa.set(x.id, x);
    }
  }
  return { itens: [...mapa.values()], uid: null };
}

// ---------- roda as lojas que estão na hora ----------
async function sincronizar(): Promise<void> {
  const { data, error } = await db.rpc("reservar_lojas");
  if (error || !data?.length) return;
  await Promise.all(
    (data as Loja[]).map(async (l) => {
      try {
        const r = l.canal === "ml" ? await syncML(l) : await syncWbuy(l);
        if (r.itens.length) {
          const g = await db.rpc("gravar_pedidos", { p_loja: l.id, p_itens: r.itens, p_avisa: l.iniciado });
          if (g.error) throw new Falha("Erro ao guardar: " + g.error.message);
        }
        await db.rpc("fim_sync", { p_loja: l.id, p_ok: true, p_erro: null, p_fundo: l.fundo, p_espera: 0, p_ml_user_id: r.uid });
      } catch (e) {
        const f = e as Falha;
        await db.rpc("fim_sync", {
          p_loja: l.id,
          p_ok: false,
          p_erro: String(f.message ?? e),
          p_fundo: l.fundo,
          p_espera: f.espera ?? 0,
          p_ml_user_id: null,
        });
      }
    }),
  );
}

// ---------- o computador entrega os acessos ----------
async function receberAcessos(req: Request, c: Record<string, string>): Promise<Response> {
  const chave = req.headers.get("x-ponte-chave") ?? "";
  if (!c.ponte_hash || (await sha256(chave)) !== c.ponte_hash) {
    await new Promise((r) => setTimeout(r, 400));
    return json({ erro: "nao autorizado" }, 401);
  }
  const corpo = await req.json();
  const linhas: Record<string, unknown>[] = [];
  for (const [loja, v] of Object.entries((corpo.lojas ?? {}) as Record<string, Qualquer>)) {
    if (!v || typeof v.valor !== "string" || !v.valor || (v.tipo !== "ml" && v.tipo !== "wbuy")) continue;
    linhas.push({
      loja,
      tipo: v.tipo,
      valor: v.valor,
      expira_em: v.expira_em ? new Date(v.expira_em).toISOString() : null,
      atualizado_em: new Date().toISOString(),
    });
    if (v.tipo === "ml" && v.user_id) await db.from("lojas").update({ ml_user_id: Number(v.user_id) }).eq("id", loja);
  }
  if (linhas.length) {
    const { error } = await db.from("credenciais").upsert(linhas);
    if (error) return json({ erro: error.message }, 500);
  }
  return json({ ok: true, lojas: linhas.length });
}

Deno.serve(async (req: Request) => {
  try {
    const url = new URL(req.url);
    const c = await config();
    if (req.method === "POST") return await receberAcessos(req, c);

    const codigo = (req.headers.get("x-app-code") ?? "").toUpperCase().replace(/[^A-Z0-9]/g, "");
    if (!c.app_hash || !codigo || (await sha256(codigo)) !== c.app_hash) {
      await new Promise((r) => setTimeout(r, 400));
      return json({ erro: "codigo invalido" }, 401);
    }

    // consulta as lojas; espera até 4 s e o que faltar termina em segundo plano
    const rodar = async () => {
      const p = sincronizar().catch(() => {});
      await Promise.race([p, new Promise((r) => setTimeout(r, 4000))]);
      EdgeRuntime.waitUntil(p);
    };
    await rodar();

    if (url.searchParams.has("desde")) {
      // Aviso em segundo plano: com "espera" o pedido fica aberto até entrar venda nova (ou o tempo
      // acabar), consultando as lojas enquanto isso. A resposta chegando é o que acorda o celular.
      const desde = Number(url.searchParams.get("desde")) || 0;
      const espera = Math.min(Math.max(Number(url.searchParams.get("espera")) || 0, 0), 110);
      const fim = Date.now() + espera * 1000;
      let ultima = Date.now();
      for (;;) {
        const { data, error } = await db.rpc("novos", { p_desde: desde });
        if (error) throw new Error(error.message);
        const d = data as { ev: number; novos: unknown[] };
        if (d.novos.length || d.ev < desde || Date.now() >= fim || req.signal.aborted) return json(d);
        await new Promise((r) => setTimeout(r, 3000));
        if (Date.now() - ultima >= 8000) {
          ultima = Date.now();
          await rodar();
        }
      }
    }
    const { data, error } = await db.rpc("resumo");
    if (error) throw new Error(error.message);
    return json(data);
  } catch (e) {
    console.error("vendas:", (e as Error).message);
    return json({ erro: "falha no servidor" }, 500);
  }
});
