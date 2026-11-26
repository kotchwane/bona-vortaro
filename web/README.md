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
   - `lingvoj.php`, `index.php`, `stilo.css`: the search page.

## Deploy

1. Import `vortaro.sql` into the database (`mariadb <base> < vortaro.sql`, or
   the host's phpMyAdmin; compress it with gzip if the upload is limited).
2. Copy the rest of the folder to the site.
3. On the server only, copy `config.example.php` as `config.php` next to
   `index.php` and fill in the connection. It holds the database's password:
   it is never committed (`web/.gitignore`) nor written by the export.

## Try it locally

PHP's own server, with MariaDB in Docker:

```
docker run -d --name bonavortaro-db -p 127.0.0.1:3307:3306 \
  -e MARIADB_RANDOM_ROOT_PASSWORD=1 -e MARIADB_DATABASE=bonavortaro \
  -e MARIADB_USER=bonavortaro -e MARIADB_PASSWORD=<local password> mariadb:11.4
docker exec -i bonavortaro-db mariadb -ubonavortaro -p<local password> bonavortaro < export/build/retejo/vortaro.sql
# config.php in export/build/retejo/: dsn mysql:host=127.0.0.1;port=3307;dbname=bonavortaro;charset=utf8mb4
php -S 127.0.0.1:8088 -t export/build/retejo
```
