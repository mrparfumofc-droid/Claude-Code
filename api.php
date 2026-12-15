<?php
/* =========================================================
   Tear Brechó — API do sistema (v3)
   Dados FORA do public_html (pasta tear_dados).
   Módulos: autenticação, sincronização do painel, fotos,
   WhatsApp (robô local), vitrine pública, pedidos, feeds.
   ========================================================= */
error_reporting(0);
header('X-Content-Type-Options: nosniff');

/* ---------- pasta de dados ---------- */
function pasta_dados(){
  $p = __DIR__;
  while ($p !== '/' && $p !== '' && basename($p) !== 'public_html') { $p = dirname($p); }
  $raiz = (basename($p) === 'public_html') ? dirname($p) : dirname(__DIR__);
  $base = $raiz . '/tear_dados';
  if (!is_dir($base)) { @mkdir($base, 0750, true); }
  if (!is_dir($base) || !is_writable($base)) {
    $base = __DIR__ . '/_dados';
    if (!is_dir($base)) { @mkdir($base, 0750, true); }
    @file_put_contents($base . '/.htaccess', "Require all denied\nDeny from all\n");
  }
  foreach (['fotos', 'backups'] as $d) { if (!is_dir("$base/$d")) { @mkdir("$base/$d", 0750, true); } }
  return $base;
}
$BASE = pasta_dados();
$F_CONFIG  = "$BASE/config.json";
$F_TOKENS  = "$BASE/tokens.json";
$F_DB      = "$BASE/db.json";
$F_TENT    = "$BASE/tentativas.json";
$F_ROBO    = "$BASE/robo.json";
$F_FILA    = "$BASE/fila_whats.json";
$F_HIST    = "$BASE/historico_whats.json";
$F_PUB     = "$BASE/publicados.json";
$F_PEDIDOS = "$BASE/pedidos.json";
$F_LIMITE  = "$BASE/limite_pedidos.json";

const HASH_SENHA_INICIAL = '$2y$10$vUwWGjUHEyc3uXkFQLjqeexNrb6cc2JTjdWuu8ZedxwWEL.jkNuT6';
function config_atual(){ global $F_CONFIG; $c = ler_json($F_CONFIG, []); if (empty($c['hash'])) $c['hash'] = HASH_SENHA_INICIAL; return $c; }

/* ---------- helpers ---------- */
function out($arr, $code = 200){
  http_response_code($code);
  header('Content-Type: application/json; charset=utf-8');
  header('Cache-Control: no-store');
  echo json_encode($arr, JSON_UNESCAPED_UNICODE);
  exit;
}
function ler_json($f, $padrao){
  if (!file_exists($f)) return $padrao;
  $j = json_decode(@file_get_contents($f), true);
  return is_array($j) ? $j : $padrao;
}
function gravar_json($f, $dados){
  $tmp = $f . '.tmp' . bin2hex(random_bytes(4));
  if (@file_put_contents($tmp, json_encode($dados, JSON_UNESCAPED_UNICODE)) === false) return false;
  return @rename($tmp, $f);
}
function com_trava($fn){
  global $BASE;
  $lock = fopen("$BASE/.lock", 'c'); flock($lock, LOCK_EX);
  try { $r = $fn(); } finally { flock($lock, LOCK_UN); fclose($lock); }
  return $r;
}
function corpo(){
  static $b = null;
  if ($b === null) { $b = json_decode(file_get_contents('php://input'), true); if (!is_array($b)) $b = []; }
  return $b;
}
function token_req(){
  if (!empty($_SERVER['HTTP_X_TOKEN'])) return $_SERVER['HTTP_X_TOKEN'];
  $b = corpo();
  return isset($b['token']) ? $b['token'] : (isset($_GET['token']) ? $_GET['token'] : '');
}
function autenticado(){
  global $F_TOKENS;
  $t = token_req();
  if (!$t || !preg_match('/^[a-f0-9]{64}$/', $t)) return false;
  $tokens = ler_json($F_TOKENS, []);
  $h = hash('sha256', $t);
  return isset($tokens[$h]) && $tokens[$h] > time();
}
function exigir_login(){ if (!autenticado()) out(['erro' => 'nao_autenticado'], 401); }
function novo_token(){
  global $F_TOKENS;
  $t = bin2hex(random_bytes(32));
  $tokens = ler_json($F_TOKENS, []);
  $agora = time();
  foreach ($tokens as $k => $exp) { if ($exp < $agora) unset($tokens[$k]); }
  $tokens[hash('sha256', $t)] = $agora + 86400 * 180;
  gravar_json($F_TOKENS, $tokens);
  return $t;
}
function ip(){ return isset($_SERVER['REMOTE_ADDR']) ? $_SERVER['REMOTE_ADDR'] : 'x'; }
function bloqueado(){
  global $F_TENT;
  $t = ler_json($F_TENT, []); $i = ip();
  return isset($t[$i]) && $t[$i]['n'] >= 8 && (time() - $t[$i]['t']) < 900;
}
function registrar_falha(){
  global $F_TENT;
  $t = ler_json($F_TENT, []); $i = ip();
  if (!isset($t[$i]) || (time() - $t[$i]['t']) > 900) $t[$i] = ['n' => 0, 't' => time()];
  $t[$i]['n']++; $t[$i]['t'] = time();
  gravar_json($F_TENT, $t);
}
function limpar_falhas(){ global $F_TENT; $t = ler_json($F_TENT, []); unset($t[ip()]); gravar_json($F_TENT, $t); }
function base_url(){
  $esq = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off') || (($_SERVER['HTTP_X_FORWARDED_PROTO'] ?? '') === 'https') ? 'https' : 'http';
  return $esq . '://' . $_SERVER['HTTP_HOST'] . rtrim(dirname($_SERVER['SCRIPT_NAME']), '/\\');
}
function url_foto($n){ return base_url() . '/fotos/' . rawurlencode($n); }
function brl($v){ return 'R$ ' . number_format((float)$v, 2, ',', '.'); }

