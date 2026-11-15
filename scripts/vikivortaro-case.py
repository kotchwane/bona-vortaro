#!/usr/bin/env python3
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

# Writes the Esperanto words of the Wiktionary tables as data/vikivortaro-case.tsv says: the Wiktionaries write some
# with different capitals ("Kato de Schrödinger" in English, "kato de Schrödinger" in French), which the search
# would show twice. Run by scripts/vikivortaro.py after it writes the tables, and alone on the tables as they are:
#
#   python3 scripts/vikivortaro-case.py [app/src/main/assets/vikivortaro]
#
# It changes only the Esperanto words of the list; a line that becomes the same as another is kept once.

import os
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
TABLES = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "app", "src", "main", "assets", "vikivortaro")

case = {}
with open(os.path.join(ROOT, "data", "vikivortaro-case.tsv"), encoding="utf-8") as f:
    for row in f:
        fields = row.rstrip("\n").split("\t")
        if not row.startswith("#") and len(fields) == 2:
            case[fields[0]] = fields[1]


def column_of(name):
    """The column of the Esperanto word: the first in the Esperanto tables
    (eo-eo.tsv too, whose name also ends in -eo.tsv) and the senses, the
    second in the tables of translations (foreign word, Esperanto word)"""
    if name.startswith("eo-") or name.endswith("-eo-senses.tsv"):
        return 0
    if name.endswith(("-eo.tsv", "-eo-advised.tsv", "-eo-not.tsv")):
        return 1
    return None


changed = 0
for name in sorted(os.listdir(TABLES)):
    column = column_of(name)
    if column is None or not name.endswith(".tsv"):
        continue
    path = os.path.join(TABLES, name)
    with open(path, encoding="utf-8") as f:
        lines = f.readlines()
    out, seen, keyed = [], set(), set()
    # The tables of descriptions and parts give one line a word: the one of
    # the spelling kept, if both have one
    one_a_word = name.startswith("eo-")
    if one_a_word:
        keyed = {line.split("\t")[0] for line in lines if not line.startswith("#")}
    for line in lines:
        if line.startswith("#"):
            out.append(line)
            continue
        fields = line.rstrip("\n").split("\t")
        if len(fields) > column and fields[column] in case:
            written = case[fields[column]]
            if one_a_word and written in keyed:
                changed += 1
                continue
            fields[column] = written
            line = "\t".join(fields) + "\n"
            changed += 1
        if line in seen:
            continue
        seen.add(line)
        out.append(line)
    if out != lines:
        with open(path, "w", encoding="utf-8") as f:
            f.writelines(out)

print(f"{changed} lines written as data/vikivortaro-case.tsv says")
