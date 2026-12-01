<?php
/* The connection to the database: copy this file as bonavortaro-config.php
 * next to the site's folder (not in it), and fill it in. It holds a
 * password: chmod 600, and it is never
 * committed (web/.gitignore) nor copied by the export. */
return [
    'dsn' => 'mysql:host=localhost;dbname=bonavortaro;charset=utf8mb4',
    'uzanto' => 'bonavortaro',
    'pasvorto' => '',
];
