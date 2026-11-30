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
/** The languages of a list ("fr,en", or the browser's "fr-FR,fr;q=0.9,en;q=0.8")
 * that the dictionary has, once each, without Esperanto, searched first */
function lingvoj_de(string $listo, array $lingvoj): array
{
    $kodoj = [];
    foreach (explode(',', $listo) as $ero) {
        $kodo = strtolower(trim(explode('-', explode(';', $ero)[0])[0]));
        if ($kodo !== 'eo' && isset($lingvoj[$kodo]) && !in_array($kodo, $kodoj, true))
            $kodoj[] = $kodo;
    }
    return array_slice($kodoj, 0, 5);
}

/* The reader's languages, the search's tabs after Esperanto: those of the
 * settings (serco.js sends them), else the browser's, else English */
$miaj = lingvoj_de((string)($_GET['l'] ?? ''), $lingvoj)
    ?: lingvoj_de((string)($_SERVER['HTTP_ACCEPT_LANGUAGE'] ?? ''), $lingvoj)
    ?: (isset($lingvoj['en']) ? ['en'] : []);
/* Only the results, for the search as one types (serco.js) */
$parto = isset($_GET['parto']);
/* The tab the reader chose: its language is searched first, then the
 * others, as in the app (its searchOrder) */
$nur = isset($_GET['en'], $lingvoj[$_GET['en']]) ? (string)$_GET['en'] : null;
/* A tab chosen is one of the tabs, even out of the reader's languages */
if ($nur !== null && $nur !== 'eo' && !in_array($nur, $miaj, true))
    $miaj[] = $nur;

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

    $sxirmita = addcslashes($serco, '%_\\');
    /* The word itself first, then its senses with a qualifier, "raison
     * (cause)", as the app; then the longer words */
    $peto = $db->prepare($elekto . 'v.vorto LIKE ?
        ORDER BY v.vorto = ? DESC, v.vorto LIKE ? DESC, v.ekzemplo, CHAR_LENGTH(v.vorto), v.vorto, v.rango LIMIT ' . PLEJ_MULTE);
    $peto->execute([$lingvo, $sxirmita . '%', $serco, $sxirmita . ' (%']);
    $trovitaj = $peto->fetchAll(PDO::FETCH_ASSOC);
    $GLOBALS['plenaj'] = count($trovitaj) >= PLEJ_MULTE;
    $komencantaj = array_values(array_filter($trovitaj, $akcentoj));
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

/** The word as searched in a language, as the app does (searchFilter):
 * the x-system in Esperanto only ("deux" isn't "deŭ"); the curly
 * apostrophe as the straight one, and the non-breaking spaces as spaces */
function serco_en(string $serco, string $lingvo): string
{
    $serco = strtr($serco, ['’' => "'", "\u{00A0}" => ' ', "\u{202F}" => ' ']);
    return $lingvo === 'eo' ? sen_x($serco) : $serco;
}

$trovita = null;
$rezultoj = [];
$eraro = null;
$plenaj = false;
/* The languages searched, for the page without results */
$provitaj = [];
if ($serco !== '') {
    $serco = mb_substr($serco, 0, 100);
    try {
        $agordo = require __DIR__ . '/config.php';
        $db = new PDO($agordo['dsn'], $agordo['uzanto'], $agordo['pasvorto'], [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_EMULATE_PREPARES => false,
        ]);
        $ordo = ['eo', ...$miaj];
        if ($nur !== null)
            $ordo = [$nur, ...array_values(array_diff($ordo, [$nur]))];
        foreach ($ordo as $lingvo) {
            $provitaj[] = $lingvo;
            $rezultoj = sercxi($db, $lingvo, serco_en($serco, $lingvo));
            if ($rezultoj) {
                $trovita = $lingvo;
                break;
            }
        }
    } catch (Throwable $e) {
        error_log('Bona vortaro: ' . $e->getMessage());
        $eraro = 'La serĉo ne funkcias nun. Bonvolu reprovi poste.';
    }
}

function ligilo(string $serco, array $miaj, ?string $en): string
{
    $parametroj = ['q' => $serco, 'l' => implode(',', $miaj)];
    if ($en !== null)
        $parametroj['en'] = $en;
    return '?' . http_build_query($parametroj);
}
if ($parto)
    header('Content-Type: text/html; charset=utf-8');
/* The tab that is shown as chosen, as in the app: the one the reader
 * chose, else Esperanto, wherever the results come from */
$langeto = $nur ?? 'eo';
$nomo_de = fn(string $lingvo) => $lingvo === 'eo' ? 'Esperanto' : $lingvoj[$lingvo];
?>
<?php if (!$parto): ?>
<!doctype html>
<html lang="eo">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title><?= $serco !== '' ? h($serco) . ' – ' : '' ?>Bona vortaro</title>
<meta name="description" content="Bona vortaro: vortaro de Esperanto, kun difinoj, ekzemploj kaj tradukoj, laŭ Reta Vortaro. La retejo de la samnoma Android-apo.">
<meta property="og:title" content="Bona vortaro">
<meta property="og:description" content="Vortaro de Esperanto, kun difinoj, ekzemploj kaj tradukoj, laŭ Reta Vortaro.">
<link rel="icon" href="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'%3E%3Cpath fill='%230f7a35' d='M12 1.5l3.1 7.1 7.7.7-5.8 5.1 1.7 7.6L12 18l-6.7 4 1.7-7.6-5.8-5.1 7.7-.7z'/%3E%3C/svg%3E">
<link rel="preload" href="tiparoj/noto-serif-latin-normal.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="stilo.css">
<script>(function(){var c=document.documentElement.classList;c.add('js');try{var a=JSON.parse(localStorage.getItem('bonavortaro-agordoj')||'{}');if(a.deveno===false)c.add('sen-deveno');if(a.fontoj===false)c.add('sen-fontoj')}catch(e){}})()</script>
<script src="serco.js" defer></script>
</head>
<body>
<p class="marko"><a class="nomo" href="./">Bona vortaro<span class="stelo" aria-hidden="true">★</span></a><a class="lau" href="https://reta-vortaro.de/">laŭ Reta Vortaro</a></p>
<header class="supro">
<div class="serco-linio"><form class="serco" id="serco" action="./" method="get" role="search"><svg class="lupeo" viewBox="0 0 24 24" aria-hidden="true"><path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/></svg><input type="search" name="q" value="<?= h($serco) ?>" placeholder="Serĉi vorton…" aria-label="Serĉi vorton" autocomplete="off" spellcheck="false"<?= $serco === '' ? ' autofocus' : '' ?>><button type="button" class="vakigi" aria-label="Vakigi"<?= $serco === '' ? ' hidden' : '' ?>>×</button></form><button type="button" class="agordoj-butono" aria-label="Agordoj" title="Agordoj" hidden><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19.14 12.94c.04-.3.06-.61.06-.94s-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87a.47.47 0 0 0 .12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32a.47.47 0 0 0-.12-.61l-2.01-1.58zM12 15.6A3.6 3.6 0 1 1 12 8.4a3.6 3.6 0 0 1 0 7.2z"/></svg></button></div>
</header>
<main>
<?php endif ?>
<?php if ($serco !== ''): ?>
<nav class="langetoj" aria-label="Lingvo de la serĉo">
<?php foreach (['eo', ...$miaj] as $lingvo): ?>
<?php if ($lingvo === $langeto): ?><strong title="<?= h($lingvoj[$lingvo]) ?>" aria-current="true"><?= h(strtoupper($lingvo)) ?></strong><?php else: ?><a href="<?= h(ligilo($serco, $miaj, $lingvo)) ?>" title="<?= h($lingvoj[$lingvo]) ?>"><?= h(strtoupper($lingvo)) ?></a><?php endif ?>
<?php endforeach ?>
<button type="button" class="langeto-plus" aria-label="Aldoni lingvon" title="Aldoni lingvon" hidden>+</button>
</nav>
<?php endif ?>
<?php if ($serco === ''): ?>
<div class="hejmo">
<p class="enkonduko">Vortaro de Esperanto, kun difinoj, ekzemploj kaj tradukoj, laŭ <a href="https://reta-vortaro.de">Reta Vortaro</a>. Serĉu vorton en Esperanto aŭ en via lingvo: la rezultoj aperas dum vi tajpas.</p>
<p class="provu">Provu: <a href="?q=hundo">hundo</a> · <a href="?q=%C4%89evalojn">ĉevalojn</a> · <a href="?q=raison&amp;l=fr">raison</a> · <a href="?q=sxipo">sxipo</a></p>
<p class="enkonduko">Bona vortaro ekzistas ankaŭ kiel <a href="https://github.com/kotchwane/bona-vortaro">Android-apo</a>, kiu funkcias sen interreto.</p>
</div>
<?php elseif ($eraro !== null): ?>
<p class="averto"><?= h($eraro) ?></p>
<?php elseif (!$rezultoj): ?>
<p class="averto">Neniu rezulto por «<?= h($serco) ?>» en <?= h(implode(', ', array_map($nomo_de, $provitaj))) ?>.</p>
<p class="konsilo">Kontrolu la literumon, aŭ provu pli mallongan vorton: la serĉo trovas la vortojn, kiuj komenciĝas per ĝi. Por la ĉapelitaj literoj, vi povas tajpi <i>cx</i>, <i>gx</i>, <i>ux</i>… La lingvojn de la serĉo vi elektas en la agordoj.</p>
<?php else: ?>
<?php if ($trovita !== $provitaj[0]): ?>
<p class="konsilo alia-lingvo">Neniu vorto troviĝis en <?= h($nomo_de($provitaj[0])) ?>, jen vortoj en <?= h($nomo_de($trovita)) ?>.</p>
<?php endif ?>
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
<?php if ($plenaj): ?>
<p class="konsilo">Jen la unuaj rezultoj: tajpu pli por trovi la aliajn.</p>
<?php endif ?>
<?php endif ?>
<?php if (!$parto): ?>
</main>
<footer class="piedo">
<p><a href="./">Bona vortaro</a> estas la retejo de la samnoma Android-apo, kun la artikoloj de <a href="https://reta-vortaro.de/">Reta Vortaro</a> (GPL 2). La devenoj de la vortoj: <a href="https://archive.org/details/EsperantoEtymologicalDictionary">Rajki</a> (CC0) kaj <a href="https://eo.wiktionary.org/">Vikivortaro</a> (<a href="https://creativecommons.org/licenses/by-sa/4.0/deed.eo">CC BY-SA 4.0</a>). <a href="https://github.com/kotchwane/bona-vortaro">Fontkodo kaj la apo</a>.</p>
</footer>
</body>
</html>
<?php endif ?>