/* ---------- robô local ---------- */
function robo_autenticado(){
  $k = $_SERVER['HTTP_X_ROBO_KEY'] ?? ($_GET['chave'] ?? '');
  if (!$k || !preg_match('/^[a-f0-9]{40,64}$/', $k)) return false;
  $cfg = config_atual();
  return !empty($cfg['roboHash']) && hash_equals($cfg['roboHash'], hash('sha256', $k));
}
function exigir_robo(){ if (!robo_autenticado()) out(['erro' => 'chave_robo_invalida'], 401); }

/* ---------- dados do catálogo ---------- */
function db(){ global $F_DB; return ler_json($F_DB, ['versao' => 0, 'atualizadoEm' => null, 'dados' => null]); }
function pedidos_abertos_por_produto(){
  global $F_PEDIDOS;
  $m = [];
  foreach (ler_json($F_PEDIDOS, []) as $pd) {
    if (in_array($pd['status'] ?? '', ['novo', 'aguardando_pagamento', 'pago', 'separando'], true)) {
      foreach (($pd['itens'] ?? []) as $it) { $m[(string)$it['id']] = $pd['numero']; }
    }
  }
  return $m;
}
function status_produto($p, $reservas){
  $est = (int)($p['estoque'] ?? 0);
  if (($p['status'] ?? '') === 'Inativo') return 'Inativo';
  if ($est <= 0) return 'Vendido';
  if (($p['status'] ?? '') === 'Reservado' || isset($reservas[(string)$p['id']])) return 'Reservado';
  return 'Disponivel';
}
function marcas_mapa($d){ $m = []; foreach (($d['marcas'] ?? []) as $x) { $m[(string)$x['id']] = $x['nome']; } return $m; }
function preco_final($p){ $v = (float)($p['precoVenda'] ?? 0); $pr = (float)($p['precoPromo'] ?? 0); return ($pr > 0 && $pr < $v) ? $pr : $v; }
function medidas_txt($p){
  $m = $p['medidas'] ?? []; $o = [];
  foreach (['busto' => 'Busto', 'cintura' => 'Cintura', 'quadril' => 'Quadril', 'ombro' => 'Ombro', 'manga' => 'Manga', 'comprimento' => 'Comprimento'] as $k => $l) {
    if (!empty($m[$k])) $o[] = "$l {$m[$k]} cm";
  }
  return implode(' · ', $o);
}
function produto_publico($p, $marcas, $reservas, $cfgLoja){
  $pf = preco_final($p);
  $pixPct = (float)($cfgLoja['descontoPix'] ?? 5);
  return [
    'id' => $p['id'], 'sku' => $p['sku'] ?? ($p['codigo'] ?? ''), 'nome' => $p['nome'] ?? '',
    'descricao' => $p['descricao'] ?? '', 'marca' => $marcas[(string)($p['marcaId'] ?? '')] ?? '',
    'categoria' => $p['categoria'] ?? '', 'tamanho' => $p['variacoes'] ?? '', 'estado' => $p['estado'] ?? '',
    'cor' => $p['cor'] ?? '', 'tecido' => $p['material'] ?? '', 'epoca' => $p['epoca'] ?? '',
    'medidas' => medidas_txt($p), 'medidasObj' => array_filter((array)($p['medidas'] ?? [])) ?: null, 'preco' => (float)($p['precoVenda'] ?? 0),
    'precoPromocional' => ((float)($p['precoPromo'] ?? 0) > 0 && (float)$p['precoPromo'] < (float)$p['precoVenda']) ? (float)$p['precoPromo'] : null,
    'precoFinal' => $pf, 'precoPix' => round($pf * (1 - $pixPct / 100), 2),
    'status' => status_produto($p, $reservas), 'estoque' => (int)($p['estoque'] ?? 0),
    'fotos' => array_map('url_foto', $p['fotos'] ?? []), 'tags' => $p['tags'] ?? '',
    'dataEntrada' => $p['dataEntrada'] ?? ''
  ];
}
/* ---------- importação das peças do Instagram (cada versão roda uma única vez) ---------- */
function aplicar_seed(){
  global $BASE;
  $arq = __DIR__ . '/seed/seed.php'; if (!file_exists($arq)) return;
  $feito = "$BASE/seed_ig_v2.done"; if (file_exists($feito)) return;
  com_trava(function() use ($arq, $feito) {
    global $BASE, $F_DB;
    if (file_exists($feito)) return;
    $seed = include $arq; if (!is_array($seed)) return;
    $db = db(); $d = is_array($db['dados'] ?? null) ? $db['dados'] : [];
    foreach (['fornecedores', 'marcas', 'produtos', 'clientes', 'movimentacoes', 'vendas', 'custos'] as $k) { if (!isset($d[$k]) || !is_array($d[$k])) $d[$k] = []; }
    if (!isset($d['config']) || !is_array($d['config'])) $d['config'] = [];
    $idx = []; $marcas = []; $maxId = 900000;
    foreach ($d['produtos'] as $i => $p) { if (!empty($p['origem'])) $idx[$p['origem']] = $i; if (is_numeric($p['id'] ?? null) && $p['id'] > 900000 && $p['id'] < 999999) $maxId = max($maxId, (int)$p['id']); }
    foreach ($d['marcas'] as $m) { $marcas[mb_strtolower($m['nome'] ?? '')] = $m['id']; if (is_numeric($m['id'] ?? null) && $m['id'] > 900000 && $m['id'] < 999999) $maxId = max($maxId, (int)$m['id']); }
    $n = (int)($d['contadorProduto'] ?? 1); $novos = 0; $atual = 0; $agora = date('c');
    foreach ($seed as $it) {
      $org = 'ig:' . $it['ig'];
      $mid = null;
      if ($it['marca'] !== '') { $k = mb_strtolower($it['marca']); if (!isset($marcas[$k])) { $marcas[$k] = ++$maxId; $d['marcas'][] = ['id' => $marcas[$k], 'nome' => $it['marca'], 'segmento' => 'Grife']; } $mid = $marcas[$k]; }
      $fotos = [];
      foreach ($it['fotos'] as $f) { $dst = 'ig_' . preg_replace('/[^A-Za-z0-9_.-]/', '', $f); if (file_exists("$BASE/fotos/$dst") || @copy(__DIR__ . "/seed/fotos/$f", "$BASE/fotos/$dst")) $fotos[] = $dst; }
      $campos = ['nome' => $it['nome'], 'categoria' => $it['categoria'], 'variacoes' => $it['tam'], 'marcaId' => $mid, 'estado' => $it['estado'], 'cor' => $it['cor'],
        'material' => $it['material'], 'descricao' => $it['desc'], 'medidas' => $it['medidas'] ?: new stdClass(), 'dataEntrada' => $it['data'],
        'instagramUrl' => 'https://www.instagram.com/p/' . $it['ig'] . '/'];
      $pos = $idx[$org] ?? null;
      if ($pos === null && !empty($it['era'])) { $pos = $idx['ig:' . $it['era']] ?? null; }
      if ($pos !== null) {
        $p = $d['produtos'][$pos];
        $proprias = array_values(array_filter((array)($p['fotos'] ?? []), function($x){ return strpos($x, 'ig_') !== 0; }));
        $p = array_merge($p, $campos); $p['origem'] = $org; $p['fotos'] = $proprias ?: $fotos;
        if (!empty($it['vendida']) && (int)($p['estoque'] ?? 0) > 0 && empty($p['seedV2'])) { $p['estoque'] = 0; $p['vendidaEm'] = $agora; }
        $p['seedV2'] = true; $p['atualizadoEm'] = $agora; $d['produtos'][$pos] = $p; $atual++;
      } else {
        $sku = $it['sku'] ?? ('TEAR-' . str_pad((string)$n, 4, '0', STR_PAD_LEFT));
        $d['produtos'][] = array_merge(['id' => ++$maxId, 'origem' => $org, 'sku' => $sku, 'codigo' => $sku, 'epoca' => '', 'tags' => '',
          'precoVenda' => (float)($it['preco'] ?? 99.9), 'precoPromo' => 0, 'precoCusto' => 0, 'estoque' => empty($it['vendida']) ? 1 : 0, 'status' => '', 'fotos' => $fotos, 'seedV2' => true,
          'criadoEm' => $agora, 'atualizadoEm' => $agora, 'vendidaEm' => empty($it['vendida']) ? null : $agora,
          'publicarWhatsapp' => true, 'canais' => ['whatsapp' => true, 'site' => true, 'instagram' => true]], $campos);
        $n++; $novos++;
      }
    }
    $d['contadorProduto'] = $n;
    if (file_exists($F_DB)) @copy($F_DB, "$BASE/backups/db-" . date('Ymd-His') . '-v' . (int)($db['versao'] ?? 0) . '.json');
    if (!gravar_json($F_DB, ['versao' => (int)($db['versao'] ?? 0) + 1, 'atualizadoEm' => $agora, 'aparelho' => 'Importação do Instagram', 'dados' => $d])) return;
    @file_put_contents($feito, "$agora novos=$novos atualizados=$atual\n");
  });
}
/* ---------- v3: preço do Instagram e SKU "TIPO-MARCA" nas peças importadas (roda uma vez) ---------- */
function aplicar_ajuste_v3(){
  global $BASE;
  $arq = __DIR__ . '/seed/seed.php'; $feito = "$BASE/seed_ig_v3.done";
  if (file_exists($feito) || !file_exists($arq)) return;
  com_trava(function() use ($arq, $feito) {
    global $BASE, $F_DB;
    if (file_exists($feito)) return;
    $seed = include $arq; if (!is_array($seed)) return;
    $por = []; foreach ($seed as $it) $por['ig:' . $it['ig']] = $it;
    $db = db(); $d = $db['dados'] ?? null; if (!is_array($d) || empty($d['produtos'])) return;
    $usados = []; foreach ($d['produtos'] as $p) $usados[$p['sku'] ?? ''] = 1;
    $mud = 0;
    foreach ($d['produtos'] as $i => $p) {
      $it = $por[$p['origem'] ?? ''] ?? null; if (!$it) continue;
      if (isset($it['preco']) && abs((float)($p['precoVenda'] ?? 0) - 99.9) < 0.001) { $p['precoVenda'] = (float)$it['preco']; $mud++; }
      if (!empty($it['sku']) && strpos((string)($p['sku'] ?? ''), 'TEAR-') === 0 && empty($usados[$it['sku']])) { unset($usados[$p['sku']]); $p['sku'] = $p['codigo'] = $it['sku']; $usados[$it['sku']] = 1; $mud++; }
      $d['produtos'][$i] = $p;
    }
    if ($mud) {
      if (file_exists($F_DB)) @copy($F_DB, "$BASE/backups/db-" . date('Ymd-His') . '-v' . (int)($db['versao'] ?? 0) . '.json');
      if (!gravar_json($F_DB, ['versao' => (int)($db['versao'] ?? 0) + 1, 'atualizadoEm' => date('c'), 'aparelho' => 'Preços do Instagram', 'dados' => $d])) return;
    }
    @file_put_contents($feito, date('c') . " alteracoes=$mud\n");
  });
}
function cfg_loja($d){
  $c = $d['config'] ?? [];
  $t = function($k, $pad = '') use ($c) { return isset($c[$k]) && $c[$k] !== '' ? $c[$k] : $pad; };
  $fr = []; foreach ((array)($c['frete'] ?? []) as $k => $v) { if ((float)$v > 0) $fr[$k] = (float)$v; }
  $g = (array)($c['google'] ?? []);
  return [
    'loja' => $t('loja', 'Brechó Tear'), 'whatsapp' => preg_replace('/\D/', '', $t('whatsapp', '41984370291')),
    'instagram' => $t('instagram', '@brecho.tear'), 'cidade' => $t('cidade', 'Cascavel-PR'), 'descontoPix' => (float)($c['descontoPix'] ?? 0),
    'parcelas' => (int)($c['parcelas'] ?? 3), 'chavePix' => $c['chavePix'] ?? '', 'frase' => $t('frase', 'Curadoria de roupas vintage, atemporais e atuais. Peças únicas, conferidas uma a uma.'),
    'retirada' => $c['retirada'] ?? '', 'freteTexto' => $t('freteTexto', 'Envio pela J&T Express. O frete é cotado pelo WhatsApp, conforme o CEP.'), 'transportadora' => $t('transportadora', 'J&T Express'), 'prazoEntrega' => (int)($c['prazoEntrega'] ?? 10),
    'grupoVip' => $t('grupoVip', 'https://chat.whatsapp.com/IrbccVabOpAL0RUh2vHslF'), 'tiktok' => $t('tiktok', '@brechotear'), 'facebook' => $t('facebook', 'tearbrecho'),
    'email' => $t('email', 'sas.brechotear@gmail.com'), 'cnpj' => $t('cnpj', '66.105.155/0001-09'),
    'endereco' => $c['endereco'] ?? '', 'cepOrigem' => preg_replace('/\D/', '', $t('cepOrigem', '85819690')), 'frete' => $fr ?: null,
    'google' => (!empty($g['link']) && (float)($g['nota'] ?? 0) > 0) ? ['nota' => (float)$g['nota'], 'total' => (int)($g['total'] ?? 0), 'link' => $g['link']] : null
  ];
}
function texto_oferta($p, $d, $modelo = null){
  $marcas = marcas_mapa($d); $cl = cfg_loja($d);
  $pf = preco_final($p); $pix = $pf * (1 - $cl['descontoPix'] / 100);
  $promo = ((float)($p['precoPromo'] ?? 0) > 0 && (float)$p['precoPromo'] < (float)$p['precoVenda']);
  $modelo = $modelo ?: (($d['config']['whats']['modelo'] ?? '') ?: "*{nome}*\n{marca_linha}{tamanho_linha}{medidas_linha}{estado_linha}\n{descricao}\n\n{preco_linha}\nPix: {preco_pix}\nCódigo: {codigo}\n\nPeça única. Responda aqui ou chame no privado para reservar.\n{link}");
  $rep = [
    '{nome}' => $p['nome'] ?? '', '{marca}' => $marcas[(string)($p['marcaId'] ?? '')] ?? '',
    '{tamanho}' => $p['variacoes'] ?? '', '{medidas}' => medidas_txt($p), '{estado}' => $p['estado'] ?? '',
    '{descricao}' => trim($p['descricao'] ?? ''), '{preco}' => brl($pf), '{preco_pix}' => brl($pix),
    '{preco_de}' => brl($p['precoVenda'] ?? 0), '{codigo}' => $p['sku'] ?? ($p['codigo'] ?? ''),
    '{link}' => base_url() . '/loja/#p' . $p['id'], '{cor}' => $p['cor'] ?? '', '{tecido}' => $p['material'] ?? '',
    '{marca_linha}' => (!empty($marcas[(string)($p['marcaId'] ?? '')]) ? 'Marca: ' . $marcas[(string)$p['marcaId']] . "\n" : ''),
    '{tamanho_linha}' => (!empty($p['variacoes']) ? 'Tamanho: ' . $p['variacoes'] . "\n" : ''),
    '{medidas_linha}' => (medidas_txt($p) ? 'Medidas: ' . medidas_txt($p) . "\n" : ''),
    '{estado_linha}' => (!empty($p['estado']) ? 'Estado: ' . $p['estado'] . "\n" : ''),
    '{preco_linha}' => $promo ? ('De ~' . brl($p['precoVenda']) . '~ por *' . brl($pf) . '*') : ('*' . brl($pf) . '*'),
  ];
  $t = strtr($modelo, $rep);
  return trim(preg_replace("/\n{3,}/", "\n\n", $t));
}
function payload_robo($p, $d){
  return ['produtoId' => $p['id'], 'nome' => $p['nome'] ?? '', 'texto' => texto_oferta($p, $d),
          'fotos' => array_slice(array_map('url_foto', $p['fotos'] ?? []), 0, 5)];
}

