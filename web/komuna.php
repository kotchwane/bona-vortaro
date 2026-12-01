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
 * What the PHP pages share: the connection to the database, the reading
 * of the address's parameters, and the headers that protect the pages.
 */
declare(strict_types=1);

/** The connection to the database. Its settings, with the password, are
 * kept out of the site's folder, next to it (bonavortaro-config.php),
 * where nothing can serve them by mistake; config.php beside index.php
 * only until it is moved (security review, 2026-12-01). */
function datumbazo(): PDO
{
    $ekster = dirname(__DIR__) . '/bonavortaro-config.php';
    $agordo = require (is_file($ekster) ? $ekster : __DIR__ . '/config.php');
    return new PDO($agordo['dsn'], $agordo['uzanto'], $agordo['pasvorto'], [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_EMULATE_PREPARES => false,
    ]);
}

/** A parameter of the address as text, "" if absent or not text:
 * "?q[]=x" is a list, which isn't a search */
function parametro(string $nomo): string
{
    $valoro = $_GET[$nomo] ?? '';
    return is_string($valoro) ? $valoro : '';
}

/** The headers of every PHP page: no script but the site's, nor frame,
 * nor guessed type; the address of a search not sent to other sites; and
 * checked again at each visit. Sent by PHP, as FDN's Apache sends none of
 * .htaccess's (no mod_headers). The policy, the same as the static pages'
 * (ArticleHtml.kt), is written in by the export */
function sekurecaj_kapoj(): void
{
    header("Content-Security-Policy: {{CSP}}; frame-ancestors 'none'");
    header('X-Content-Type-Options: nosniff');
    header('Referrer-Policy: strict-origin-when-cross-origin');
    header('X-Frame-Options: DENY');
}
