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

require __DIR__ . '/komuna.php';
sekurecaj_kapoj();
/* Checked again at each visit; the page depends on the browser's
 * languages when the address doesn't give them */
header('Cache-Control: no-cache');
header('Vary: Accept-Language');

const PLEJ_MULTE = 128;

/** @var array<string, string> $lingvoj */
$lingvoj = require __DIR__ . '/lingvoj.php';

$serco = trim(parametro('q'));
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
$miaj = lingvoj_de(parametro('l'), $lingvoj)
    ?: lingvoj_de((string)($_SERVER['HTTP_ACCEPT_LANGUAGE'] ?? ''), $lingvoj)
    ?: (isset($lingvoj['en']) ? ['en'] : []);
/* Only the results, for the search as one types (serco.js) */
$parto = isset($_GET['parto']);
/* The tab the reader chose: its language is searched first, then the
 * others, as in the app (its searchOrder) */
$nur = isset($lingvoj[parametro('en')]) ? parametro('en') : null;
/* A tab chosen is one of the tabs, even out of the reader's languages */
if ($nur !== null && $nur !== 'eo' && !in_array($nur, $miaj, true))
    $miaj[] = $nur;

/** The page of a result's article, at its word; at its top for its first
 * word, with the article's title and its list of words */
function artikolo(array $r): string
{
    $pagxo = 'vortoj/' . $r['dosiero'] . '.html';
    return (int)$r['sekcio'] === (int)$r['unua'] ? $pagxo : $pagxo . '#s' . (int)$r['sekcio'];
}

/** "a, b kaj c" */
function kaj_listo(array $vortoj): string
{
    if (count($vortoj) < 2)
        return implode('', $vortoj);
    return implode(', ', array_slice($vortoj, 0, -1)) . ' kaj ' . end($vortoj);
}

/* "Esperanto, la franca kaj la angla": the languages of a search, as said */
function listo_de_lingvoj(array $nomoj): string
{
    $nomoj = array_map(fn($nomo) => $nomo === 'Esperanto' ? $nomo : 'la ' . $nomo, array_values($nomoj));
    $lasta = array_pop($nomoj);
    return $nomoj ? implode(', ', $nomoj) . ' kaj ' . $lasta : (string) $lasta;
}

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

/** The forms under which an Esperanto word may be in the dictionary,
 * the likeliest first, as the app (WordLookup.candidates): the word, then
 * without the plural and the accusative, its infinitive if it is a verb,
 * its root with each ending, and the verb of a participle */
function kandidatoj(string $vorto): array
{
    $formoj = [$vorto];
    $longo = mb_strlen($vorto, 'UTF-8');
    $nuda = $vorto;
    if (str_ends_with($vorto, 'jn') && $longo > 3)
        $nuda = mb_substr($vorto, 0, -2, 'UTF-8');
    elseif ((str_ends_with($vorto, 'j') || str_ends_with($vorto, 'n')) && $longo > 2)
        $nuda = mb_substr($vorto, 0, -1, 'UTF-8');
    $formoj[] = $nuda;
    $nuda_longo = mb_strlen($nuda, 'UTF-8');
    foreach (['as', 'is', 'os', 'us', 'u'] as $fino)
        if (str_ends_with($nuda, $fino) && $nuda_longo > strlen($fino) + 1) {
            $formoj[] = mb_substr($nuda, 0, -strlen($fino), 'UTF-8') . 'i';
            break;
        }
    foreach (['o', 'a', 'e', 'i'] as $fino)
        if (str_ends_with($nuda, $fino) && $nuda_longo > 2) {
            $radiko = mb_substr($nuda, 0, -1, 'UTF-8');
            foreach (['o', 'a', 'e', 'i'] as $alia)
                $formoj[] = $radiko . $alia;
            foreach (['ant', 'int', 'ont', 'at', 'it', 'ot'] as $participo)
                if (str_ends_with($radiko, $participo) && mb_strlen($radiko, 'UTF-8') > strlen($participo) + 1) {
                    $formoj[] = mb_substr($radiko, 0, -strlen($participo), 'UTF-8') . 'i';
                    break;
                }
            break;
        }
    return array_values(array_unique($formoj));
}

/* A word with an ending, as the app sees it (INFLECTED): its root forms
 * come first when it isn't itself in the dictionary */
const FLEKSITA = '/^\p{L}{2,}([oae]j?n|[oa]j|(a|i|o|u)s|u|[oae])$/u';
const PRONOMOJ = ['min', 'vin', 'lin', 'ŝin', 'ĝin', 'sin', 'nin', 'ilin', 'onin'];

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

/**
 * The entries of a language filed under a key that starts with [serco],
 * in the order of the app's search, which the export computed (ordo):
 * "comprendre", its senses, "se comprendre", then "comprendre à moitié";
 * among them, as in the app, the words that only Vikivortaro has, or that
 * it translates otherwise. In Esperanto, a word with an ending that isn't
 * itself in the dictionary has its root forms first ("hundojn": hundo).
 */
