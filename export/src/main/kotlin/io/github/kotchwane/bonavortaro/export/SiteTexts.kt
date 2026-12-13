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

package io.github.kotchwane.bonavortaro.export

/**
 * The website's own versions of the app's texts (strings.xml) that say
 * what only the app does: "tuŝu", "tenu premita", the folded examples,
 * "Fontoj" at the end of an article (user, 2026-12-06: "Kiel uzi la apon",
 * but it's a website). AppStrings gives these instead; the app keeps its
 * own. Same markup: "*italics*", and "_italics_" in the guide, whose "*"
 * would be a wildcard.
 */
val SITE_TEXTS = mapOf(
    "guide_title" to "Kiel uzi Bonan vortaron",
    "guide_languages" to "La langetoj EO, FR… elektas la lingvon de la serĉo. Se nenio troviĝas en ĝi, la serĉo daŭras " +
        "en la aliaj lingvoj, de maldekstre dekstren. Vi aldonas lingvon per la butono „+“ apud la langetoj, aŭ en la " +
        "agordoj. Por ŝanĝi la ordon, trenu langeton flanken; por forigi ĝin, trenu ĝin malsupren, en la rubujon. " +
        "Per tuŝekrano, unue tenu la langeton premita.",
    "guide_typing" to "Vi povas tajpi „cx“ por „ĉ“ (same gx, hx, jx, sx, ux), kaj ignori la supersignojn: _cevalo_ " +
        "trovas „ĉevalo“, kaj _coeur_ trovas la francan „cœur“. Ankaŭ vorto kun finaĵoj troviĝas: _kuris_ trovas „kuri“.",
    "guide_guess" to "Se vorto ne estas en la vortaro, la serĉo en Esperanto proponas, el kiuj radikoj kaj afiksoj ĝi " +
        "eble konsistas: _kafejestro_ estas eble „kafej + estro“. Alklaku parton por legi ĝian artikolon. " +
        "Tio estas diveno, ne difino.",
    "guide_history" to "Kiam nenio estas tajpita, la serĉo montras la vortojn, kiujn vi laste malfermis. La butono „×“ " +
        "apud vorto forigas ĝin, kaj „Forviŝi la historion“ forigas ĉiujn. En la agordoj vi povas malŝalti la " +
        "historion. Ĝi restas nur en via retumilo.",
    "guide_links" to "La substrekitaj vortoj kondukas al aliaj artikoloj. Post ĉiu ekzemplo staras ĝia fonto, la aŭtoro " +
        "kaj la verko; vi povas kaŝi la fontojn en la agordoj. La signo ↗ montras ligilon al paĝo ekster Bona " +
        "vortaro: la verko, Vikipedio aŭ Reta Vortaro.",
    "guide_translations" to "La tradukoj aperas en la lingvoj elektitaj en la agordoj („Tradukoj en la artikoloj“), en " +
        "ilia ordo; „+ N lingvoj“ montras la aliajn. La tradukoj de la tuta vorto venas unue, poste tiuj de ĉiu senco, " +
        "kun ĝia numero. Post la tradukoj de la vorto venas tiuj de ĝiaj ekzemploj, ĉiu post sia ekzemplo, kaj ankaŭ " +
        "ili troviĝas per la serĉo: _bonjour_ kondukas al „saluton!“, ĉe „saluto“. La vorto, al kiu kondukas serĉita " +
        "traduko, estas emfazita dum momento.",
    "guide_vikivortaro" to "La vortoj kaj tradukoj, kiujn Reta Vortaro ne havas, venas el Vikivortaro (CC BY-SA 4.0): " +
        "ili estas punktite substrekitaj (en la serĉo, la tradukitaj vortoj), kaj ne grasaj, se Reta Vortaro ne " +
        "havas ilin. Metu la muson sur tian vorton, aŭ tuŝu ĝin, por scii, de kie ĝi venas; en la artikoloj, la " +
        "veziko ankaŭ ligas al ĝia paĝo en Vikivortaro, kie vi povas kontroli aŭ korekti ĝin. La esperantaj difinoj " +
        "de kelkcent vortoj aperas por ĉiuj; la vortoj kaj tradukoj en alia lingvo (la franca, la angla, la germana) " +
        "nur, se tiu lingvo estas inter la tradukoj en la agordoj. Kelkaj komputilaj vortoj venas same el Komputeko " +
        "(CC BY-SA 4.0), kun siaj anglaj tradukoj.",
    "guide_official" to "La etikedoj „Fundamento“ kaj „9a Oficiala Aldono“ montras, ke radiko aŭ vorto estas oficiala, " +
        "kaj ekde kiam. Alklaku ilin por scii pli kaj vidi la listojn.",
    "guide_neighbours" to "Sub la titolo de ĉiu artikolo, ligilo kondukas al ĝi en Reta Vortaro. Fine de la artikolo, " +
        "„Foliumi la vortaron“ montras la antaŭan kaj la sekvan radikojn, por legi la vortaron de radiko al " +
        "radiko, kiel presitan vortaron, kaj „hazarda radiko“ malfermas radikon, kiun vi ne serĉis, kiel la sama " +
        "butono sur la hejmpaĝo.",
    /* Reta Vortaro first, which nearly all of it is (user, 2026-12-06) */
    "about_intro" to "*Bona vortaro* estas alia maniero legi la Retan Vortaron (ReVo), la grandan liberan vortaron de " +
        "Esperanto, kiun verkas ĝiaj volontulaj redaktantoj: preskaŭ ĉio, kion vi legas ĉi tie, venas el ĝi. Bona " +
        "vortaro ekzistas kiel retejo kaj kiel Android-apo, kun la tradukoj de ReVo en pli ol 170 lingvoj.",
    "about_rajki" to "La deveno de la vortoj, kiun vi povas malŝalti en la agordoj, venas el la „Etimologia Vortaro de " +
        "Esperanto“ de András Rajki (2006), publikigita kiel publika havaĵo (CC0 1.0), kaj el la sekcioj " +
        "„Deveno“ de Vikivortaro (eo.wiktionary.org, CC BY-SA 4.0). Ĝi estas montrata kiel ĝi estas, nur " +
        "skribita en Esperanto (ekzemple la nomoj de la lingvoj), kaj neniu kontrolis ĝin por Bona vortaro.",
    "contribute_why" to "Bona vortaro mem ne ŝanĝas la vortaron: ĝi montras la tekstojn de siaj fontoj, kaj ĉiu fonto " +
        "havas sian propran redaktilon, siajn kontojn kaj sian kontrolon de la ŝanĝoj.",
    "contribute_revo" to "Preskaŭ ĉio venas el la Reta Vortaro (ReVo). Sub la titolo de ĉiu artikolo, la ligilo " +
        "„Reta Vortaro“ malfermas la artikolon en la retejo de ReVo. Por redakti, oni senpage registriĝas kiel redaktanto; poste " +
        "simplaj korektoj, ekzemple aldoni tradukon en via lingvo, eblas per la formularo „redakti“ sub ĉiu " +
        "artikolo, kaj la aliaj redaktantoj relegas la ŝanĝojn. Por aldoni novan vorton, ReVo petas almenaŭ du " +
        "fontojn, el kiuj almenaŭ unu ne estu vortaro.",
    "contribute_viki" to "La vortoj kaj tradukoj kun punktita substreko, kelkaj difinoj kaj la devenoj markitaj " +
        "„Vikivortaro“ venas el Vikivortaro, la libera vortaro, kiun ĉiu povas redakti, kun aŭ sen konto. En la " +
        "artikoloj, la veziko de tia vorto ligas al ĝia paĝo, kie vi povas korekti aŭ kompletigi ĝin; la komunumo " +
        "de Vikivortaro kontrolas la ŝanĝojn.",
    "contribute_app_title" to "Eraro en Bona vortaro mem",
    "contribute_app" to "Se la eraro venas de *Bona vortaro* mem (vorto mise montrita, serĉo, kiu ne trovas, ideo por " +
        "la retejo aŭ la apo), skribu al ĝi ĉe GitHub (necesas konto). Ĝia fontkodo estas libera: ankaŭ al ĝi vi povas " +
        "kontribui.",
    "name_tribute" to "La nomo de ĉi tiu vortaro omaĝas al *La bona lingvo*, la libro de Claude Piron (1927–2008), " +
        "psikologo, tradukisto kaj verkisto. En ĝi li montras, ke Esperanto estas plej klara kaj plej bela, kiam oni " +
        "uzas ĝiajn simplajn radikojn kaj ĝian riĉan vortfaradon, anstataŭ prunti novajn vortojn kaj enkonduki " +
        "novajn radikojn.",
)