$acao = $_GET['acao'] ?? '';

/* ---------- fotos (público) ---------- */
if ($acao === 'foto') {
  $n = $_GET['n'] ?? '';
  if (!preg_match('/^[a-zA-Z0-9_-]{6,80}\.(jpg|png|webp)$/', $n)) { http_response_code(404); exit; }
  $f = "$BASE/fotos/$n";
  if (!file_exists($f)) { http_response_code(404); exit; }
  $ext = pathinfo($n, PATHINFO_EXTENSION);
  header('Content-Type: ' . ['jpg' => 'image/jpeg', 'png' => 'image/png', 'webp' => 'image/webp'][$ext]);
  header('Cache-Control: public, max-age=31536000, immutable');
  header('Access-Control-Allow-Origin: *');
  header('Content-Length: ' . filesize($f));
  readfile($f); exit;
}

aplicar_seed();
aplicar_ajuste_v3();
switch ($acao) {

/* ======================= AUTENTICAÇÃO ======================= */
  case 'status':
    $cfg = config_atual();
    out(['configurado' => !empty($cfg['hash']), 'autenticado' => autenticado()]);

  case 'login':
    if (bloqueado()) out(['erro' => 'muitas_tentativas'], 429);
    $cfg = config_atual();
    $s = (string)(corpo()['senha'] ?? '');
    if (!password_verify($s, $cfg['hash'])) { registrar_falha(); usleep(700000); out(['erro' => 'senha_incorreta'], 401); }
    limpar_falhas();
    out(['ok' => true, 'token' => novo_token()]);

  case 'trocar_senha':
    exigir_login();
    $cfg = config_atual(); $b = corpo();
    if (!password_verify((string)($b['atual'] ?? ''), $cfg['hash'])) out(['erro' => 'senha_incorreta'], 401);
    $nova = (string)($b['nova'] ?? '');
    if (mb_strlen($nova) < 6) out(['erro' => 'senha_curta'], 400);
    $cfg['hash'] = password_hash($nova, PASSWORD_DEFAULT);
    gravar_json($F_CONFIG, $cfg);
    gravar_json($F_TOKENS, []);
    out(['ok' => true, 'token' => novo_token()]);

  case 'sair':
    $tokens = ler_json($F_TOKENS, []); unset($tokens[hash('sha256', token_req())]); gravar_json($F_TOKENS, $tokens);
    out(['ok' => true]);

/* ======================= SINCRONIZAÇÃO ======================= */
  case 'dados':
    exigir_login();
    out(db());

  case 'versao':
    exigir_login();
    $d = db();
    out(['versao' => $d['versao'], 'atualizadoEm' => $d['atualizadoEm']]);

  case 'salvar':
    exigir_login();
    $b = corpo();
    if (!isset($b['dados']) || !is_array($b['dados'])) out(['erro' => 'dados_invalidos'], 400);
    $r = com_trava(function() use ($b) {
      global $F_DB, $BASE;
      $atual = db();
      $base = isset($b['versaoBase']) ? (int)$b['versaoBase'] : -1;
      if (empty($b['forcar']) && $base !== (int)$atual['versao']) return ['conflito' => $atual];
      if (file_exists($F_DB)) {
        @copy($F_DB, "$BASE/backups/db-" . date('Ymd-His') . '-v' . $atual['versao'] . '.json');
        $bks = glob("$BASE/backups/db-*.json");
        if ($bks && count($bks) > 120) { sort($bks); foreach (array_slice($bks, 0, count($bks) - 120) as $o) @unlink($o); }
      }
      $novo = ['versao' => (int)$atual['versao'] + 1, 'atualizadoEm' => date('c'), 'aparelho' => substr((string)($b['aparelho'] ?? ''), 0, 60), 'dados' => $b['dados']];
      return gravar_json($F_DB, $novo) ? ['ok' => $novo] : ['falha' => true];
    });
    if (isset($r['conflito'])) out(['erro' => 'conflito', 'versao' => $r['conflito']['versao'], 'atualizadoEm' => $r['conflito']['atualizadoEm'], 'dados' => $r['conflito']['dados']], 409);
    if (isset($r['falha'])) out(['erro' => 'sem_permissao_gravar'], 500);
    out(['ok' => true, 'versao' => $r['ok']['versao'], 'atualizadoEm' => $r['ok']['atualizadoEm']]);

  case 'backups':
    exigir_login();
    $l = glob("$BASE/backups/db-*.json") ?: []; rsort($l);
    out(['backups' => array_map(function($f){ return ['nome' => basename($f), 'bytes' => filesize($f), 'em' => date('c', filemtime($f))]; }, array_slice($l, 0, 60))]);

  case 'backup_baixar':
    exigir_login();
    $n = basename($_GET['n'] ?? '');
    if (!preg_match('/^db-[0-9-]+-v\d+\.json$/', $n) || !file_exists("$BASE/backups/$n")) out(['erro' => 'nao_encontrado'], 404);
    out(ler_json("$BASE/backups/$n", []));

  case 'enviar_foto':
    exigir_login();
    $img = (string)(corpo()['imagem'] ?? '');
    if (!preg_match('/^data:image\/(jpeg|png|webp);base64,(.+)$/', $img, $m)) out(['erro' => 'formato_invalido'], 400);
    $bin = base64_decode($m[2], true);
    if ($bin === false || strlen($bin) > 8 * 1024 * 1024) out(['erro' => 'imagem_grande'], 400);
    if (function_exists('getimagesizefromstring') && !@getimagesizefromstring($bin)) out(['erro' => 'imagem_invalida'], 400);
    $ext = $m[1] === 'jpeg' ? 'jpg' : $m[1];
    $nome = 'f' . date('ymdHis') . '_' . bin2hex(random_bytes(6)) . '.' . $ext;
    if (@file_put_contents("$BASE/fotos/$nome", $bin) === false) out(['erro' => 'sem_permissao_gravar'], 500);
    out(['ok' => true, 'nome' => $nome]);

/* ======================= WHATSAPP — painel ======================= */
  case 'whats_estado':
    exigir_login();
    $robo = ler_json($F_ROBO, []);
    $online = !empty($robo['vistoEm']) && (time() - strtotime($robo['vistoEm'])) < 75;
    $fila = ler_json($F_FILA, []);
    $hist = ler_json($F_HIST, []);
    $cfg = config_atual();
    out([
      'robo' => ['online' => $online, 'estado' => $online ? ($robo['estado'] ?? 'desconhecido') : 'offline', 'qr' => $online ? ($robo['qr'] ?? null) : null,
                 'numero' => $robo['numero'] ?? '', 'nome' => $robo['nome'] ?? '', 'vistoEm' => $robo['vistoEm'] ?? null,
                 'versao' => $robo['versao'] ?? '', 'proximaRodada' => $robo['proximaRodada'] ?? null, 'enviadosHoje' => $robo['enviadosHoje'] ?? 0],
      'grupos' => $robo['grupos'] ?? [],
      'fila' => array_slice(array_reverse($fila), 0, 150),
      'historico' => array_slice(array_reverse($hist), 0, 300),
      'publicados' => ler_json($F_PUB, new stdClass()),
      'chaveCriada' => !empty($cfg['roboHash'])
    ]);

  case 'whats_gerar_chave':
    exigir_login();
    $k = bin2hex(random_bytes(24));
    $cfg = config_atual(); $cfg['roboHash'] = hash('sha256', $k); $cfg['roboChaveEm'] = date('c');
    gravar_json($F_CONFIG, $cfg);
    out(['ok' => true, 'chave' => $k, 'servidor' => base_url()]);

  case 'whats_enfileirar':
    exigir_login();
    $b = corpo();
    $ids = array_values(array_filter((array)($b['produtoIds'] ?? []), 'is_numeric'));
    $grupos = array_values(array_filter((array)($b['grupos'] ?? []), 'is_string'));
    $msg = trim((string)($b['mensagem'] ?? ''));
    if (!$grupos) out(['erro' => 'sem_grupos'], 400);
    if (!$ids && $msg === '') out(['erro' => 'nada_para_enviar'], 400);
    $quando = !empty($b['agendarPara']) ? date('c', strtotime($b['agendarPara'])) : date('c');
    $r = com_trava(function() use ($ids, $grupos, $msg, $quando) {
      global $F_FILA;
      $fila = ler_json($F_FILA, []); $novos = [];
      if ($msg !== '' && !$ids) { $novos[] = ['id' => bin2hex(random_bytes(6)), 'tipo' => 'mensagem', 'mensagem' => mb_substr($msg, 0, 4000), 'grupos' => $grupos, 'status' => 'pendente', 'criadoEm' => date('c'), 'agendadoPara' => $quando, 'origem' => 'manual'];
      } else {
        foreach ($ids as $i => $id) { $novos[] = ['id' => bin2hex(random_bytes(6)), 'tipo' => 'produto', 'produtoId' => (int)$id, 'mensagemExtra' => $msg, 'grupos' => $grupos, 'status' => 'pendente', 'criadoEm' => date('c'), 'agendadoPara' => $quando, 'origem' => 'manual'];
        }
      }
      $fila = array_merge($fila, $novos);
      if (count($fila) > 600) $fila = array_slice($fila, -600);
      gravar_json($F_FILA, $fila);
      return count($novos);
    });
    out(['ok' => true, 'adicionados' => $r]);

  case 'whats_cancelar':
    exigir_login();
    $id = (string)(corpo()['id'] ?? '');
    com_trava(function() use ($id) {
      global $F_FILA; $fila = ler_json($F_FILA, []);
      foreach ($fila as &$f) { if ($f['id'] === $id && $f['status'] === 'pendente') $f['status'] = 'cancelado'; }
      unset($f); gravar_json($F_FILA, $fila);
    });
    out(['ok' => true]);

  case 'whats_limpar_fila':
    exigir_login();
    com_trava(function() {
      global $F_FILA; $fila = ler_json($F_FILA, []);
      gravar_json($F_FILA, array_values(array_filter($fila, function($f){ return $f['status'] === 'pendente' || $f['status'] === 'enviando'; })));
    });
    out(['ok' => true]);

  case 'whats_comando':
    exigir_login();
    $c = (string)(corpo()['comando'] ?? '');
    if (!in_array($c, ['desconectar', 'reiniciar', 'atualizar_grupos', 'rodar_agora', 'pausar', 'retomar'], true)) out(['erro' => 'comando_invalido'], 400);
    com_trava(function() use ($c) { global $F_ROBO; $r = ler_json($F_ROBO, []); $r['comandos'] = array_values(array_unique(array_merge($r['comandos'] ?? [], [$c]))); gravar_json($F_ROBO, $r); });
    out(['ok' => true]);

  case 'whats_previa':
    exigir_login();
    $b = corpo(); $d = db()['dados'] ?? [];
    $p = null; foreach (($d['produtos'] ?? []) as $x) { if ((string)$x['id'] === (string)($b['produtoId'] ?? '')) $p = $x; }
    if (!$p) out(['erro' => 'produto_nao_encontrado'], 404);
    out(['texto' => texto_oferta($p, $d, $b['modelo'] ?? null), 'fotos' => array_slice(array_map('url_foto', $p['fotos'] ?? []), 0, 5)]);

/* ======================= WHATSAPP — robô local ======================= */
  case 'robo_status':
    exigir_robo();
    $b = corpo();
    $resp = com_trava(function() use ($b) {
      global $F_ROBO, $F_FILA;
      $r = ler_json($F_ROBO, []);
      $cmds = $r['comandos'] ?? [];
      $r['estado'] = substr((string)($b['estado'] ?? 'desconhecido'), 0, 30);
      $r['qr'] = (isset($b['qr']) && is_string($b['qr']) && strlen($b['qr']) < 60000) ? $b['qr'] : null;
      $r['numero'] = substr((string)($b['numero'] ?? ''), 0, 30);
      $r['nome'] = substr((string)($b['nome'] ?? ''), 0, 60);
      $r['versao'] = substr((string)($b['versao'] ?? ''), 0, 20);
      $r['proximaRodada'] = $b['proximaRodada'] ?? null;
      $r['enviadosHoje'] = (int)($b['enviadosHoje'] ?? 0);
      if (isset($b['grupos']) && is_array($b['grupos'])) {
        $r['grupos'] = array_slice(array_map(function($g){ return ['id' => (string)$g['id'], 'nome' => mb_substr((string)$g['nome'], 0, 100), 'participantes' => (int)($g['participantes'] ?? 0), 'admin' => !empty($g['admin']), 'soAdminsPostam' => !empty($g['soAdminsPostam'])]; }, $b['grupos']), 0, 300);
        $r['gruposEm'] = date('c');
      }
      $r['vistoEm'] = date('c');
      $r['comandos'] = [];
      gravar_json($F_ROBO, $r);
      $fila = ler_json($F_FILA, []);
      $pend = count(array_filter($fila, function($f){ return $f['status'] === 'pendente' && strtotime($f['agendadoPara'] ?? 'now') <= time(); }));
      return ['comandos' => $cmds, 'filaPendente' => $pend];
    });
    $d = db()['dados'] ?? [];
    $resp['config'] = $d['config']['whats'] ?? new stdClass();
    out($resp);

  case 'robo_fila':
    exigir_robo();
    $d = db()['dados'] ?? []; $prod = [];
    foreach (($d['produtos'] ?? []) as $p) $prod[(string)$p['id']] = $p;
    $itens = com_trava(function() use ($d, $prod) {
      global $F_FILA;
      $fila = ler_json($F_FILA, []); $out = [];
      foreach ($fila as &$f) {
        if ($f['status'] !== 'pendente' || strtotime($f['agendadoPara'] ?? 'now') > time()) continue;
        if (count($out) >= 5) break;
        if ($f['tipo'] === 'produto') {
          $p = $prod[(string)$f['produtoId']] ?? null;
          if (!$p) { $f['status'] = 'erro'; $f['erro'] = 'Peça não existe mais'; continue; }
          $stp = status_produto($p, pedidos_abertos_por_produto());
          if ($stp !== 'Disponivel') { $f['status'] = 'cancelado'; $f['erro'] = $stp === 'Vendido' ? 'Peça vendida antes da postagem' : 'Peça reservada ou inativa'; continue; }
          $pl = payload_robo($p, $d);
          if (!empty($f['mensagemExtra'])) $pl['texto'] = $f['mensagemExtra'] . "\n\n" . $pl['texto'];
        } else { $pl = ['produtoId' => null, 'nome' => 'Mensagem', 'texto' => $f['mensagem'], 'fotos' => []]; }
        $f['status'] = 'enviando'; $f['retiradoEm'] = date('c');
        $out[] = array_merge($pl, ['filaId' => $f['id'], 'grupos' => $f['grupos']]);
      }
      unset($f);
      // itens presos em "enviando" há mais de 15 min voltam para a fila
      foreach ($fila as &$f) { if ($f['status'] === 'enviando' && !empty($f['retiradoEm']) && time() - strtotime($f['retiradoEm']) > 900 && !in_array($f['id'], array_column($out, 'filaId'), true)) $f['status'] = 'pendente'; }
      unset($f);
      gravar_json($F_FILA, $fila);
      return $out;
    });
    out(['itens' => $itens]);

  case 'robo_proximas':
    exigir_robo();
    $n = max(1, min(10, (int)($_GET['n'] ?? 1)));
    $d = db()['dados'] ?? [];
    $cfgW = $d['config']['whats'] ?? [];
    $repetir = max(1, (int)($cfgW['repetirDias'] ?? 7));
    $pub = ler_json($F_PUB, []); $res = pedidos_abertos_por_produto();
    $cand = [];
    foreach (($d['produtos'] ?? []) as $p) {
      if (status_produto($p, $res) !== 'Disponivel') continue;
      if (isset($p['publicarWhatsapp']) && $p['publicarWhatsapp'] === false) continue;
      if (isset($p['canais']['whatsapp']) && $p['canais']['whatsapp'] === false) continue;
      if (empty($p['fotos'])) continue;
      $ult = $pub[(string)$p['id']]['em'] ?? ($p['publicadoWhatsappEm'] ?? null);
      if ($ult && (time() - strtotime($ult)) < $repetir * 86400) continue;
      $cand[] = ['p' => $p, 'ult' => $ult ? strtotime($ult) : 0];
    }
    usort($cand, function($a, $b){ if ($a['ult'] !== $b['ult']) return $a['ult'] - $b['ult']; return strcmp($b['p']['dataEntrada'] ?? '', $a['p']['dataEntrada'] ?? ''); });
    out(['itens' => array_map(function($c) use ($d){ return payload_robo($c['p'], $d); }, array_slice($cand, 0, $n))]);

  case 'robo_resultado':
    exigir_robo();
    $b = corpo();
    com_trava(function() use ($b) {
      global $F_FILA, $F_HIST, $F_PUB;
      $ok = !empty($b['ok']);
      if (!empty($b['filaId'])) {
        $fila = ler_json($F_FILA, []);
        foreach ($fila as &$f) { if ($f['id'] === $b['filaId']) { $f['status'] = $ok ? 'enviado' : 'erro'; $f['enviadoEm'] = date('c'); $f['erro'] = $ok ? null : mb_substr((string)($b['erro'] ?? ''), 0, 300); } }
        unset($f); gravar_json($F_FILA, $fila);
      }
      $hist = ler_json($F_HIST, []);
      $hist[] = ['em' => date('c'), 'produtoId' => $b['produtoId'] ?? null, 'nome' => mb_substr((string)($b['nome'] ?? ''), 0, 120), 'grupos' => array_slice((array)($b['grupos'] ?? []), 0, 50), 'gruposNomes' => array_slice((array)($b['gruposNomes'] ?? []), 0, 50), 'ok' => $ok, 'erro' => $ok ? null : mb_substr((string)($b['erro'] ?? ''), 0, 300), 'origem' => !empty($b['filaId']) ? 'manual' : 'automatico'];
      if (count($hist) > 3000) $hist = array_slice($hist, -3000);
      gravar_json($F_HIST, $hist);
      if ($ok && !empty($b['produtoId'])) {
        $pub = ler_json($F_PUB, []);
        $k = (string)$b['produtoId'];
        $pub[$k] = ['em' => date('c'), 'vezes' => (int)($pub[$k]['vezes'] ?? 0) + 1];
        gravar_json($F_PUB, $pub);
      }
    });
    out(['ok' => true]);

/* ======================= VITRINE PÚBLICA ======================= */
  case 'vitrine':
    header('Access-Control-Allow-Origin: *');
    $d = db()['dados'] ?? [];
    $marcas = marcas_mapa($d); $res = pedidos_abertos_por_produto(); $cl = cfg_loja($d);
    $lista = [];
    foreach (($d['produtos'] ?? []) as $p) {
      if (isset($p['canais']['site']) && $p['canais']['site'] === false) continue;
      $st = status_produto($p, $res);
      if ($st === 'Inativo' || empty($p['fotos'])) continue;
      if ($st === 'Vendido' && (time() - strtotime($p['vendidaEm'] ?? ($p['atualizadoEm'] ?? '2000-01-01'))) > max(0, (int)($d['config']['vendidaDias'] ?? 60)) * 86400) continue;
      $lista[] = produto_publico($p, $marcas, $res, $cl);
    }
    usort($lista, function($a, $b){ $o = ['Disponivel' => 0, 'Reservado' => 1, 'Vendido' => 2]; return ($o[$a['status']] - $o[$b['status']]) ?: strcmp($b['dataEntrada'], $a['dataEntrada']); });
    $cl['banner'] = !empty($d['config']['bannerFoto']) ? url_foto($d['config']['bannerFoto']) : null;
    $cl['bannerTitulo'] = $d['config']['bannerTitulo'] ?? '';
    $cl['categorias'] = array_values(array_unique(array_filter(array_column($lista, 'categoria'))));
    header('Cache-Control: public, max-age=30');
    echo json_encode(['loja' => $cl, 'produtos' => $lista], JSON_UNESCAPED_UNICODE); exit;

  case 'pedido_criar':
    $lim = ler_json($F_LIMITE, []); $i = ip(); $agora = time();
    $lim[$i] = array_values(array_filter($lim[$i] ?? [], function($t) use ($agora){ return $agora - $t < 3600; }));
    if (count($lim[$i]) >= 8) out(['erro' => 'muitos_pedidos'], 429);
    $b = corpo();
    $cli = $b['cliente'] ?? [];
    $nome = trim(mb_substr((string)($cli['nome'] ?? ''), 0, 80));
    $tel = preg_replace('/\D/', '', (string)($cli['whatsapp'] ?? ''));
    if (mb_strlen($nome) < 2 || strlen($tel) < 10) out(['erro' => 'dados_cliente'], 400);
    $ids = array_slice(array_values(array_unique(array_map('strval', (array)($b['itens'] ?? [])))), 0, 30);
    if (!$ids) out(['erro' => 'sacola_vazia'], 400);
    $r = com_trava(function() use ($ids, $b, $nome, $tel, $cli) {
      global $F_PEDIDOS;
      $d = db()['dados'] ?? []; $res = pedidos_abertos_por_produto(); $marcas = marcas_mapa($d); $cl = cfg_loja($d);
      $prod = []; foreach (($d['produtos'] ?? []) as $p) $prod[(string)$p['id']] = $p;
      $itens = []; $indisp = [];
      foreach ($ids as $id) {
        $p = $prod[$id] ?? null;
        if (!$p || status_produto($p, $res) !== 'Disponivel') { $indisp[] = $p ? $p['nome'] : $id; continue; }
        $itens[] = ['id' => $p['id'], 'nome' => $p['nome'], 'sku' => $p['sku'] ?? ($p['codigo'] ?? ''), 'tamanho' => $p['variacoes'] ?? '', 'preco' => preco_final($p), 'foto' => !empty($p['fotos'][0]) ? url_foto($p['fotos'][0]) : null];
      }
      if ($indisp) return ['indisp' => $indisp];
      $peds = ler_json($F_PEDIDOS, []);
      $num = 1001 + count($peds);
      $pag = in_array($b['pagamento'] ?? '', ['pix', 'cartao', 'combinar'], true) ? $b['pagamento'] : 'combinar';
      $sub = array_sum(array_column($itens, 'preco'));
      $total = $pag === 'pix' ? round($sub * (1 - $cl['descontoPix'] / 100), 2) : $sub;
      $ped = ['id' => bin2hex(random_bytes(6)), 'numero' => $num, 'criadoEm' => date('c'), 'status' => 'novo',
              'cliente' => ['nome' => $nome, 'whatsapp' => $tel, 'cidade' => mb_substr((string)($cli['cidade'] ?? ''), 0, 60), 'cep' => preg_replace('/\D/', '', (string)($cli['cep'] ?? ''))],
              'entrega' => ($b['entrega'] ?? '') === 'envio' ? 'envio' : 'retirada', 'pagamento' => $pag,
              'obs' => mb_substr((string)($b['obs'] ?? ''), 0, 500), 'itens' => $itens, 'subtotal' => $sub, 'total' => $total];
      $peds[] = $ped; gravar_json($F_PEDIDOS, $peds);
      return ['pedido' => $ped, 'loja' => $cl];
    });
    if (isset($r['indisp'])) out(['erro' => 'indisponivel', 'pecas' => $r['indisp']], 409);
    $lim[$i][] = $agora; gravar_json($F_LIMITE, $lim);
    out(['ok' => true, 'numero' => $r['pedido']['numero'], 'total' => $r['pedido']['total'], 'whatsapp' => $r['loja']['whatsapp'], 'chavePix' => $r['loja']['chavePix']]);

  case 'pedidos':
    exigir_login();
    out(['pedidos' => array_reverse(ler_json($F_PEDIDOS, []))]);

  case 'pedido_atualizar':
    exigir_login();
    $b = corpo();
    $st = (string)($b['status'] ?? '');
    if (!in_array($st, ['novo', 'aguardando_pagamento', 'pago', 'separando', 'enviado', 'concluido', 'cancelado'], true)) out(['erro' => 'status_invalido'], 400);
    com_trava(function() use ($b, $st) {
      global $F_PEDIDOS;
      $peds = ler_json($F_PEDIDOS, []);
      foreach ($peds as &$p) { if ($p['id'] === ($b['id'] ?? '')) { $p['status'] = $st; $p['atualizadoEm'] = date('c'); if (isset($b['vendaId'])) $p['vendaId'] = $b['vendaId']; if (isset($b['nota'])) $p['nota'] = mb_substr((string)$b['nota'], 0, 500); } }
      unset($p); gravar_json($F_PEDIDOS, $peds);
    });
    out(['ok' => true]);

/* ======================= FEEDS ======================= */
  case 'feed':
    // lista para integrações (exige login ou chave do robô)
    if (!autenticado() && !robo_autenticado()) out(['erro' => 'nao_autenticado'], 401);
    $d = db()['dados'] ?? []; $marcas = marcas_mapa($d); $res = pedidos_abertos_por_produto(); $cl = cfg_loja($d);
    $todos = isset($_GET['todos']); $lista = [];
    foreach (($d['produtos'] ?? []) as $p) { $pp = produto_publico($p, $marcas, $res, $cl); if ($todos || $pp['status'] === 'Disponivel') $lista[] = $pp; }
    out(['total' => count($lista), 'produtos' => $lista]);

  case 'feed_meta':
    // catálogo para Instagram/Facebook (Commerce Manager) — CSV público
    $d = db()['dados'] ?? []; $marcas = marcas_mapa($d); $res = pedidos_abertos_por_produto(); $cl = cfg_loja($d);
    header('Content-Type: text/csv; charset=utf-8');
    header('Cache-Control: public, max-age=600');
    $o = fopen('php://output', 'w');
    fputcsv($o, ['id', 'title', 'description', 'availability', 'condition', 'price', 'sale_price', 'link', 'image_link', 'additional_image_link', 'brand', 'size', 'color', 'product_type']);
    foreach (($d['produtos'] ?? []) as $p) {
      if (empty($p['fotos']) || (isset($p['canais']['site']) && $p['canais']['site'] === false)) continue;
      $pp = produto_publico($p, $marcas, $res, $cl);
      if ($pp['status'] === 'Inativo') continue;
      fputcsv($o, [$pp['sku'] ?: $pp['id'], mb_substr($pp['nome'], 0, 150), mb_substr($pp['descricao'] ?: $pp['nome'], 0, 5000),
        $pp['status'] === 'Disponivel' ? 'in stock' : 'out of stock', 'used', number_format($pp['preco'], 2, '.', '') . ' BRL',
        $pp['precoPromocional'] ? number_format($pp['precoPromocional'], 2, '.', '') . ' BRL' : '',
        base_url() . '/loja/#p' . $pp['id'], $pp['fotos'][0], implode(',', array_slice($pp['fotos'], 1, 10)),
        $pp['marca'] ?: $cl['loja'], $pp['tamanho'], $pp['cor'], $pp['categoria']]);
    }
    fclose($o); exit;

  default:
    out(['erro' => 'acao_desconhecida'], 404);
}
