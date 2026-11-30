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

/* The entries of the pieces of a word the analysis cut (serco.js, with
 * analizo/): for each form asked, "kafejo,-ej", the page of its entry and
 * the start of its definition, as the app shows them; the entry is the
 * one the app opens (the table analizeroj, written by the export). JSON */
declare(strict_types=1);

header('Content-Type: application/json; charset=utf-8');
$formoj = array_slice(array_values(array_unique(array_filter(
    explode(',', (string)($_GET['f'] ?? '')), fn($f) => $f !== '' && mb_strlen($f) <= 100))), 0, 40);
$eroj = new stdClass();
if ($formoj) {
    try {
        $agordo = require __DIR__ . '/config.php';
        $db = new PDO($agordo['dsn'], $agordo['uzanto'], $agordo['pasvorto'], [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_EMULATE_PREPARES => false,
        ]);
        $peto = $db->prepare('SELECT e.formo, a.dosiero, a.unua, e.sekcio, s.difino
            FROM analizeroj e JOIN artikoloj a ON a.numero = e.artikolo
            LEFT JOIN sekcioj s ON s.artikolo = e.artikolo AND s.sekcio = e.sekcio
            WHERE e.formo IN (' . implode(',', array_fill(0, count($formoj), '?')) . ')');
        $peto->execute($formoj);
        foreach ($peto->fetchAll(PDO::FETCH_ASSOC) as $r) {
            /* As index.php's artikolo(): at the top for the first word */
            $pagxo = 'vortoj/' . $r['dosiero'] . '.html';
            $eroj->{$r['formo']} = [
                'ligilo' => (int)$r['sekcio'] === (int)$r['unua'] ? $pagxo : $pagxo . '#s' . (int)$r['sekcio'],
                'difino' => (string)($r['difino'] ?? ''),
            ];
        }
    } catch (Throwable $e) {
        error_log('Bona vortaro: ' . $e->getMessage());
        http_response_code(503);
    }
}
echo json_encode($eroj, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
