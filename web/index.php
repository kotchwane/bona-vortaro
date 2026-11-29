<?php
/*
 * Bona vortaro - an Esperanto dictionary for Android, based on PReVo
 * Copyright (C) 2026  kotchwane
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; version 2 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

/*
 * The search of the website: the index the export wrote (vortaro.sql) in
 * MariaDB, the pages of the articles in vortoj/. As the app does, it
 * searches Esperanto first, then the reader's language; in Esperanto, a
 * word with its endings finds its root form ("hundojn": hundo).
 */
declare(strict_types=1);

const PLEJ_MULTE = 60;

/** @var array<string, string> $lingvoj */
$lingvoj = require __DIR__ . '/lingvoj.php';

$serco = trim((string)($_GET['q'] ?? ''));
$alia = (string)($_GET['l'] ?? 'fr');
if ($alia === 'eo' || !isset($lingvoj[$alia]))
    $alia = isset($lingvoj['fr']) ? 'fr' : (string)array_key_last($lingvoj);
/* Only the results, for the search as one types (serco.js) */
$parto = isset($_GET['parto']);
/* A language asked for: no other is tried */
$nur = isset($_GET['en'], $lingvoj[$_GET['en']]) ? (string)$_GET['en'] : null;

function h(string $teksto): string
{
    return htmlspecialchars($teksto, ENT_QUOTES | ENT_HTML5, 'UTF-8');
}

/** The x-system: "cx" is "ĉ" */
function sen_x(string $teksto): string
{
    return strtr($teksto, [
        'cx' => 'ĉ', 'gx' => 'ĝ', 'hx' => 'ĥ', 'jx' => 'ĵ', 'sx' => 'ŝ', 'ux' => 'ŭ',
        'Cx' => 'Ĉ', 'Gx' => 'Ĝ', 'Hx' => 'Ĥ', 'Jx' => 'Ĵ', 'Sx' => 'Ŝ', 'Ux' => 'Ŭ',
        'CX' => 'Ĉ', 'GX' => 'Ĝ', 'HX' => 'Ĥ', 'JX' => 'Ĵ', 'SX' => 'Ŝ', 'UX' => 'Ŭ',
    ]);
}

/** The root forms an Esperanto word may be of: "hundojn" → "hundo",
 * "iras" → "iri" */
function radikaj_formoj(string $vorto): array
{
    $formoj = [];
    if (preg_match('/^(.+?)([oae])(j?)(n?)$/u', $vorto, $m) && ($m[3] !== '' || $m[4] !== ''))
        $formoj[] = $m[1] . $m[2];
    if (preg_match('/^(.+)(as|is|os|us|u)$/u', $vorto, $m))
        $formoj[] = $m[1] . 'i';
    return $formoj;
}

/* The same letters, written the same way; without the intl extension, as
 * they are */
function nfc(string $teksto): string
{
    return class_exists('Normalizer') ? (string)Normalizer::normalize($teksto) : $teksto;
}

/** Whether [vorto] starts as [serco] does, its accents too: the base
 * finds "ĉevalo" for "cevalo", but "ĉiu" mustn't find "cii". As the app,
 * a letter typed without an accent finds it with one, not the reverse. */
function akcentoj_kongruas(string $serco, string $vorto): bool
{
    $serco = mb_strtolower(nfc($serco), 'UTF-8');
    $vorto = mb_strtolower(nfc($vorto), 'UTF-8');
    $longo = mb_strlen($serco, 'UTF-8');
    for ($i = 0; $i < $longo; $i++) {
        $litero = mb_substr($serco, $i, 1, 'UTF-8');
        if (strlen($litero) > 1 && $litero !== mb_substr($vorto, $i, 1, 'UTF-8'))
            return false;
    }
    return true;
}

/** The entries of a language that start with [serco]: those that are it
 * first, then, in Esperanto, the root forms of the word ("hundojn":
 * hundo), then the others, the shortest first */
