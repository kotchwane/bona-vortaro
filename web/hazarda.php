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

/* A root at random, as the app's "Hazarda radiko": an article drawn among
 * all, opened. Never kept by the browser: each visit draws another. */
declare(strict_types=1);

header('Cache-Control: no-store');
try {
    $agordo = require __DIR__ . '/config.php';
    $db = new PDO($agordo['dsn'], $agordo['uzanto'], $agordo['pasvorto'], [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION]);
    $kiom = (int)$db->query('SELECT COUNT(*) FROM artikoloj')->fetchColumn();
    $peto = $db->prepare('SELECT dosiero FROM artikoloj WHERE numero = ?');
    $peto->execute([random_int(0, max(0, $kiom - 1))]);
    $dosiero = (string)$peto->fetchColumn();
    header('Location: vortoj/' . rawurlencode($dosiero) . '.html', true, 302);
} catch (Throwable $e) {
    error_log('Bona vortaro: ' . $e->getMessage());
    header('Location: ./', true, 302);
}