function sercxi(PDO $db, string $lingvo, string $serco): array
{
    $elekto = 'SELECT "revo" AS fonto, v.sxlosilo, v.faldita, v.vorto, v.ekzemplo, v.rango, v.ordo, a.dosiero, a.radiko, a.unua, v.sekcio, s.vorto AS eo, s.difino
        FROM vortoj v
        JOIN artikoloj a ON a.numero = v.artikolo
        LEFT JOIN sekcioj s ON s.artikolo = v.artikolo AND s.sekcio = v.sekcio
        WHERE v.lingvo = ? AND ';
    $prefikso = addcslashes($serco, '%_\\') . '%';
    /* More than shown: those whose accents differ from the typed ones go */
    /* The letters typed as two too, as the app: "oe" finds "œ", "Strasse"
     * Straße, "Mueller" Müller */
    $falda = strtr(mb_strtolower($serco, 'UTF-8'), ['œ' => 'oe', 'æ' => 'ae', 'ü' => 'ue', 'ä' => 'ae', 'ö' => 'oe', 'ß' => 'ss']);
    $faldita = addcslashes($falda, '%_\\') . '%';
    $peto = $db->prepare($elekto . '(v.sxlosilo LIKE ? OR v.faldita LIKE ?) ORDER BY v.ordo LIMIT ' . (3 * PLEJ_MULTE));
    $peto->execute([$lingvo, $prefikso, $faldita]);
    $trovitaj = $peto->fetchAll(PDO::FETCH_ASSOC);
    $GLOBALS['plenaj'] = count($trovitaj) >= 3 * PLEJ_MULTE;
    /* As the app: its first entries, then each once (it stops at its
     * limit before leaving out the double ones) */
    $kongruaj = array_values(array_filter($trovitaj, fn($r) => akcentoj_kongruas($serco, $r['sxlosilo']) ||
        ($r['faldita'] !== null && akcentoj_kongruas($falda, $r['faldita']))));
    $plena = count($kongruaj) >= PLEJ_MULTE;
    $komencantaj = array_slice($kongruaj, 0, PLEJ_MULTE);
    $viki = vikivortaro($db, $lingvo, $serco, $prefikso);
    $listo = $lingvo === 'eo' ? bona_lingvo($db, $serco, $prefikso) : [];

    /* As the app (inflected): the entries of the likeliest other form of
     * a word with an ending that is in no dictionary, "hundojn" hundo,
     * "iras" iri; a short form only if it is the word with a plural or an
     * accusative, or of a root ("pro" isn't "prosperas"); else Vikivortaro's */
    $radikaj = [];
    $tajpita = mb_strtolower($serco, 'UTF-8');
    $ekzakta = (bool)array_filter(array_merge($komencantaj, $viki, $listo), fn($r) => mb_strtolower($r['vorto'], 'UTF-8') === $tajpita);
    /* A word only the list proposes, typed in full: what instead of */
    if ($lingvo === 'eo' && !$ekzakta)
        $GLOBALS['propono'] = propono($db, trim($serco));
    if ($lingvo === 'eo' && !$ekzakta && (!($komencantaj || $viki) || preg_match(FLEKSITA, $tajpita) || in_array($tajpita, PRONOMOJ, true))) {
        $peto = $db->prepare($elekto . 'v.sxlosilo = ? ORDER BY v.ordo LIMIT 16');
        foreach (array_slice(kandidatoj($tajpita), 1) as $formo) {
            $peto->execute([$lingvo, $formo]);
            $finajxo = str_starts_with($tajpita, $formo) ? substr($tajpita, strlen($formo)) : null;
            $formaj = array_filter($peto->fetchAll(PDO::FETCH_ASSOC), fn($r) =>
                mb_strtolower($r['vorto'], 'UTF-8') === $formo && akcentoj_kongruas($formo, $r['sxlosilo']) &&
                (in_array($finajxo, ['n', 'j', 'jn'], true) || mb_strlen($formo, 'UTF-8') > 3 || $r['radiko']));
            if ($formaj) {
                /* The word itself before its examples in other articles */
                usort($formaj, fn($a, $b) => $a['ekzemplo'] <=> $b['ekzemplo']);
                $radikaj = unufoje($formaj);
                break;
            }
            /* That word only in Vikivortaro, not a whole search for it */
            $vikiformo = array_values(array_filter(vikivortaro($db, 'eo', $formo, addcslashes($formo, '%_\\')),
                fn($r) => $r['vorto'] === $formo));
            if ($vikiformo) {
                $radikaj = [$vikiformo[0]];
                break;
            }
        }
    }

    /* The others without the words found so, as the app */
    $komencantaj = en_tajpita_usklo(unufoje($komencantaj, $serco), $serco);
    if ($lingvo !== 'eo')
        $komencantaj = malpliaj_laste($komencantaj);
    /* When Reta Vortaro's words stop at the limit, Vikivortaro's after the
     * last one aren't shown either */
    if ($plena && $komencantaj) {
        $viki = array_values(array_filter($viki, fn($r) => $r['ordo'] <= end($komencantaj)['ordo']));
        $listo = array_values(array_filter($listo, fn($r) => $r['ordo'] <= end($komencantaj)['ordo']));
    }
    /* Then the list's words among them all, as the app */
    $cxiuj = miksitaj(miksitaj($komencantaj, $viki), $listo);
    if ($radikaj)
        $cxiuj = array_values(array_filter($cxiuj, fn($r) =>
            !array_filter($radikaj, fn($l) => $l['vorto'] === $r['vorto'])));
    return array_merge($radikaj, $cxiuj);
}

