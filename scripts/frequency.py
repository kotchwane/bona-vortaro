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
import unicodedata

REVO = "extern/revo-fonto/revo"
OUT = "app/src/main/assets/frequency/leipzig.tsv"

ENTITIES = {"jcirc": "ĵ", "gcirc": "ĝ", "ccirc": "ĉ", "scirc": "ŝ", "hcirc": "ĥ", "ubreve": "ŭ",
            "Jcirc": "Ĵ", "Gcirc": "Ĝ", "Ccirc": "Ĉ", "Scirc": "Ŝ", "Hcirc": "Ĥ", "Ubreve": "Ŭ"}
ENDINGS = (("ojn", "o"), ("ajn", "a"), ("oj", "o"), ("aj", "a"), ("on", "o"), ("an", "a"), ("en", "e"),
           ("as", "i"), ("is", "i"), ("os", "i"), ("us", "i"))
VERB_ENDINGS = ("as", "is", "os", "us", "u")

# The words that take a plural or an accusative without being nouns or adjectives: the personal pronouns, the
# correlatives in -o, -a and -u, and "unu" ("min" mi, "kion" kio, "ĉiujn" ĉiu, "unuj" unu)
DECLINED = ({"mi", "ni", "vi", "ci", "li", "ŝi", "ĝi", "si", "ili", "oni", "unu"} |
            {start + end for start in ("i", "ki", "ti", "ĉi", "neni") for end in "oau"})

# The letters with a circumflex or breve as some texts of the corpus have them: the x-system ("cxar"), and two
# encodings read wrong: Latin-3 as Latin-1 ("þi", "æu") and old Esperanto fonts ("ÿi", "çar", "¸i", "îus",
# "ankaû"). A form fixed this way only counts if it is then a word of Reta Vortaro's, so a French "garçon",
# "garĉon", counts for nothing
X_SYSTEM = {"cx": "ĉ", "gx": "ĝ", "hx": "ĥ", "jx": "ĵ", "sx": "ŝ", "ux": "ŭ"}
MISREAD = str.maketrans({"æ": "ĉ", "ø": "ĝ", "¶": "ĥ", "¼": "ĵ", "þ": "ŝ", "ý": "ŭ",
                         "Æ": "Ĉ", "Ø": "Ĝ", "Þ": "Ŝ", "Ý": "Ŭ",
                         "ç": "ĉ", "¸": "ĝ", "î": "ĵ", "ÿ": "ŝ", "û": "ŭ", "ǔ": "ŭ",
                         "Ç": "Ĉ", "Î": "Ĵ", "Ÿ": "Ŝ", "Û": "Ŭ", "Ǔ": "Ŭ"})
LETTERS = re.compile(r"[a-zĉĝĥĵŝŭA-ZĈĜĤĴŜŬ]+")


def corpus_form(token):
    """A token of the corpus as Esperanto letters, or None: "cxar" and "çar" as "ĉar", "ﬁlmo" as "filmo", "mi."
    as "mi" """
    # Before NFKC, which makes the cedilla "¸" a space and a combining cedilla
    token = unicodedata.normalize("NFKC", token.translate(MISREAD))
    if token.endswith(".") and not token.endswith(".."):
        token = token[:-1]
    token = re.sub(r"[cghjsuCGHJSU][xX]", lambda m: X_SYSTEM[m.group(0).lower()].upper()
                   if m.group(0)[0].isupper() else X_SYSTEM[m.group(0).lower()], token)
    return token if LETTERS.fullmatch(token) else None


def base(word, heads=frozenset(), name=False):
    """A form of a word as its headword: "hundojn" as "hundo", "kuris" as "kuri", "iru" as "iri", "min" as "mi",
    "kiujn" as "kiu". A headword of Reta Vortaro stays itself ("tamen", not "tame"; "neniu", not "nenii"; "plus",
    not "pli"; "jen", not "je"; "reen", not "ree"), except the plural or accusative of another one: "homoj" is
    "homo" too, "ĉiuj" "ĉiu" (main() also counts it for itself). [name]: a form most often written with a capital,
    a name rather than a verb: "Boris", not "bori" """
    word = word.lower()
    for ending in ("jn", "j", "n"):
        form = word[:-len(ending)]
        if word.endswith(ending) and form in DECLINED:
            return form
    if word in heads:
        for ending in ("jn", "j", "n"):
            form = word[:-len(ending)]
            if word.endswith(ending) and form in heads and len(form) >= 3 and form[-1] in "oa":
                return form
        return word
    for ending, replacement in ENDINGS:
        if word.endswith(ending) and len(word) > len(ending) + 1:
            if name and ending in VERB_ENDINGS:
                return word
            return word[:-len(ending)] + replacement
    if word.endswith("u") and len(word) > 2 and not name:
        return word[:-1] + "i"
    return word


