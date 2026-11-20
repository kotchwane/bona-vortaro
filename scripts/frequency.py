#!/usr/bin/env python3
# Writes how often the words of Reta Vortaro are used, for the order of the
# search results: of the Esperanto words a word of another language is
# translated by, the much more frequent one first ("deviner": diveni before
# duonkompreni).
#
# Usage, from the root of the repository:
#   python3 scripts/frequency.py <words file>
# with the word list of the Esperanto web corpus of the Leipzig Corpora
# Collection (Universität Leipzig, https://wortschatz.uni-leipzig.de/en/download),
# under CC BY (https://wortschatz.uni-leipzig.de/en/usage): epo_mixed_2012_1M-words.txt, from epo_mixed_2012_1M.tar.gz.
# Its lines: number, word, count. Not epo_newscrawl_2017_1M: despite its
# name, all its sentences are from epo.wikitrans.net, English Wikipedia
# translated by a program ("plumbo" for "lead" a choir).
#
# The forms of a word are counted together, as the Tekstaro list of
# Wiktionary does: "hundojn" as "hundo", "kuris" as "kuri", per million
# words. Only the words that are headwords of Reta Vortaro
# (extern/revo-fonto) are written, to app/src/main/assets/frequency/leipzig.tsv; the file is
# committed, so that the app is built the same every time.
import collections
import html
import os
import re
import sys

REVO = "extern/revo-fonto/revo"
OUT = "app/src/main/assets/frequency/leipzig.tsv"

ENTITIES = {"jcirc": "ĵ", "gcirc": "ĝ", "ccirc": "ĉ", "scirc": "ŝ", "hcirc": "ĥ", "ubreve": "ŭ",
            "Jcirc": "Ĵ", "Gcirc": "Ĝ", "Ccirc": "Ĉ", "Scirc": "Ŝ", "Hcirc": "Ĥ", "Ubreve": "Ŭ"}
ENDINGS = (("ojn", "o"), ("ajn", "a"), ("oj", "o"), ("aj", "a"), ("on", "o"), ("an", "a"), ("en", "e"),
           ("as", "i"), ("is", "i"), ("os", "i"), ("us", "i"))


# The words that take a plural or an accusative without being nouns or adjectives: the personal pronouns, and
# the correlatives in -o, -a and -u ("min" mi, "kion" kio, "ĉiujn" ĉiu)
DECLINED = ({"mi", "ni", "vi", "ci", "li", "ŝi", "ĝi", "si", "ili", "oni"} |
            {start + end for start in ("i", "ki", "ti", "ĉi", "neni") for end in "oau"})


def base(word, heads=frozenset()):
    """A form of a word as its headword: "hundojn" as "hundo", "kuris" as "kuri", "min" as "mi", "kiujn" as
    "kiu". A headword of Reta Vortaro stays itself ("tamen", not "tame"; "neniu", not "nenii"; "plus", not
    "pli"; "jen", not "je"), unless it is the plural or accusative of another one: "homoj" is "homo", "ĉiuj"
    "ĉiu", "kien" "kie" """
    word = word.lower()
    for ending in ("jn", "j", "n"):
        form = word[:-len(ending)]
        if word.endswith(ending) and form in DECLINED:
            return form
    if word in heads:
        for ending in ("jn", "j", "n"):
            form = word[:-len(ending)]
            if (word.endswith(ending) and form in heads and len(form) >= 3 and
                    form[-1] in ("oae" if ending == "n" else "oa")):
                return form
        return word
    for ending, replacement in ENDINGS:
        if word.endswith(ending) and len(word) > len(ending) + 1:
            return word[:-len(ending)] + replacement
    if word.endswith("u") and len(word) > 3:
        return word[:-1] + "i"
    return word


def text(xml):
    xml = re.sub(r"&(\w+);", lambda m: ENTITIES.get(m.group(1), m.group(0)), xml)
    return html.unescape(re.sub(r"\s+", " ", re.sub(r"<[^>]+>", " ", xml))).strip()


def headwords():
    words = set()
    for name in sorted(os.listdir(REVO)):
        if not name.endswith(".xml"):
            continue
        with open(os.path.join(REVO, name), encoding="utf-8") as f:
            article = f.read()
        root = re.search(r"<rad[^>]*>(.*?)</rad>", article, re.S)
        root = text(root.group(1)) if root else ""
        for head in re.findall(r"<kap>(.*?)</kap>", article, re.S):
            head = re.sub(r"<fnt>.*?</fnt>|<ofc>.*?</ofc>", "", head, flags=re.S)
            head = re.sub(r"<tld[^>]*/>", root, head)
            # The ending after its root's slash belongs to the word: "<rad>buda</rad>/o" is "budao", not
            # "buda" and "o"
            for word in re.split(r",", re.sub(r"\s*/\s*", "", text(head))):
                word = word.strip().lower()
                if word and " " not in word:
                    words.add(word)
    return words


def main():
    if len(sys.argv) != 2:
        sys.exit("Usage: scripts/frequency.py <words file>")
    words = headwords()
    counts = collections.Counter()
    with open(sys.argv[1], encoding="utf-8", errors="replace") as f:
        for line in f:
            fields = line.rstrip("\n").split("\t")
            if len(fields) >= 3 and fields[2].isdigit() and re.fullmatch(r"[a-zĉĝĥĵŝŭA-ZĈĜĤĴŜŬ]+", fields[1]):
                counts[base(fields[1], words)] += int(fields[2])
    size = sum(counts.values())
    total = {word: count * 1e6 / size for word, count in counts.items()}
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as out:
        out.write("# How often the headwords of Reta Vortaro are used, per million words, from the Esperanto\n")
        out.write("# web corpus of the Leipzig Corpora Collection (Universität Leipzig, wortschatz.uni-leipzig.de),\n")
        out.write("# CC BY: epo_mixed_2012_1M. With scripts/frequency.py.\n")
        written = 0
        for word in sorted(words):
            value = total.get(word, 0)
            if value >= 0.01:
                out.write(f"{word}\t{value:.3g}\n")
                written += 1
    print(f"{written} of {len(words)} headwords written to {OUT}")


if __name__ == "__main__":
    main()
