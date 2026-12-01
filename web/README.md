# Bona vortaro's website

A prototype: the articles as static pages, and a search page in PHP over
MariaDB, for a shared hosting that runs PHP (no Java on the server).

## Build

1. Build the dictionary: `scripts/generate-dictionary.sh`.
2. Export the site: `./gradlew :export:run` writes it into `export/build/retejo/`
   (another folder: `--args="<folder>"`; fewer translation languages:
   `--args="--lingvoj=fr,en,de"`). It holds:
   - `vortoj/<ReVo file>.html`: the page of each article;
   - `vortaro.sql`: the search index, for MariaDB (it replaces the tables);
   - `lingvoj.php`, `index.php`, `stilo.css`: the search page;
   - `analizo/`: how a word nothing was found for may be built
     ("kafej + estro"), in the browser, as in the app. It is core's
     `WordAnalysis.kt` (`core/src/shared/kotlin`), compiled to JavaScript by
     the module `:analizo` (Kotlin/JS, no Node.js needed), which the export
     builds first; with `formoj.txt`, the forms of the index it looks up,
     and `tekstoj.json`, the app's texts around it. `eroj.php` gives each
     piece's entry and definition (the table `analizeroj`).

## Deploy

`scripts/publish-website.sh <user@host> <folder of the site> <database>`
does it all over SSH (rsync, and MariaDB's client with the server's
`~/.my.cnf`), keeping the host's own `.htaccess` lines; or by hand:

1. Import `vortaro.sql` into the database (`mariadb <base> < vortaro.sql`, or
   the host's phpMyAdmin; compress it with gzip if the upload is limited). It
   fills new tables (`*_nova`), then swaps them for the old ones at once: the
   search never stops.
2. Copy the rest of the folder to the site. Apache needs `.htaccess`: it
   serves `analizo/*.mjs` as JavaScript, without which browsers refuse the
   module.
3. On the server only, copy `config.example.php` as `bonavortaro-config.php`
   **next to the site's folder**, not in it (`~/sites/bonavortaro-config.php`
   for `~/sites/bonavortaro/`), fill in the connection, and `chmod 600` it.
   It holds the database's password: out of the folder, nothing can serve it
   by mistake, nor a copy of it. It is never committed nor written by the
   export. (`config.php` beside `index.php` still works, for a while.)

The PHP pages send their security headers themselves (`komuna.php`): the
`.htaccess` ones need `mod_headers`, which FDN doesn't have. The static
pages carry the same policy in a `<meta>` tag.

## Try it locally

PHP's own server, with MariaDB in Docker:

```
docker run -d --name bonavortaro-db -p 127.0.0.1:3307:3306 \
  -e MARIADB_RANDOM_ROOT_PASSWORD=1 -e MARIADB_DATABASE=bonavortaro \
  -e MARIADB_USER=bonavortaro -e MARIADB_PASSWORD=<local password> mariadb:11.4
docker exec -i bonavortaro-db mariadb -ubonavortaro -p<local password> bonavortaro < export/build/retejo/vortaro.sql
# export/build/bonavortaro-config.php (next to retejo/), from config.example.php:
#   dsn mysql:host=127.0.0.1;port=3307;dbname=bonavortaro;charset=utf8mb4
php -S 127.0.0.1:8088 -t export/build/retejo
```

## The fonts

`tiparoj/` holds Noto Serif (SIL Open Font License, `tiparoj/OFL.txt`), the
app's serif, from `@fontsource-variable/noto-serif` 5.2.9, cut down with
fonttools (`pip install "fonttools[woff]" brotli`), for each style
(`normal`, `italic`):

```
fonttools varLib.instancer noto-serif-latin-wght-STYLE.woff2 wght=400:700 -o latin.ttf
fonttools varLib.instancer noto-serif-latin-ext-wght-STYLE.woff2 wght=400:700 -o latin-ext.ttf
pyftsubset latin.ttf --unicodes='*' --layout-features='*' --flavor=woff2 --output-file=noto-serif-latin-STYLE.woff2
pyftsubset latin-ext.ttf --unicodes='U+0108-0109,U+011C-011D,U+0124-0125,U+0134-0135,U+015C-015D,U+016C-016D' \
  --layout-features='*' --flavor=woff2 --output-file=noto-serif-eo-STYLE.woff2
pyftsubset latin-ext.ttf --unicodes='*' --layout-features='*' --flavor=woff2 --output-file=noto-serif-latin-ext-STYLE.woff2
```

The Esperanto letters have their own file (3 KB), so that an Esperanto page
loads about 57 KB of fonts; `stilo.css` gives each file its range.
