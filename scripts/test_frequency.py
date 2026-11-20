#!/usr/bin/env python3
# Tests of scripts/frequency.py. From the root of the repository:
#   python3 -m unittest scripts/test_frequency.py
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import frequency  # noqa: E402

HEADS = {"tamen", "neniu", "kelkaj", "kelka", "homo", "homoj", "reen", "ree", "kien", "kie", "plus", "pli", "jen",
         "je", "nun", "nu", "kiu", "mi", "hundo", "kuri", "iri", "unu"}


class BaseTest(unittest.TestCase):
    def test_inflected_forms(self):
        self.assertEqual(frequency.base("hundojn", HEADS), "hundo")
        self.assertEqual(frequency.base("kuris", HEADS), "kuri")
        self.assertEqual(frequency.base("iru", HEADS), "iri")
        self.assertEqual(frequency.base("hejmen", HEADS), "hejme")

    def test_pronouns_and_correlatives(self):
        self.assertEqual(frequency.base("min", HEADS), "mi")
        self.assertEqual(frequency.base("kiujn", HEADS), "kiu")
        self.assertEqual(frequency.base("ĉion", HEADS), "ĉio")
        self.assertEqual(frequency.base("unuj", HEADS), "unu")

    def test_headwords_that_look_inflected_stay(self):
        for word in ("tamen", "neniu", "plus", "jen", "nun", "reen", "kien"):
            self.assertEqual(frequency.base(word, HEADS), word)

    def test_plural_headword_of_another(self):
        self.assertEqual(frequency.base("homoj", HEADS), "homo")
        self.assertEqual(frequency.base("kelkaj", HEADS), "kelka")

    def test_names_are_not_verbs(self):
        self.assertEqual(frequency.base("Boris", HEADS, name=True), "boris")
        self.assertEqual(frequency.base("boris", HEADS), "bori")


class CorpusFormTest(unittest.TestCase):
    def test_other_ways_of_writing_the_letters(self):
        self.assertEqual(frequency.corpus_form("cxar"), "ĉar")
        self.assertEqual(frequency.corpus_form("Sxi"), "Ŝi")
        self.assertEqual(frequency.corpus_form("çar"), "ĉar")
        self.assertEqual(frequency.corpus_form("¸i"), "ĝi")
        self.assertEqual(frequency.corpus_form("ÿi"), "ŝi")
        self.assertEqual(frequency.corpus_form("îus"), "ĵus")
        self.assertEqual(frequency.corpus_form("ankaû"), "ankaŭ")
        self.assertEqual(frequency.corpus_form("þi"), "ŝi")
        self.assertEqual(frequency.corpus_form("ﬁlmo"), "filmo")

    def test_a_final_full_stop_and_other_tokens(self):
        self.assertEqual(frequency.corpus_form("mi."), "mi")
        self.assertIsNone(frequency.corpus_form("..."))
        self.assertIsNone(frequency.corpus_form("2012"))


class HeadwordTest(unittest.TestCase):
    ROOTS = {None: "teĥnik", "k": "teknik"}

    def test_slash_ending_belongs_to_the_word(self):
        self.assertEqual(frequency.head_text("<rad>buda</rad>/o", {None: "buda"}), "budao")

    def test_variant_root_and_letter(self):
        self.assertEqual(frequency.head_text('<tld var="k"/>a', self.ROOTS), "teknika")
        self.assertEqual(frequency.head_text('<tld lit="K"/>o', {None: "ĥimer"}), "Kimero")

    def test_variants_apart_from_the_headword(self):
        [(head, variants)] = frequency.kaps('<kap><tld/>a, <var><kap><tld var="k"/>a</kap></var></kap>')
        self.assertEqual(frequency.words_of(frequency.head_text(head, self.ROOTS)), ["teĥnika"])
        self.assertEqual([frequency.head_text(v, self.ROOTS) for v in variants], ["teknika"])

    def test_non_breaking_space_is_a_space(self):
        self.assertEqual(frequency.words_of(frequency.head_text("ha&#160;ha", {})), [])


if __name__ == "__main__":
    unittest.main()
