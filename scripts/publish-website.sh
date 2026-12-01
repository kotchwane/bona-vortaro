#!/bin/sh
# Bona vortaro - an Esperanto dictionary for Android, based on PReVo
# Copyright (C) 2026  kotchwane
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation; version 2 of the License.
#
# This program is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
# GNU General Public License for more details.
#
# You should have received a copy of the GNU General Public License
# along with this program.  If not, see <http://www.gnu.org/licenses/>.

# Publishes the website that ./gradlew :export:run wrote in
# export/build/retejo/ on a shared hosting reached by SSH, with rsync and
# MariaDB's client there (its ~/.my.cnf gives the connection):
#
#   scripts/publish-website.sh <user@host> <folder of the site> <database>
#
# - the files go to the folder, those it no longer has removed; never
#   config.php (the database's password, written on the server only);
# - the host's own .htaccess (which PHP runs the site, at FDN) is kept,
#   in ~/bonavortaro-htaccess-host, and ours added after it;
# - vortaro.sql goes outside the site, compressed, then into the
#   database: the search is unavailable for the minute of the import.
set -eu

if [ $# -ne 3 ]; then
    echo "Usage: $0 <user@host> <folder of the site> <database>" >&2
    exit 1
fi
server=$1
folder=${2%/}
database=$3
site=export/build/retejo

cd "$(dirname "$0")/.."

# One SSH connection for all the steps: a host may block an address that
# opens many in a row (FDN did, for a few minutes, 2026-12-01)
control=$(mktemp -d)
trap 'ssh -o ControlPath="$control/c" -O exit "$server" 2>/dev/null; rm -rf "$control"' EXIT
ssh() { command ssh -o ControlMaster=auto -o ControlPath="$control/c" -o ControlPersist=120 "$@"; }
ssh "$server" true
if [ ! -f "$site/index.php" ] || [ ! -f "$site/vortaro.sql" ]; then
    echo "No site in $site: ./gradlew :export:run" >&2
    exit 1
fi

echo "Files..."
# Readable by the web server: as here, where the export's files are
# (macOS's rsync has no --chmod=D755,F644)
find "$site" -type d -exec chmod 755 {} + && find "$site" -type f -exec chmod 644 {} +
rsync -rltp --delete --compress -e "ssh -o ControlPath=$control/c" \
    --exclude=/vortaro.sql --exclude=/.htaccess --exclude=/config.php \
    "$site/" "$server:$folder/"

echo ".htaccess..."
# The host's lines once, before ours replace the file; ours after them
ssh "$server" "[ -f ~/bonavortaro-htaccess-host ] || cp '$folder/.htaccess' ~/bonavortaro-htaccess-host 2>/dev/null || touch ~/bonavortaro-htaccess-host"
{ ssh "$server" 'cat ~/bonavortaro-htaccess-host'; echo; cat "$site/.htaccess"; } |
    ssh "$server" "cat > '$folder/.htaccess.new' && chmod 644 '$folder/.htaccess.new' && mv '$folder/.htaccess.new' '$folder/.htaccess'"

echo "Database..."
gzip -c "$site/vortaro.sql" | ssh "$server" 'cat > ~/bonavortaro-vortaro.sql.gz'
ssh "$server" "gunzip -c ~/bonavortaro-vortaro.sql.gz | mysql '$database' && rm ~/bonavortaro-vortaro.sql.gz"

if ! ssh "$server" "[ -f '$folder/config.php' ]"; then
    echo "No config.php on the server yet: the search won't work until it is written (web/README.md)." >&2
fi
echo "Done."