/* How many words of Vikivortaro the app shows at most */
const VIKI_PLEJ_MULTE = 64;

/** The reader's languages among those of the Wiktionaries, theirs first
 * (the app's readerOrder): the Wiktionary that says an Esperanto word */
function vikilingvoj(): array
{
    $miaj = $GLOBALS['miaj'] ?? [];
    $cxiuj = ['fr', 'en', 'de'];
    return array_values(array_unique(array_merge(array_values(array_intersect($miaj, $cxiuj)), $cxiuj)));
}

/** The words of Vikivortaro starting with [serco] in a language: those its
 * Wiktionary translates; in Esperanto, those only Vikivortaro has, each
 * with what the reader's first Wiktionary that says most of it gives
 * (the app's languageOf) */
function vikivortaro(PDO $db, string $lingvo, string $serco, string $sxirmita): array
{
    $prefikso = (str_ends_with($sxirmita, '%') ? $sxirmita : $sxirmita . '%');
    if ($lingvo === 'eo') {
        $peto = $db->prepare('SELECT "vikieo" AS fonto, vorto, sxlosilo, vikio, difino, priskribo, fremdaj, konsilo, pagxo, komputeko, ordo
            FROM vikieo WHERE sxlosilo LIKE ? ORDER BY ordo LIMIT ' . (10 * VIKI_PLEJ_MULTE));
        $peto->execute([$prefikso]);
        $vortoj = [];
        foreach ($peto->fetchAll(PDO::FETCH_ASSOC) as $r)
            if (akcentoj_kongruas($serco, $r['sxlosilo']))
                $vortoj[$r['vorto']][$r['vikio']] = $r;
        $ordo = vikilingvoj();
        $elektitaj = [];
        foreach ($vortoj as $laux_lingvo) {
            $haveblaj = array_values(array_filter($ordo, fn($l) => isset($laux_lingvo[$l])));
            $lingvo_de = current(array_filter($haveblaj, fn($l) => $laux_lingvo[$l]['priskribo'] !== ''))
                ?: current(array_filter($haveblaj, fn($l) => $laux_lingvo[$l]['fremdaj'] !== ''))
                ?: $haveblaj[0];
            $elektitaj[] = $laux_lingvo[$lingvo_de];
        }
        return array_slice($elektitaj, 0, VIKI_PLEJ_MULTE);
    }
    if (!in_array($lingvo, ['fr', 'en', 'de'], true))
        return [];
    $peto = $db->prepare('SELECT "viki" AS fonto, k.sxlosilo, k.faldita, k.vorto, k.eo AS vikieo, k.ekzemplo, k.pagxo, k.difino AS vikidifino, k.konsilo, k.komputeko, k.ordo,
            a.dosiero, a.unua, k.sekcio, s.vorto AS eo, s.difino, s.pluraj
        FROM vikivortoj k
        LEFT JOIN artikoloj a ON a.numero = k.artikolo
        LEFT JOIN sekcioj s ON s.artikolo = k.artikolo AND s.sekcio = k.sekcio
        WHERE k.lingvo = ? AND (k.sxlosilo LIKE ? OR k.faldita LIKE ?) ORDER BY k.ordo LIMIT ' . (3 * VIKI_PLEJ_MULTE));
    /* In German, umlauts and ß spelled out, as the app: "Strasse" Straße */
    $literumo = strtr(mb_strtolower($serco, 'UTF-8'), ['ü' => 'ue', 'ä' => 'ae', 'ö' => 'oe', 'ß' => 'ss']);
    $literumita = addcslashes($literumo, '%_\\') . '%';
    $peto->execute([$lingvo, $prefikso, $literumita]);
    return array_slice(array_values(array_filter($peto->fetchAll(PDO::FETCH_ASSOC),
        fn($r) => akcentoj_kongruas($serco, $r['sxlosilo']) ||
            ($r['faldita'] !== null && akcentoj_kongruas($literumo, $r['faldita'])))), 0, VIKI_PLEJ_MULTE);
}

/** The words only "Vortoj de la bona lingvo" has starting with [serco],
 * as the app's BonaLingvo.search */
function bona_lingvo(PDO $db, string $serco, string $prefikso): array
{
    $peto = $db->prepare('SELECT "bl" AS fonto, vorto, sxlosilo, malrekomendata, konsilo, pagxo, ordo
        FROM bonalingvo WHERE sxlosilo LIKE ? ORDER BY ordo LIMIT ' . (3 * VIKI_PLEJ_MULTE));
    $peto->execute([$prefikso]);
    return array_slice(array_values(array_filter($peto->fetchAll(PDO::FETCH_ASSOC),
        fn($r) => akcentoj_kongruas($serco, $r['sxlosilo']))), 0, VIKI_PLEJ_MULTE);
}

/** A word the list proposes that no dictionary has, typed in full ("uato"):
 * the word as the list writes it, and the words it is proposed instead of,
 * as links; null for any other word */
function propono(PDO $db, string $vorto): ?array
{
    if ($vorto === '' || str_contains($vorto, '(') || str_contains($vorto, ')'))
        return null;
    $peto = $db->prepare('SELECT vorto, anstataux, partoj FROM proponoj WHERE sxlosilo = ?');
    $peto->execute([mb_strtolower($vorto, 'UTF-8')]);
    return $peto->fetch(PDO::FETCH_ASSOC) ?: null;
}

/** Vikivortaro's words among Reta Vortaro's, as the app's mixed: each
 * after those that come before it or with it, in its order */
function miksitaj(array $revo, array $viki): array
{
    $miksitaj = [];
    $sekva = 0;
    foreach ($viki as $v) {
        while ($sekva < count($revo) && $revo[$sekva]['ordo'] <= $v['ordo'])
            $miksitaj[] = $revo[$sekva++];
        $miksitaj[] = $v;
    }
    return array_merge($miksitaj, array_slice($revo, $sekva));
}

/** Each entry once, as the app (once): by its word, case aside, its
 * article and its word in it; at the place of the first, written as typed
 * if one of them is */
function unufoje(array $rezultoj, ?string $tajpita = null): array
{
    $grupoj = [];
    foreach ($rezultoj as $r) {
        $sxlosilo = mb_strtolower($r['vorto'], 'UTF-8') . '|' . $r['dosiero'] . '|' . $r['sekcio'];
        $grupoj[$sxlosilo][] = $r;
    }
    $unufoje = [];
    foreach ($grupoj as $grupo) {
        $kiel_tajpite = $tajpita === null ? [] : array_filter($grupo, fn($r) => str_starts_with($r['vorto'], $tajpita));
        $unufoje[] = $kiel_tajpite ? reset($kiel_tajpite) : $grupo[0];
    }
    return $unufoje;
}

/** Among the entries of the same word, those written as typed first,
 * as the app (inTypedCase): "majesté" before "Majesté" */
function en_tajpita_usklo(array $rezultoj, string $tajpita): array
{
    $ordigitaj = [];
    $i = 0;
    while ($i < count($rezultoj)) {
        $vorto = mb_strtolower($rezultoj[$i]['vorto'], 'UTF-8');
        $fino = $i;
        while ($fino < count($rezultoj) && mb_strtolower($rezultoj[$fino]['vorto'], 'UTF-8') === $vorto)
            $fino++;
        $grupo = array_slice($rezultoj, $i, $fino - $i);
        /* Stable: the others keep their order */
        $kiel_tajpite = array_filter($grupo, fn($r) => str_starts_with($r['vorto'], $tajpita));
        array_push($ordigitaj, ...$kiel_tajpite, ...array_filter($grupo, fn($r) => !str_starts_with($r['vorto'], $tajpita)));
        $i = $fino;
    }
    return $ordigitaj;
}

/* How many of the first results the app orders by word (LESSER_CHECKED) */
const UNUAJ = 24;

/** The entries of the same word in the app's order for them (rango, from
 * its inSearchOrder: "raison", kialo then tialo), as the app does
 * (lesserLast): among the first results only, the others as they are */
function malpliaj_laste(array $rezultoj): array
{
    $i = 0;
    while ($i < min(count($rezultoj), UNUAJ)) {
        $vorto = mb_strtolower($rezultoj[$i]['vorto'], 'UTF-8');
        $fino = $i;
        while ($fino < count($rezultoj) && mb_strtolower($rezultoj[$fino]['vorto'], 'UTF-8') === $vorto)
            $fino++;
        $fino = min($fino, $i + UNUAJ);
        if ($fino - $i > 1) {
            $grupo = array_slice($rezultoj, $i, $fino - $i);
            usort($grupo, fn($a, $b) => $a['rango'] <=> $b['rango']);
            array_splice($rezultoj, $i, $fino - $i, $grupo);
        }
        $i = $fino;
    }
    return $rezultoj;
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
$propono = null;
$eraro = null;
$plenaj = false;
/* The languages searched, for the page without results */
$provitaj = [];
if ($serco !== '') {
    $serco = mb_substr($serco, 0, 100);
    try {
        $db = datumbazo();
        $ordo = ['eo', ...$miaj];
        if ($nur !== null)
            $ordo = [$nur, ...array_values(array_diff($ordo, [$nur]))];
        foreach ($ordo as $lingvo) {
            $provitaj[] = $lingvo;
            $GLOBALS['propono'] = null;
            $rezultoj = sercxi($db, $lingvo, serco_en($serco, $lingvo));
            $propono = $GLOBALS['propono'];
            /* A proposal of the list is something found, as in the app */
            if ($rezultoj || $propono) {
                $trovita = $lingvo;
                break;
            }
        }
    } catch (Throwable $e) {
        error_log('Bona vortaro: ' . $e->getMessage());
        $eraro = 'La serĉo ne funkcias nun. Bonvolu reprovi poste.';
        /* Not a page to keep, for search engines nor caches */
        http_response_code(503);
        header('Retry-After: 300');
    }
}

/** The place of the analysis of a word that nothing was found for, on
 * the tab of Esperanto, as in the app: how it may be built, which
 * serco.js fills (analizo/); the word as the app analyses it, x-system
 * read, without the punctuation at its end. A word the list proposes:
 * its parts as the group cut them, if it gives them ("Ĝiaj partoj:"),
 * else only the readings that explain the whole word */
function analizo(string $serco, ?array $propono = null): string
{
    if (str_contains($serco, '*') || str_contains($serco, '?'))
        return '';
    $vorto = mb_strtolower(sen_x((string)preg_replace('/[.,;:!…]+$/u', '', trim($serco))), 'UTF-8');
    $kiel = $propono === null ? '' : ($propono['partoj'] !== null ? ' data-partoj="' . h($propono['partoj']) . '"' : ' data-kompletaj');
    return '<div class="analizo" data-vorto="' . h($vorto) . '"' . $kiel . ' hidden></div>' . "\n";
}

/** Whether the words found in Esperanto say nothing the reader can read,
 * as the app's nothingToRead: only words of Vikivortaro without a
 * definition in Esperanto, described by a Wiktionary in none of the
 * reader's languages; then the analysis shows too */
function nenio_legebla(array $rezultoj): bool
{
    $miaj = $GLOBALS['miaj'] ?? [];
    foreach ($rezultoj as $r)
        if ($r['fonto'] !== 'vikieo' || $r['difino'] !== '' || $r['konsilo'] !== '' || in_array($r['vikio'], $miaj, true))
            return false;
    return true;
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
/* Printed as they are, without h(): the columns konsilo (bonalingvo,
 * vikivortoj, vikieo) and anstataux (proponoj) hold HTML, links and bold
 * words, which the export built with each word of the data escaped
 * (preferredLineHtml, proposalRows; ArticleHtmlTest checks it). Anything
 * else from the database goes through h() */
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
<?php if ($serco !== ''): ?>
<?php /* A search's results: search engines follow their links to the
 * words' pages, which the sitemap lists, but don't list them */ ?>
<meta name="robots" content="noindex, follow">
<?php else: ?>
<link rel="canonical" href="{{SITE}}">
<?php endif ?>
<link rel="icon" href="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'%3E%3Cpath fill='%230f7a35' d='M12 1.5l3.1 7.1 7.7.7-5.8 5.1 1.7 7.6L12 18l-6.7 4 1.7-7.6-5.8-5.1 7.7-.7z'/%3E%3C/svg%3E">
<link rel="preload" href="tiparoj/noto-serif-latin-normal.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="stilo.css">
{{KAPA_SKRIPTO}}
<script src="serco.js" defer></script>
</head>
<body>
<?php /* The name is the home page's main heading (UX review, 2026-12-02) */ ?>
<div class="marko"><?= $serco === '' ? '<h1>' : '' ?><a class="nomo" href="./">Bona vortaro<span class="stelo" aria-hidden="true">★</span></a><?= $serco === '' ? '</h1>' : '' ?><a class="lau" href="https://reta-vortaro.de/">laŭ Reta Vortaro</a></div>
<header class="supro">
<div class="serco-linio"><a class="hejmo-butono" href="./" aria-label="Hejmo" title="Hejmo: Bona vortaro" tabindex="-1"><span aria-hidden="true">★</span></a><a class="supro-nomo" href="./" tabindex="-1" aria-hidden="true">Bona vortaro<span class="stelo">★</span></a><a class="supro-lau" href="https://reta-vortaro.de/" tabindex="-1" aria-hidden="true">laŭ Reta Vortaro</a><form class="serco" id="serco" action="./" method="get" role="search"><svg class="lupeo" viewBox="0 0 24 24" aria-hidden="true"><path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/></svg><input type="search" name="q" value="<?= h($serco) ?>" placeholder="Serĉi vorton…" aria-label="Serĉi vorton" autocomplete="off" autocapitalize="none" autocorrect="off" spellcheck="false"<?= $serco === '' ? ' autofocus' : '' ?>><button type="button" class="vakigi" aria-label="Vakigi"<?= $serco === '' ? ' hidden' : '' ?>>×</button></form><button type="button" class="etoso-butono" aria-label="Ŝanĝi la etoson" title="Hela aŭ malhela etoso" hidden><svg class="luno" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3a9 9 0 1 0 9 9c0-.46-.04-.92-.1-1.36a5.39 5.39 0 0 1-4.4 2.26 5.4 5.4 0 0 1-3.14-9.8c-.44-.06-.9-.1-1.36-.1z"/></svg><svg class="suno" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM2 13h2a1 1 0 0 0 0-2H2a1 1 0 0 0 0 2zm18 0h2a1 1 0 0 0 0-2h-2a1 1 0 0 0 0 2zM11 2v2a1 1 0 0 0 2 0V2a1 1 0 0 0-2 0zm0 18v2a1 1 0 0 0 2 0v-2a1 1 0 0 0-2 0zM5.99 4.58a1 1 0 0 0-1.41 1.41l1.06 1.06a1 1 0 0 0 1.41-1.41L5.99 4.58zm12.37 12.37a1 1 0 0 0-1.41 1.41l1.06 1.06a1 1 0 0 0 1.41-1.41l-1.06-1.06zm1.06-10.96a1 1 0 0 0-1.41-1.41l-1.06 1.06a1 1 0 0 0 1.41 1.41l1.06-1.06zM7.05 18.36a1 1 0 0 0-1.41-1.41l-1.06 1.06a1 1 0 0 0 1.41 1.41l1.06-1.06z"/></svg></button><button type="button" class="agordoj-butono" aria-label="Agordoj" title="Agordoj" hidden><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19.14 12.94c.04-.3.06-.61.06-.94s-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87a.47.47 0 0 0 .12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32a.47.47 0 0 0-.12-.61l-2.01-1.58zM12 15.6A3.6 3.6 0 1 1 12 8.4a3.6 3.6 0 0 1 0 7.2z"/></svg></button></div>
</header>
<main>
<?php endif ?>
<?php /* The tabs from the start, even before anything is typed (user,
       * 2026-12-01): a tab chosen orders what will be searched */ ?>
<nav class="langetoj" aria-label="Lingvo de la serĉo">
<?php foreach (['eo', ...$miaj] as $lingvo): ?>
<?php if ($lingvo === $langeto): ?><strong title="<?= h($lingvoj[$lingvo]) ?>" aria-current="true"><?= h(strtoupper($lingvo)) ?></strong><?php else: ?><a href="<?= h(ligilo($serco, $miaj, $lingvo)) ?>" title="<?= h($lingvoj[$lingvo]) ?>"><?= h(strtoupper($lingvo)) ?></a><?php endif ?>
<?php endforeach ?>
<button type="button" class="langeto-plus" aria-label="Aldoni lingvon" title="Aldoni lingvon" hidden>+</button>
</nav>
<?php if ($serco === ''): ?>
<div class="hejmo">
<a class="hazarda-radiko" href="hazarda.php"><svg class="kubo" viewBox="0 0 24 24" aria-hidden="true"><rect x="2" y="2" width="20" height="20" rx="5" fill="none" stroke="currentColor" stroke-width="2"/><circle cx="7.5" cy="7.5" r="1.9"/><circle cx="16.5" cy="7.5" r="1.9"/><circle cx="12" cy="12" r="1.9"/><circle cx="7.5" cy="16.5" r="1.9"/><circle cx="16.5" cy="16.5" r="1.9"/></svg><div><b>Hazarda radiko</b><span>Malkovru vorton, kiun vi ne serĉis</span></div></a>
<?php /* After what can be done, before the app (user, 2026-12-02) */ ?>
<p class="prezento">Vortaro de Esperanto laŭ <a href="https://reta-vortaro.de/">Reta Vortaro</a>, verkita de volontuloj: <b>{{VORTOJ}} vortoj</b> kun difinoj, ekzemploj kaj tradukoj en {{LINGVOJ}} lingvoj. Serĉu en Esperanto aŭ en via lingvo.</p>
<section class="apo" aria-labelledby="apo-titolo">
<?php /* The screenshot of the theme: the other one, hidden, isn't loaded */ ?>
<img class="hela" src="hejmo/apo-artikolo.jpg" width="324" height="720" alt="Artikolo en la apo Bona vortaro: arbo, kun difinoj kaj ekzemploj" loading="lazy"><img class="malhela" src="hejmo/apo-artikolo-malhela.jpg" width="324" height="720" alt="Artikolo en la apo Bona vortaro: arbo, kun difinoj kaj ekzemploj" loading="lazy">
<div class="apo-teksto">
<h2 id="apo-titolo">Bona vortaro en via poŝtelefono</h2>
<p>La sama vortaro, kiel Android-apo: ĝi funkcias <b>sen interreto</b>, sen reklamoj kaj sen spurado, kaj ĝi estas libera programo.</p>
<p class="apo-butonoj"><a class="butono" href="https://play.google.com/store/apps/details?id=io.github.kotchwane.bonavortaro">Google Play</a><a class="butono" href="https://f-droid.org/packages/io.github.kotchwane.bonavortaro/">F-Droid</a></p>
</div>
</section>
<?php /* On the tab EO, whichever the reader used last (user, 2026-12-02):
       * "raison" is found in French once Esperanto has nothing */ ?>
<section class="provu" aria-labelledby="provu-titolo">
<h2 id="provu-titolo">Provu ekzemple</h2>
<ul>
<li><a href="vortoj/cxeval.html"><b>ĉevalo</b><span>artikolo kun difinoj, ekzemploj kaj tradukoj</span></a></li>
<li><a href="?q=sxipo&amp;en=eo"><b>sxipo</b><span>x-sistemo: ŝipo</span></a></li>
<li><a href="?q=raison&amp;l=fr&amp;en=eo"><b>raison</b><span>vorto el via lingvo</span></a></li>
<li><a href="?q=kafejestro&amp;en=eo"><b>kafejestro</b><span>nekonata vorto, analizita</span></a></li>
</ul>
</section>
</div>
<?php elseif ($eraro !== null): ?>
<p class="averto"><?= h($eraro) ?></p>
<?php elseif (!$rezultoj && $propono): ?>
<p class="propono"><i>Vortoj de la bona lingvo</i> proponas „<?= h($propono['vorto']) ?>“ anstataŭ <?= $propono['anstataux'] ?>.</p>
<?= $langeto === 'eo' ? analizo($serco, $propono) : '' ?>
<?php elseif (!$rezultoj): ?>
<p class="averto">Neniu rezulto por „<?= h($serco) ?>“ en <?= h(listo_de_lingvoj(array_map($nomo_de, $provitaj))) ?>.</p>
<?= $langeto === 'eo' ? analizo($serco) : '' ?>
<p class="konsilo">Kontrolu la literumon, aŭ provu pli mallongan vorton: la serĉo trovas la vortojn, kiuj komenciĝas per ĝi. Por la ĉapelitaj literoj, vi povas tajpi <i>cx</i>, <i>gx</i>, <i>ux</i>… La lingvojn de la serĉo vi elektas per la butono „+“ aŭ en la agordoj.</p>
<?php else: ?>
<?php if ($trovita !== $provitaj[0]): ?>
<p class="konsilo alia-lingvo">Neniu vorto troviĝis en <?= h(listo_de_lingvoj([$nomo_de($provitaj[0])])) ?>, jen vortoj en <?= h(listo_de_lingvoj([$nomo_de($trovita)])) ?>.</p>
<?php endif ?>
<ul class="rezultoj">
<?php foreach ($rezultoj as $r): ?>
<?php if ($r['fonto'] === 'revo'): ?>
<li><a href="<?= h(artikolo($r)) ?>">
<?php if ($trovita === 'eo'): ?>
<span class="linio"><b><?= h($r['vorto']) ?></b></span>
<?php if ($r['ekzemplo'] && $r['eo'] !== null): ?><span class="difino">ekzemplo ĉe <b><?= h($r['eo']) ?></b></span><?php elseif (!empty($r['difino'])): ?><span class="difino"><?= h($r['difino']) ?></span><?php endif ?>
<?php else: ?>
<span class="linio" lang="<?= h($trovita) ?>"><?= h($r['vorto']) ?><?php if ($r['eo'] !== null): ?> <span class="sago">→</span> <b lang="eo"><?= h($r['eo']) ?></b><?php endif ?></span>
<?php if (!empty($r['difino'])): ?><span class="difino"><?= h($r['difino']) ?></span><?php endif ?>
<?php endif ?>
</a></li>
<?php elseif ($r['fonto'] === 'viki'): ?>
<?php /* A word its Wiktionary translates, dotted under, as in the app; the
       * Esperanto word bold when Reta Vortaro has it, which the row opens */ ?>
<li class="el-viki"><a href="<?= h($r['dosiero'] !== null ? artikolo($r) : $r['pagxo'] . '.html') ?>">
<span class="linio"><span class="viki" lang="<?= h($trovita) ?>"><?= h($r['vorto']) ?></span> <span class="sago">→</span> <?php if ($r['dosiero'] !== null): ?><b lang="eo"><?= h($r['vikieo']) ?></b><?php else: ?><span class="vikivorto" lang="eo"><?= h($r['vikieo']) ?></span><?php endif ?><?php if ($r['konsilo'] !== ''): ?> <span class="malrekomendata">malrekomendata</span><?php endif ?></span>
<?php if ($r['konsilo'] !== ''): ?><span class="difino konsilo"><?= $r['konsilo'] ?></span>
<?php elseif ($r['dosiero'] !== null && $r['ekzemplo'] && $r['eo'] !== null): ?><span class="difino">ekzemplo ĉe <?= h($r['eo']) ?></span>
<?php elseif ($r['dosiero'] !== null && !$r['pluraj'] && !empty($r['difino'])): ?><span class="difino"><?= h($r['difino']) ?></span>
<?php elseif ($r['dosiero'] === null && $r['vikidifino'] !== ''): ?><span class="difino"><?= h($r['vikidifino']) ?></span>
<?php endif ?>
</a></li>
<?php elseif ($r['fonto'] === 'bl'): ?>
<?php /* A word only "Vortoj de la bona lingvo" has: not bold, marked if
       * advised against, what to say instead under it, as in the app */ ?>
<li class="el-listo"><a href="<?= h($r['pagxo']) ?>.html">
<span class="linio"><span class="vikivorto"><?= h($r['vorto']) ?></span><?php if ($r['malrekomendata']): ?> <span class="malrekomendata">malrekomendata</span><?php endif ?></span>
<span class="difino konsilo"><?= $r['konsilo'] ?></span>
</a></li>
<?php else: ?>
<?php /* An Esperanto word only Vikivortaro has: not bold, as in the app */ ?>
<li class="el-viki"><a href="<?= h($r['pagxo']) ?>.html">
<span class="linio"><span class="vikivorto"><?= h($r['vorto']) ?></span><?php if ($r['konsilo'] !== ''): ?> <span class="malrekomendata">malrekomendata</span><?php endif ?></span>
<span class="difino<?= $r['konsilo'] !== '' ? ' konsilo' : '' ?>"><?php
    $lingvonomo = $lingvoj[$r['vikio']] ?? $r['vikio'];
    $fremdaj = $r['fremdaj'] === '' ? [] : explode(', ', $r['fremdaj']);
    if ($r['konsilo'] !== '')
        echo $r['konsilo'];
    elseif ($r['difino'] !== '')
        echo h($r['difino']);
    elseif ($r['priskribo'] === '' && $fremdaj)
        /* Only a translation table gives it, as its page says */
        echo h('nur traduko de la ' . $lingvonomo . (count($fremdaj) > 1 ? 'j ' : ' ') . kaj_listo(array_map(fn($f) => "„{$f}“", $fremdaj))
            . ($r['komputeko'] ? ' laŭ Komputeko' : ''));
    elseif ($fremdaj)
        echo h($lingvonomo . ': ' . $r['fremdaj']);
    else
        echo 'ne en Reta Vortaro';
?></span>
</a></li>
<?php endif ?>
<?php endforeach ?>
</ul>
<?php $el_viki = array_filter($rezultoj, fn($r) => $r['fonto'] === 'viki' || $r['fonto'] === 'vikieo'); ?>
<?php if ($el_viki): ?>
<?php /* Komputeko's words named as its own, as in the app */
    $fontoj = [];
    if (array_filter($el_viki, fn($r) => !$r['komputeko']))
        $fontoj[] = '<a href="https://eo.wiktionary.org/">Vikivortaro</a>';
    if (array_filter($el_viki, fn($r) => $r['komputeko']))
        $fontoj[] = '<a href="https://komputeko.net/">Komputeko</a>'; ?>
<p class="konsilo">La punktite substrekitaj tradukoj kaj la ne grasaj vortoj venas el <?= implode(' kaj ', $fontoj) ?> (<a href="https://creativecommons.org/licenses/by-sa/4.0/deed.eo">CC BY-SA 4.0</a>).</p>
<?php endif ?>
<?php if (array_filter($rezultoj, fn($r) => $r['fonto'] === 'bl')): ?>
<p class="konsilo">La vortoj ne grasaj kun „prefere …“ aŭ „ankaŭ eblas diri …“ sub ili venas el <a href="https://labonalingvo.org/"><i>Vortoj de la bona lingvo</i></a>.</p>
<?php endif ?>
<?php if ($propono): ?>
<p class="propono"><i>Vortoj de la bona lingvo</i> proponas „<?= h($propono['vorto']) ?>“ anstataŭ <?= $propono['anstataux'] ?>.</p>
<?php endif ?>
<?php if ($plenaj): ?>
<p class="konsilo">Jen la unuaj rezultoj: tajpu pli por trovi la aliajn.</p>
<?php endif ?>
<?php if ($langeto === 'eo' && $trovita === 'eo' && nenio_legebla($rezultoj)): ?>
<?= analizo($serco, $propono) ?>
<?php endif ?>
<?php endif ?>
<?php if (!$parto): ?>
</main>
<footer class="piedo">
<p class="pri-ligiloj"><a href="pri/apo.html">Pri Bona vortaro</a> · <a href="pri/gvidilo.html">Kiel uzi Bonan vortaron</a> · <a href="pri/nomo.html">Kial „Bona vortaro“?</a> · <a href="pri/kontribui.html">Plibonigi la vortaron</a> · <a href="pri/oficialeco.html">Oficialeco de la vortoj</a> · <a href="pri/privateco.html">Privateco</a></p>
<?php if ($serco === ''): ?>
<?php /* Lighter on the home page, which shows nothing of the sources yet:
       * their names, and their licences on the pages that show them */ ?>
<p>Preskaŭ ĉiuj artikoloj venas el <a href="https://reta-vortaro.de/">Reta Vortaro</a>, verkita de ĝiaj volontulaj redaktantoj. Bona vortaro estas ankaŭ Android-apo. Aliaj fontoj: <a href="https://eo.wiktionary.org/">Vikivortaro</a>, <a href="https://komputeko.net/">Komputeko</a>, Rajki kaj <a href="https://labonalingvo.org/"><i>Vortoj de la bona lingvo</i></a>; iliaj permesiloj en <a href="pri/apo.html">Pri Bona vortaro</a>. <a href="https://github.com/kotchwane/bona-vortaro">Fontkodo</a>.</p>
<?php else: ?>
<p>Preskaŭ ĉiuj artikoloj venas el <a href="https://reta-vortaro.de/">Reta Vortaro</a> (GPL 2), verkita de ĝiaj volontulaj redaktantoj. <a href="./">Bona vortaro</a> estas ankaŭ Android-apo. La punktite substrekitaj vortoj kaj tradukoj venas el <a href="https://eo.wiktionary.org/">Vikivortaro</a> kaj <a href="https://komputeko.net/">Komputeko</a> (<a href="https://creativecommons.org/licenses/by-sa/4.0/deed.eo">CC BY-SA 4.0</a>), elektitaj kaj adaptitaj por Bona vortaro. La devenoj de la vortoj: <a href="https://archive.org/details/EsperantoEtymologicalDictionary">Rajki</a> (CC0) kaj Vikivortaro. La rimarkoj de <a href="https://labonalingvo.org/"><i>Vortoj de la bona lingvo</i></a> estas publikigitaj laŭ la permesilo <a href="https://creativecommons.org/licenses/by-sa/4.0/deed.eo">CC BY-SA 4.0</a>. Atribuo: Renato Corsetti, Noam Mohr, kaj la laborgrupo de la Bona Lingvo, labonalingvo.org. La listo estas adaptita por Bona vortaro, kiu montras nur tion, kion la laborgrupo jam kontrolis. <a href="https://github.com/kotchwane/bona-vortaro">Fontkodo kaj la apo</a>.</p>
<?php endif ?>
</footer>
</body>
</html>
<?php endif ?>