def text(xml):
    xml = re.sub(r"&(\w+);", lambda m: ENTITIES.get(m.group(1), m.group(0)), xml)
    return html.unescape(re.sub(r"\s+", " ", re.sub(r"<[^>]+>", " ", xml))).replace("\xa0", " ").strip()


def kaps(article):
    """The contents of the headwords (<kap>) of an article, without the ones inside them: each with the contents
    of its variants (<var><kap>), "abol<tld/>o" and ["<tld var="c"/>o"]"""
    out = []
    depth, start = 0, 0
    for m in re.finditer(r"<kap>|</kap>", article):
        if m.group(0) == "<kap>":
            if depth == 0:
                start = m.end()
            depth += 1
        else:
            depth -= 1
            if depth == 0:
                content = article[start:m.start()]
                variants = re.findall(r"<var>\s*<kap>(.*?)</kap>\s*</var>", content, re.S)
                out.append((re.sub(r"<var>.*?</var>", "", content, flags=re.S), variants))
    return out


def head_text(head, roots):
    """A headword's text, its root in place of <tld/>: the variant's root for <tld var="c"/>, its first letter
    changed for <tld lit="K"/>; the ending after the root's slash part of the word ("<rad>buda</rad>/o" is
    "budao", not "buda" and "o")"""
    head = re.sub(r"<fnt>.*?</fnt>|<ofc>.*?</ofc>", "", head, flags=re.S)

    def tld(m):
        var = re.search(r'var="([^"]*)"', m.group(0))
        lit = re.search(r'lit="([^"]*)"', m.group(0))
        root = roots.get(var.group(1) if var else None, roots.get(None, ""))
        return (lit.group(1) + root[1:]) if lit and root else root
    head = re.sub(r"<tld[^>]*/>", tld, head)
    return re.sub(r"\s*/\s*", "", text(head))


def words_of(head_text_):
    return [w for w in (w.strip().lower() for w in head_text_.split(",")) if w and " " not in w]


def headword_groups():
    """The headwords of Reta Vortaro, each with its variants (<var>) after it: ["teĥnika", "teknika"]; a
    headword of several words separated by commas ("sendepende, ĉu … aŭ …"), each on its own"""
    groups = []
    for name in sorted(os.listdir(REVO)):
        if not name.endswith(".xml"):
            continue
        with open(os.path.join(REVO, name), encoding="utf-8") as f:
            article = f.read()
        roots = {}
        for attrs, root in re.findall(r"<rad([^>]*)>(.*?)</rad>", article, re.S):
            var = re.search(r'var="([^"]*)"', attrs)
            roots.setdefault(var.group(1) if var else None, text(root))
        for head, variants in kaps(article):
            main = words_of(head_text(head, roots))
            groups += [[word] for word in main[:-1]]
            group = main[-1:]
            for variant in variants:
                group += words_of(head_text(variant, roots))
            if group:
                groups.append(group)
    return groups


def headwords():
    return {word for group in headword_groups() for word in group}


def main():
    if len(sys.argv) != 2:
        sys.exit("Usage: scripts/frequency.py <words file>")
    groups = headword_groups()
    words = {word for group in groups for word in group}
    # Each form, small letters, with how often it is written with a capital
    forms = collections.Counter()
    capitals = collections.Counter()
    with open(sys.argv[1], encoding="utf-8", errors="replace") as f:
        for line in f:
            fields = line.rstrip("\n").split("\t")
            if len(fields) >= 3 and fields[2].isdigit():
                form = corpus_form(fields[1])
                if form:
                    forms[form.lower()] += int(fields[2])
                    if form[0].isupper():
                        capitals[form.lower()] += int(fields[2])
    counts = collections.Counter()
    for form, n in forms.items():
        word = base(form, words, name=capitals[form] > 0.8 * n)
        counts[word] += n
        # A headword counted under another one, "homoj" under "homo", also for itself
        if form in words and word != form:
            counts[form] += n
    size = sum(forms.values())
    total = {word: count * 1e6 / size for word, count in counts.items()}
    # A headword with its variants: their uses too, as the app looks up the first one ("teĥnika, teknika"); not
    # a variant that is a headword of its own too: "aŭ", a variant of the cry "aj", is the conjunction
    mains = {group[0] for group in groups}
    for group in groups:
        variants = {v for v in group[1:] if v != group[0] and v not in mains}
        if variants:
            total[group[0]] = total.get(group[0], 0) + sum(total.get(v, 0) for v in variants)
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
