#!/usr/bin/env python3
# Writes the English-Esperanto pairs that Bona vortaro takes from Komputeko
# (komputeko.net, a project of E@I), into app/src/main/assets/komputeko/en-eo.tsv:
# an English word, a tab, its Esperanto term, one pair per line.
#
# Usage, from the root of the repository:
#   python3 scripts/komputeko.py
#
# Only the terms marked KEEP in data/komputeko-review.tsv: short terms that
# Komputeko prefers and that neither Reta Vortaro nor the Wiktionaries had,
# each reviewed under the rules of "La bona lingvo" (no term on a root it
# advises against in that sense, no interface sentence, no wrong sense).
# A term that a Wiktionary gives since is left out: a word comes from one
# source only, which its page names.
#
# The content is by Komputeko's contributors, under the licence
# CC BY-SA 4.0, and stays so in the file written here, kept apart from Reta
# Vortaro's data (GPL-2.0). The file is committed, so that the app is built
# the same every time, as F-Droid requires.
import os
import unicodedata

ROOT = os.path.join(os.path.dirname(__file__), "..")
REVIEW = os.path.join(ROOT, "data", "komputeko-review.tsv")
VIKI = os.path.join(ROOT, "app", "src", "main", "assets", "vikivortaro")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "komputeko", "en-eo.tsv")


def key(word):
    """As the app sorts and searches: no case, no accents."""
    plain = unicodedata.normalize("NFD", word.split(" (")[0].lower())
    return "".join(c for c in plain if unicodedata.category(c) != "Mn").strip()


def wiktionary_words():
    """The Esperanto words of the Wiktionaries' files."""
    words = set()
    for name in os.listdir(VIKI):
        if not name.endswith(".tsv") or name.endswith("-senses.tsv") or name == "eo-parts.tsv":
            continue
        column = 1 if name[:3] != "eo-" else 0
        with open(os.path.join(VIKI, name), encoding="utf-8") as f:
            for line in f:
                if line.startswith("#"):
                    continue
                fields = line.rstrip("\n").split("\t")
                if len(fields) > column:
                    words.add(fields[column])
    return words


def main():
    in_wiktionary = wiktionary_words()
    pairs = set()
    left = []
    with open(REVIEW, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#"):
                continue
            _ids, esperanto, english, decision, _why = line.rstrip("\n").split("\t")
            if decision != "KEEP":
                continue
            if esperanto in in_wiktionary:
                left.append(esperanto)
                continue
            for word in english.split(" | "):
                if word.strip():
                    pairs.add((word.strip(), esperanto))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        f.write("# From Komputeko (komputeko.net), a project of E@I, by its contributors, CC BY-SA 4.0; its data of 2021-05-28.\n")
        f.write("# Chosen and reviewed for Bona vortaro (data/komputeko-review.tsv), written by scripts/komputeko.py.\n")
        for english, esperanto in sorted(pairs, key=lambda p: (key(p[0]), p[0], p[1])):
            f.write(f"{english}\t{esperanto}\n")
    print(f"{len(pairs)} pairs, {len({p[1] for p in pairs})} Esperanto terms written to {os.path.relpath(OUT, ROOT)}")
    if left:
        print(f"Left out, given by a Wiktionary since: {', '.join(left)}")


if __name__ == "__main__":
    main()