function sercxi(PDO $db, string $lingvo, string $serco): array
{
    $elekto = 'SELECT v.vorto, v.ekzemplo, a.dosiero, v.sekcio, s.vorto AS eo, s.difino
        FROM vortoj v
        JOIN artikoloj a ON a.numero = v.artikolo
        LEFT JOIN sekcioj s ON s.artikolo = v.artikolo AND s.sekcio = v.sekcio
        WHERE v.lingvo = ? AND ';
    $akcentoj = fn($r) => akcentoj_kongruas($serco, $r['vorto']);

    $prefikso = addcslashes($serco, '%_\\') . '%';
    $peto = $db->prepare($elekto . 'v.vorto LIKE ?
        ORDER BY v.vorto = ? DESC, v.ekzemplo, CHAR_LENGTH(v.vorto), v.vorto, v.rango LIMIT ' . PLEJ_MULTE);
    $peto->execute([$lingvo, $prefikso, $serco]);
    $komencantaj = array_values(array_filter($peto->fetchAll(PDO::FETCH_ASSOC), $akcentoj));
    $samaj = array_filter($komencantaj, fn($r) => mb_strlen($r['vorto'], 'UTF-8') === mb_strlen($serco, 'UTF-8'));

    $radikaj = [];
    if ($lingvo === 'eo') {
        foreach (radikaj_formoj($serco) as $formo) {
            $peto = $db->prepare($elekto . 'v.vorto = ? ORDER BY v.ekzemplo, v.vorto, v.rango LIMIT ' . PLEJ_MULTE);
            $peto->execute([$lingvo, $formo]);
            $kongruaj = array_filter($peto->fetchAll(PDO::FETCH_ASSOC), fn($r) => akcentoj_kongruas($formo, $r['vorto']));
            array_push($radikaj, ...$kongruaj);
        }
    }

    /* Once each */
    $viditaj = [];
    return array_values(array_filter(array_merge($samaj, $radikaj, $komencantaj), function ($r) use (&$viditaj) {
        $sxlosilo = $r['vorto'] . '|' . $r['dosiero'] . '|' . $r['sekcio'];
        if (isset($viditaj[$sxlosilo]))
            return false;
        $viditaj[$sxlosilo] = true;
        return true;
    }));
}

$trovita = null;
$rezultoj = [];
$eraro = null;
if ($serco !== '') {
    $serco = sen_x(mb_substr($serco, 0, 100));
    try {
        $agordo = require __DIR__ . '/config.php';
        $db = new PDO($agordo['dsn'], $agordo['uzanto'], $agordo['pasvorto'], [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_EMULATE_PREPARES => false,
        ]);
        foreach ($nur !== null ? [$nur] : ['eo', $alia] as $lingvo) {
            $rezultoj = sercxi($db, $lingvo, $serco);
            $trovita = $lingvo;
            if ($rezultoj)
                break;
        }
    } catch (Throwable $e) {
        error_log('Bona vortaro: ' . $e->getMessage());
        $eraro = 'La serĉo ne funkcias nun. Bonvolu reprovi poste.';
    }
}

function ligilo(string $serco, string $alia, ?string $en): string
{
    $parametroj = ['q' => $serco, 'l' => $alia];
    if ($en !== null)
        $parametroj['en'] = $en;
    return '?' . http_build_query($parametroj);
}
if ($parto)
    header('Content-Type: text/html; charset=utf-8');
/* The tab that is shown as chosen: the language the results are in */
$langeto = $trovita ?? 'eo';
?>
<?php if (!$parto): ?>
<!doctype html>
<html lang="eo">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title><?= $serco !== '' ? h($serco) . ' – ' : '' ?>Bona vortaro</title>
<link rel="stylesheet" href="stilo.css">
<script>document.documentElement.classList.add('js')</script>
<script src="serco.js" defer></script>
</head>
<body>
<header class="supro">
<p class="marko"><a class="nomo" href="./">Bona vortaro<span class="stelo" aria-hidden="true">★</span></a><span class="lau">laŭ Reta Vortaro</span></p>
<form class="serco" id="serco" action="./" method="get" role="search"><svg class="lupeo" viewBox="0 0 24 24" aria-hidden="true"><path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/></svg><input type="search" name="q" value="<?= h($serco) ?>" placeholder="Serĉi vorton…" aria-label="Serĉi vorton" autocomplete="off" spellcheck="false"<?= $serco === '' ? ' autofocus' : '' ?>><button type="button" class="vakigi" aria-label="Vakigi"<?= $serco === '' ? ' hidden' : '' ?>>×</button></form>
</header>
<main>
<?php endif ?>
<nav class="langetoj" aria-label="Lingvo de la serĉo">
<?php foreach (array_unique(['eo', $alia]) as $lingvo): ?>
<?php if ($lingvo === $langeto): ?><strong title="<?= h($lingvoj[$lingvo]) ?>"><?= h(strtoupper($lingvo)) ?></strong><?php else: ?><a href="<?= h(ligilo($serco, $alia, $lingvo)) ?>" title="<?= h($lingvoj[$lingvo]) ?>"><?= h(strtoupper($lingvo)) ?></a><?php endif ?>
<?php endforeach ?>
<select name="l" form="serco" aria-label="Via lingvo">
<?php foreach ($lingvoj as $kodo => $nomo): if ($kodo === 'eo') continue; ?>
<option value="<?= h($kodo) ?>"<?= $kodo === $alia ? ' selected' : '' ?>><?= h($nomo) ?></option>
<?php endforeach ?>
</select>
</nav>
<?php if ($serco === ''): ?>
<p class="enkonduko">Serĉu vorton en Esperanto aŭ en via lingvo. La artikoloj venas el <a href="https://reta-vortaro.de">Reta Vortaro</a>.</p>
<?php elseif ($eraro !== null): ?>
<p class="averto"><?= h($eraro) ?></p>
<?php elseif (!$rezultoj): ?>
<p class="averto">Neniu rezulto por «<?= h($serco) ?>».</p>
<?php else: ?>
<ul class="rezultoj">
<?php foreach ($rezultoj as $r): ?>
<li><a href="vortoj/<?= h($r['dosiero']) ?>.html#s<?= (int)$r['sekcio'] ?>">
<?php if ($trovita === 'eo'): ?>
<span class="linio"><b><?= h($r['vorto']) ?></b></span>
<?php if ($r['ekzemplo'] && $r['eo'] !== null): ?><span class="difino">ekzemplo ĉe <b><?= h($r['eo']) ?></b></span><?php elseif (!empty($r['difino'])): ?><span class="difino"><?= h($r['difino']) ?></span><?php endif ?>
<?php else: ?>
<span class="linio" lang="<?= h($trovita) ?>"><?= h($r['vorto']) ?><?php if ($r['eo'] !== null): ?> <span class="sago">→</span> <b lang="eo"><?= h($r['eo']) ?></b><?php endif ?></span>
<?php if (!empty($r['difino'])): ?><span class="difino"><?= h($r['difino']) ?></span><?php endif ?>
<?php endif ?>
</a></li>
<?php endforeach ?>
</ul>
<?php endif ?>
<?php if (!$parto): ?>
</main>
</body>
</html>
<?php endif ?>
