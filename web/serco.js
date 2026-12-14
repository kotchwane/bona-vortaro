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

/*
 * The script of every page, the search page and the articles:
 * - the search as one types, as in the app: the results are fetched again
 *   at each pause in the typing (index.php?parto=1 gives them alone) and
 *   take the place of the page, an article's too; the address follows;
 * - the settings, as the app's, kept in this browser only: the languages
 *   of the search and of the translations (by default the browser's), and
 *   whether to show the origins of the words and the sources of examples.
 * Without JavaScript, the form searches when it is sent, in the browser's
 * languages, and the cards show all their translations.
 */
(() => {
  const form = document.getElementById('serco');
  const main = document.querySelector('main');
  if (!form || !main || !window.fetch)
    return;
  const word = form.elements.q;
  const clear = form.querySelector('.vakigi');
  const gear = document.querySelector('.agordoj-butono');
  const root = document.documentElement;
  /* The search page, from any page: "./" or "../" */
  const searchPage = new URL(form.getAttribute('action'), location.href);
  /* An article: emptying the field brings it back */
  const article = main.querySelector('article') ? { html: main.innerHTML, address: location.href, title: document.title } : null;

  /* Waits for a pause in the typing: one search, not one per letter */
  const PAUSE = 150;
  const KEY = 'bonavortaro-agordoj';
  let timer = null;
  let running = null;
  /* The tab the reader chose, searched first while they type, as in the
   * app; none at first: Esperanto, then their languages */
  let chosenTab = null;
  /* The languages of the address, a link someone shared: kept until the
   * reader changes theirs in the settings */
  let pageLanguages = new URLSearchParams(location.search).get('l');

  /* ---- The settings ---- */

  /* The browser's languages, "fr-FR" as "fr" */
  function browserLanguages() {
    const codes = (navigator.languages && navigator.languages.length ? navigator.languages : [navigator.language || 'en'])
      .map(language => language.toLowerCase().split('-')[0])
      .filter(code => code && code !== 'eo');
    return [...new Set(codes)].slice(0, 5).concat(codes.length ? [] : ['en']);
  }

  function readSettings() {
    let kept = {};
    try { kept = JSON.parse(localStorage.getItem(KEY) || '{}') || {}; } catch (e) { /* none */ }
    return {
      serco: Array.isArray(kept.serco) ? kept.serco : browserLanguages(),
      tradukoj: Array.isArray(kept.tradukoj) ? kept.tradukoj : browserLanguages(),
      langeto: typeof kept.langeto === 'string' ? kept.langeto : null,
      deveno: kept.deveno !== false,
      historio: kept.historio !== false,
      /* Whether the reader chose their translation languages, rather than
       * keeping the browser's; and whether each card offers the others,
       * "+ N lingvoj": by default only until they chose */
      tradukojElektitaj: kept.tradukojElektitaj === true,
      aliajLingvoj: typeof kept.aliajLingvoj === 'boolean' ? kept.aliajLingvoj : null,
      /* The app's Etoso: "sistemo", "hela" or "malhela"; and the text
       * size, 2 to 9, as the app's (5: 100 %, each step 1.2 times) */
      etoso: ['hela', 'malhela'].includes(kept.etoso) ? kept.etoso : 'sistemo',
      grandeco: Number.isInteger(kept.grandeco) && kept.grandeco >= 2 && kept.grandeco <= 9 ? kept.grandeco : 5,
      fontoj: kept.fontoj !== false,
      kept: Object.keys(kept).length > 0,
    };
  }

  let settings = readSettings();
  chosenTab = new URLSearchParams(location.search).get('en') ?? rememberedTab();

  /* The last tab chosen, as the app reopens at it; if it is still one of
   * the reader's languages */
  function rememberedTab() {
    const tab = settings.langeto;
    return tab && (tab === 'eo' || settings.serco.includes(tab)) ? tab : null;
  }

  function saveSettings() {
    const { kept, ...saved } = settings;
    try { localStorage.setItem(KEY, JSON.stringify(saved)); } catch (e) { /* for this page only */ }
    settings.kept = true;
  }

  /* The text size in percent, as the app's textScale */
  const scale = size => Math.round(100 * Math.pow(1.2, size - 5));

  /* Whether the page is dark now: by the reader's choice, else the system's */
  const dark = () => settings.etoso === 'malhela' ||
    (settings.etoso === 'sistemo' && window.matchMedia('(prefers-color-scheme: dark)').matches);

  /* What the settings change in the page itself */
  function applySettings() {
    root.classList.toggle('sen-deveno', !settings.deveno);
    root.classList.toggle('sen-fontoj', !settings.fontoj);
    if (settings.etoso === 'sistemo')
      root.removeAttribute('data-etoso');
    else
      root.setAttribute('data-etoso', settings.etoso);
    root.style.fontSize = settings.grandeco === 5 ? '' : `${scale(settings.grandeco)}%`;
    showTranslations();
  }

  /* Whether each card offers the other languages, "+ N lingvoj": as the
   * reader set it, else only until they chose their languages */
  const offerOthers = () => settings.aliajLingvoj ?? !settings.tradukojElektitaj;

  /* In each card of an article, the translations in the reader's languages,
   * in their order; the others behind "+ N lingvoj" in each card, or, once
   * the reader chose their languages, behind one link at the end */
  function showTranslations() {
    const chosen = settings.tradukoj;
    const offer = offerOthers();
    main.querySelector('.ciuj-lingvoj')?.remove();
    const hidden = new Set();
    for (const box of main.querySelectorAll('.tradukoj')) {
      box.querySelector('.pliaj-lingvoj')?.remove();
      box.querySelector('.neniu-traduko')?.remove();
      const lines = [...box.querySelectorAll('.traduko')];
      const rank = line => { const at = chosen.indexOf(line.dataset.lingvo); return at < 0 ? chosen.length : at; };
      const sorted = lines.map((line, at) => ({ line, at })).sort((a, b) => rank(a.line) - rank(b.line) || a.at - b.at).map(it => it.line);
      for (const line of sorted) {
        line.classList.toggle('kasxita', !chosen.includes(line.dataset.lingvo));
        box.append(line);
      }
      const others = sorted.filter(line => !chosen.includes(line.dataset.lingvo));
      box.hidden = false;
      if (others.length === 0)
        continue;
      for (const line of others)
        hidden.add(line.dataset.lingvo);
      const languages = `${others.length} ${others.length === 1 ? 'lingvo' : 'lingvoj'}`;
      if (!offer) {
        /* Nothing in the reader's languages: said once, the others a tap away */
        if (others.length === lines.length) {
          const none = element('button', { type: 'button', class: 'neniu-traduko', 'aria-expanded': 'false' },
            `Neniu traduko en viaj lingvoj · ${others.length} ${others.length === 1 ? 'alia' : 'aliaj'}`);
          none.addEventListener('click', () => {
            for (const line of others)
              line.classList.remove('kasxita');
            none.remove();
          });
          box.append(none);
        }
        continue;
      }
      /* Shows the others, then hides them again */
      const more = element('button', { type: 'button', class: 'pliaj-lingvoj', 'aria-expanded': 'false' });
      const folded = others.length < lines.length ? `+ ${languages}` : `Montri la tradukojn (${languages})`;
      more.textContent = folded;
      more.addEventListener('click', () => {
        const open = more.getAttribute('aria-expanded') !== 'true';
        for (const line of others)
          line.classList.toggle('kasxita', !open);
        more.setAttribute('aria-expanded', String(open));
        more.textContent = open ? 'Kaŝi la aliajn lingvojn' : folded;
      });
      box.append(more);
    }
    /* The reader chose: one link for the whole article, at its end */
    const end = main.querySelector('article .fonto-artikolo');
    if (!offer && hidden.size > 0 && end) {
      const all = element('button', { type: 'button', class: 'ligilo', 'aria-expanded': 'false' });
      const label = `${hidden.size} ${hidden.size === 1 ? 'lingvo' : 'lingvoj'}`;
      all.textContent = label;
      const line = element('p', { class: 'ciuj-lingvoj' }, 'Ĉiuj tradukoj de la artikolo: ', all);
      all.addEventListener('click', () => {
        const open = all.getAttribute('aria-expanded') !== 'true';
        for (const line of main.querySelectorAll('.traduko'))
          if (!chosen.includes(line.dataset.lingvo))
            line.classList.toggle('kasxita', !open);
        main.querySelectorAll('.neniu-traduko').forEach(it => { it.hidden = open; });
        all.setAttribute('aria-expanded', String(open));
        all.textContent = open ? 'kaŝi la aliajn lingvojn' : label;
      });
      end.before(line);
    }
  }

  /* The names of the languages, written by the export */
  let names = null;
  function languageNames() {
    names = names || fetch(new URL('lingvoj.json', searchPage)).then(answer => answer.json()).catch(() => ({}));
    return names;
  }

  function element(tag, attributes = {}, ...children) {
    const made = document.createElement(tag);
    for (const [name, value] of Object.entries(attributes))
      if (name === 'class') made.className = value;
      else if (name.startsWith('on')) made.addEventListener(name.slice(2), value);
      else made.setAttribute(name, value);
    made.append(...children);
    return made;
  }

  /* A list of languages to order, remove from and add to; [added] and
   * [removed] tell the others */
  function languageList(key, all, changed, added = () => {}, removed = () => {}) {
    const list = element('ol', { class: 'lingvo-listo' });
    const add = element('select', { 'aria-label': 'Aldoni lingvon' });
    /* The control to focus after drawing again: the same one on the item
     * moved, the next item's after a removal */
    let focus = null;
    function draw() {
      const chosen = settings[key].filter(code => code in all);
      const button = (code, action, label, title, sign, click, disabled) => {
        const made = element('button', { type: 'button', class: 'ikono', 'data-kodo': code, 'data-ago': action,
          'aria-label': label, title, onclick: click }, sign);
        made.disabled = disabled;
        return made;
      };
      list.replaceChildren(...chosen.map((code, at) => element('li', {},
        element('span', { class: 'nomo-de-lingvo' }, all[code]),
        button(code, 'supren', `${all[code]}: supren`, 'Supren', '↑', () => move(at, -1, 'supren'), at === 0),
        button(code, 'malsupren', `${all[code]}: malsupren`, 'Malsupren', '↓', () => move(at, 1, 'malsupren'), at === chosen.length - 1),
        button(code, 'forigi', `Forigi ${all[code]}`, 'Forigi', '×', () => {
          const next = chosen[at + 1] ?? chosen[at - 1];
          focus = next ? [next, 'forigi'] : null;
          settings[key] = chosen.filter(it => it !== code);
          removed(code);
          done();
        }, false))));
      if (chosen.length === 0)
        list.append(element('li', { class: 'malplena' }, 'Neniu lingvo'));
      add.replaceChildren(element('option', { value: '' }, '+ Aldoni lingvon…'),
        ...Object.entries(all).filter(([code]) => !chosen.includes(code)).map(([code, name]) => element('option', { value: code }, name)));
      function move(at, by, action) {
        const to = at + by;
        if (to < 0 || to >= chosen.length)
          return;
        focus = [chosen[at], action];
        [chosen[at], chosen[to]] = [chosen[to], chosen[at]];
        settings[key] = chosen;
        done();
      }
    }
    function done() {
      settings.tradukojElektitaj = true;
      saveSettings();
      draw();
      const [code, action] = focus || [];
      const target = code && list.querySelector(`[data-kodo="${code}"][data-ago="${action}"]`);
      (target && !target.disabled ? target : code ? list.querySelector(`[data-kodo="${code}"]:not(:disabled)`) : add)?.focus();
      focus = null;
      changed();
    }
    add.addEventListener('change', () => {
      if (add.value) {
        const code = add.value;
        settings[key] = settings[key].filter(known => known in all).concat([code]);
        focus = [code, 'forigi'];
        added(code);
        done();
      }
    });
    draw();
    return { elements: [list, add], draw };
  }

  function checkbox(key, label, changed = () => {}, value = () => settings[key]) {
    const box = element('input', { type: 'checkbox' });
    box.checked = value();
    box.addEventListener('change', () => {
      settings[key] = box.checked;
      saveSettings();
      applySettings();
      changed();
    });
    return element('label', { class: 'elekto' }, box, ' ', label);
  }

  /* Laŭ la sistemo, Hela, Malhela, as the app's */
  function themeChoice() {
    const choices = element('div', { class: 'elektoj', role: 'radiogroup', 'aria-label': 'Etoso' });
    for (const [value, label] of [['sistemo', 'Laŭ la sistemo'], ['hela', 'Hela'], ['malhela', 'Malhela']]) {
      const input = element('input', { type: 'radio', name: 'etoso', value });
      input.checked = settings.etoso === value;
      input.addEventListener('change', () => {
        settings.etoso = value;
        saveSettings();
        applySettings();
      });
      choices.append(element('label', { class: 'elekto' }, input, ' ', label));
    }
    return choices;
  }

  /* The text of the articles and of the lists of words, as the app's */
  function textSize() {
    const value = element('span', {});
    const input = element('input', { type: 'range', min: '2', max: '9', step: '1', 'aria-label': 'Grandeco de la teksto' });
    input.value = String(settings.grandeco);
    const show = () => { value.textContent = settings.grandeco === 5 ? `Defaŭlta (${scale(5)} %)` : `${scale(settings.grandeco)} %`; };
    input.addEventListener('input', () => {
      settings.grandeco = Number(input.value);
      saveSettings();
      applySettings();
      show();
    });
    show();
    return element('div', {}, element('div', { class: 'grandeco' }, input, value),
      element('p', { class: 'ekzemplo' }, 'Ekzemplo: Eĥoŝanĝo ĉiuĵaŭde.'));
  }

  let dialog = null;
  /* The width from which the settings are a panel beside the page */
  const WIDE = '(min-width: 1000px)';
  /* Closed by sliding away, as it came (stilo.css), then really closed;
   * at once for those who want less motion */
  function closeSettings() {
    if (!dialog?.open || dialog.classList.contains('eliras'))
      return;
    const closing = dialog;
    /* The page slides back at the same time */
    root.classList.remove('kun-panelo');
    closing.classList.add('eliras');
    const done = () => {
      if (!closing.open)
        return;
      closing.classList.remove('eliras');
      closing.close();
    };
    if (getComputedStyle(closing).animationName === 'none')
      done();
    else {
      closing.addEventListener('animationend', done, { once: true });
      /* If the animation never ends (a hidden tab) */
      setTimeout(done, 400);
    }
  }

  async function openSettings() {
    /* The gear again: closed */
    if (dialog?.open) {
      closeSettings();
      return;
    }
    const all = await languageNames();
    dialog?.remove();
    /* As in the app, a language added to the search is shown in the
     * translations too, and leaves them with it */
    const translations = languageList('tradukoj', all, showTranslations);
    const searched = languageList('serco', all, () => { pageLanguages = null; if (!article || word.value.trim() !== '') search(); },
      code => { if (!settings.tradukoj.includes(code)) settings.tradukoj = settings.tradukoj.concat([code]); after(); },
      code => { settings.tradukoj = settings.tradukoj.filter(it => it !== code); after(); });
    function after() {
      translations.draw();
      showTranslations();
    }
    dialog = element('dialog', { class: 'agordoj', 'aria-labelledby': 'agordoj-titolo' },
      element('form', { method: 'dialog' },
        element('h2', { id: 'agordoj-titolo', tabindex: '-1' }, 'Agordoj'),
        element('section', {},
          element('h3', {}, 'La lingvoj de la serĉo'),
          element('p', { class: 'klarigo' }, 'Post Esperanto, la serĉo provas ĉi tiujn lingvojn, laŭ ilia ordo.'),
          ...searched.elements),
        element('section', {},
          element('h3', {}, 'Tradukoj en la artikoloj'),
          element('p', { class: 'klarigo' }, 'La tradukoj en ĉi tiuj lingvoj aperas sub ĉiu vorto; „+ N lingvoj“ montras la aliajn.'),
          ...translations.elements,
          checkbox('aliajLingvoj', 'Proponi la aliajn lingvojn sub ĉiu vorto', showTranslations, offerOthers),
          element('p', { class: 'klarigo' }, 'Antaŭ ol vi elektas viajn lingvojn, ĉiu vorto proponas „+ N lingvoj“; poste, unu ligilo fine de la artikolo montras ĉiujn.')),
        element('section', {},
          checkbox('deveno', 'Montri la devenon de la vortoj'),
          checkbox('fontoj', 'Montri la fontojn de la ekzemploj')),
        element('section', {},
          element('h3', {}, 'Etoso'),
          themeChoice(),
          element('h3', {}, 'Grandeco de la teksto'),
          textSize()),
        element('section', {},
          element('h3', {}, 'Historio'),
          checkbox('historio', 'Konservi la historion', () => { if (!settings.historio) clearHistory(); showHistory(); }),
          element('p', { class: 'klarigo' }, 'La vortoj, kiujn vi malfermas el la serĉo, aperas sub „Lastaj serĉoj“. Malŝalti ĝin ankaŭ forviŝas ĝin.')),
        element('section', {},
          element('h3', {}, 'Pri'),
          element('ul', { class: 'pri-listo' }, ...[
            ['pri/apo.html', 'Pri Bona vortaro'], ['pri/gvidilo.html', 'Kiel uzi Bonan vortaron'],
            ['pri/nomo.html', 'Kial „Bona vortaro“?'], ['pri/kontribui.html', 'Plibonigi la vortaron'],
            ['pri/oficialeco.html', 'Oficialeco de la vortoj'], ['pri/privateco.html', 'Privateco'],
          ].map(([page, label]) => element('li', {}, element('a', { href: new URL(page, searchPage).href }, label))))),
        element('p', { class: 'klarigo' }, 'La agordoj restas nur en ĉi tiu retumilo.'),
        element('button', { class: 'fermi', value: 'fermi' }, 'Fermi')));
    /* "Fermi" too slides it away */
    dialog.querySelector('form').addEventListener('submit', event => { event.preventDefault(); closeSettings(); });
    dialog.addEventListener('close', () => gear?.focus());
    document.body.append(dialog);
    /* On a wide screen, a panel beside the page, which stays visible and
     * shows each change at once; on a phone, a sheet over it */
    if (window.matchMedia(WIDE).matches) {
      dialog.classList.add('panelo');
      /* The page beside it, not under it */
      root.classList.add('kun-panelo');
      /* A click outside closes it: each change is already kept */
      const outsidePanel = event => {
        if (dialog?.open && !dialog.contains(event.target) && !event.target.closest('.agordoj-butono'))
          closeSettings();
      };
      document.addEventListener('pointerdown', outsidePanel, true);
      dialog.addEventListener('close', () => {
        root.classList.remove('kun-panelo');
        document.removeEventListener('pointerdown', outsidePanel, true);
      });
      dialog.show();
      dialog.addEventListener('keydown', event => { if (event.key === 'Escape') { closeSettings(); gear?.focus(); } });
    } else {
      /* A click on the darkened page around it closes it, as Esc does */
      dialog.addEventListener('click', event => { if (event.target === dialog) closeSettings(); });
      /* Esc too slides it away */
      dialog.addEventListener('cancel', event => { event.preventDefault(); closeSettings(); });
      dialog.showModal();
    }
    dialog.querySelector('h2').focus();
  }

  /* ---- The menu of the tab "+": the languages of the search, in place ---- */

  let languageMenu = null;

  function closeLanguageMenu() {
    languageMenu?.remove();
    languageMenu = null;
    document.removeEventListener('pointerdown', outside, true);
  }

  function outside(event) {
    if (languageMenu && !languageMenu.contains(event.target) && !event.target.closest('.langeto-plus'))
      closeLanguageMenu();
  }

  /* Where the menu goes: under the "+", within the window */
  function placeLanguageMenu() {
    showPlus();
    const plus = main.querySelector('.langeto-plus');
    if (!languageMenu || !plus || plus.getBoundingClientRect().width === 0)
      return;
    const at = plus.getBoundingClientRect();
    const width = Math.min(320, window.innerWidth - 32);
    languageMenu.style.width = width + 'px';
    languageMenu.style.left = Math.max(16, Math.min(at.left, window.innerWidth - width - 16)) + 'px';
    languageMenu.style.top = at.bottom + 6 + 'px';
  }

  /* The languages of the search: those chosen, to remove, and a field to
   * add one. Applied at once, to the translations too, as in the app */
  async function openLanguageMenu() {
    if (languageMenu) {
      closeLanguageMenu();
      return;
    }
    const all = await languageNames();
    languageMenu = element('div', { class: 'lingvo-menuo', role: 'dialog', 'aria-label': 'La lingvoj de la serĉo' });
    const filter = element('input', { type: 'search', placeholder: 'Aldoni lingvon…', 'aria-label': 'Aldoni lingvon', autocomplete: 'off' });
    const chosenList = element('div', { class: 'elektitaj' });
    const matches = element('ul', { class: 'trovitaj' });
    const COMMON = ['en', 'fr', 'de', 'es', 'it', 'pt', 'nl', 'pl', 'ru', 'zh', 'ja'];
    function change(languages, added, removed) {
      settings.serco = languages;
      if (added && !settings.tradukoj.includes(added))
        settings.tradukoj = settings.tradukoj.concat([added]);
      if (removed)
        settings.tradukoj = settings.tradukoj.filter(it => it !== removed);
      /* The tab shown removed: back to EO, as when it is dragged to the
       * bin; else the search stayed in it, and its tab came back */
      if (removed && chosenTab === removed) {
        chosenTab = null;
        settings.langeto = null;
      }
      settings.tradukojElektitaj = true;
      pageLanguages = null;
      saveSettings();
      draw();
      showTranslations();
      search();
    }
    function draw() {
      const chosen = settings.serco.filter(code => code in all);
      chosenList.replaceChildren(...chosen.map(code => {
        const pill = element('button', { type: 'button', class: 'pilolo', 'aria-label': `Forigi ${all[code]}`, title: 'Forigi' }, all[code], ' ×');
        pill.addEventListener('click', () => change(chosen.filter(it => it !== code), null, code));
        return pill;
      }));
      const typed = filter.value.trim().toLowerCase();
      const candidates = Object.entries(all).filter(([code]) => !chosen.includes(code))
        .filter(([code, name]) => typed ? name.toLowerCase().startsWith(typed) || code === typed : COMMON.includes(code))
        .sort(([a], [b]) => typed ? 0 : COMMON.indexOf(a) - COMMON.indexOf(b))
        .slice(0, 8);
      matches.replaceChildren(...candidates.map(([code, name]) => {
        const add = element('button', { type: 'button' }, '+ ' + name);
        add.addEventListener('click', () => {
          change(chosen.concat([code]), code, null);
          /* Done: the new tab shows the language added */
          closeLanguageMenu();
        });
        return element('li', {}, add);
      }));
      if (candidates.length === 0)
        matches.append(element('li', { class: 'malplena' }, 'Neniu lingvo'));
    }
    filter.addEventListener('input', draw);
    filter.addEventListener('keydown', event => {
      if (event.key === 'Enter') {
        event.preventDefault();
        matches.querySelector('button')?.click();
      }
    });
    languageMenu.addEventListener('keydown', event => {
      if (event.key === 'Escape') {
        closeLanguageMenu();
        main.querySelector('.langeto-plus')?.focus();
      }
    });
    languageMenu.append(element('p', { class: 'menuo-titolo' }, 'Serĉi ankaŭ en'), chosenList, filter, matches,
      element('p', { class: 'klarigo' }, 'Tuj aplikita, ankaŭ por la tradukoj en la artikoloj.'));
    document.body.append(languageMenu);
    draw();
    placeLanguageMenu();
    filter.focus();
    document.addEventListener('pointerdown', outside, true);
  }
  window.addEventListener('resize', placeLanguageMenu);
  window.addEventListener('scroll', placeLanguageMenu, { passive: true });

  /* ---- The history: the words opened from the search, as the app's ---- */

  const HISTORY = 'bonavortaro-historio';
  const HISTORY_KEPT = 50;

  function readHistory() {
    try { return JSON.parse(localStorage.getItem(HISTORY) || '[]') || []; } catch (e) { return []; }
  }

  function saveHistory(history) {
    try { localStorage.setItem(HISTORY, JSON.stringify(history.slice(0, HISTORY_KEPT))); } catch (e) { /* not kept */ }
  }

  function clearHistory() {
    try { localStorage.removeItem(HISTORY); } catch (e) { /* nothing kept */ }
  }

  /* A result opened: kept first, once, with what its row said */
  main.addEventListener('click', event => {
    const link = event.target.closest('.rezultoj a');
    if (!link || link.closest('.historio') || !settings.historio)
      return;
    const row = link.closest('li');
    const address = new URL(link.href);
    const entry = {
      ligilo: address.pathname.slice(searchPage.pathname.length) + address.hash,
      linio: row.querySelector('.linio')?.innerText.trim() ?? link.innerText.trim(),
      difino: row.querySelector('.difino')?.innerText.trim() ?? '',
    };
    saveHistory([entry, ...readHistory().filter(it => it.ligilo !== entry.ligilo || it.linio !== entry.linio)]);
  });

  /* Under "Lastaj serĉoj", on the search page while nothing is typed */
  function showHistory() {
    main.querySelector('.historio')?.remove();
    if (article || word.value.trim() !== '' || !main.querySelector('.hejmo'))
      return;
    const history = settings.historio ? readHistory() : [];
    /* Only when there is something to show: a first visit sees no empty
     * section (user, 2026-12-02) */
    if (history.length === 0)
      return;
    const section = element('section', { class: 'historio', 'aria-labelledby': 'historio-titolo' },
      element('h2', { id: 'historio-titolo' }, 'Lastaj serĉoj'));
    {
      const list = element('ul', { class: 'rezultoj' });
      for (const entry of history) {
        const remove = element('button', { type: 'button', class: 'forigi', 'aria-label': `Forigi el la historio: ${entry.linio}`, title: 'Forigi el la historio' }, '×');
        remove.addEventListener('click', () => {
          saveHistory(readHistory().filter(it => it.ligilo !== entry.ligilo || it.linio !== entry.linio));
          showHistory();
          main.querySelector('.historio .forigi, .historio h2')?.focus();
        });
        list.append(element('li', {},
          element('a', { href: new URL(entry.ligilo, searchPage).href },
            element('span', { class: 'linio' }, entry.linio),
            ...(entry.difino ? [element('span', { class: 'difino' }, entry.difino)] : [])),
          remove));
      }
      const clear = element('button', { type: 'button', class: 'forvisxi' }, 'Forviŝi la historion');
      clear.addEventListener('click', () => {
        if (confirm('Ĉu forviŝi la tutan historion?')) {
          clearHistory();
          showHistory();
        }
      });
      section.append(list, clear);
    }
    /* After the random root, as in the app (user, 2026-12-02) */
    const home = main.querySelector('.hejmo');
    const random = home.querySelector('.hazarda-radiko');
    if (random) random.after(section); else home.prepend(section);
  }

  /* ---- The search ---- */

  function showClear() {
    if (clear)
      clear.hidden = word.value === '';
  }

  /* What screen readers say when the results change */
  const status = element('p', { class: 'nevidebla', role: 'status', 'aria-live': 'polite' });
  document.body.append(status);

  /* One entry in the history for a search, not one per letter: the first
   * letter adds it, the next ones replace it. Back then comes to the page
   * the search started from, an article where it was */
  let pushed = false;
  /* Whether the page shows results of a search, rather than its own
   * content: Firefox also says "popstate" when a link goes to a word of
   * the same article, which then isn't a return from a search */
  let showingResults = false;
  function goTo(address) {
    if (!pushed) {
      history.replaceState({ ...(history.state || {}), scroll: window.scrollY }, '');
      history.pushState({ search: true }, '', address);
      pushed = true;
    } else {
      history.replaceState({ search: true }, '', address);
    }
  }

  function search() {
    const typed = word.value.trim();
    showClear();
    if (typed === '' && article) {
      if (pushed)
        history.back();
      else
        showArticle(0);
      return;
    }
    const parameters = searchParameters(typed);
    goTo(new URL(typed ? '?' + parameters : '', searchPage));
    showResults(typed);
  }

  function searchParameters(typed) {
    const parameters = new URLSearchParams({ q: typed, l: pageLanguages ?? settings.serco.join(',') });
    if (chosenTab)
      parameters.set('en', chosenTab);
    return parameters;
  }

  function showArticle(scroll) {
    showingResults = false;
    if (running)
      running.abort();
    main.innerHTML = article.html;
    main.classList.remove('sxargas');
    document.title = article.title;
    status.textContent = '';
    applySettings();
    foldWordList();
    window.scrollTo(0, scroll);
  }

  function showResults(typed) {
    showingResults = true;
    document.title = (typed ? typed + ' – ' : '') + 'Bona vortaro';
    /* An answer to an older word must not replace the newer one */
    if (running)
      running.abort();
    running = new AbortController();
    main.setAttribute('aria-busy', 'true');
    main.classList.add('sxargas');
    const parameters = searchParameters(typed);
    parameters.set('parto', '1');
    const asked = new URL('?' + parameters, searchPage);
    fetch(asked, { signal: running.signal })
      .then(answer => answer.ok ? answer.text() : Promise.reject(new Error(String(answer.status))))
      .then(results => {
        main.innerHTML = results;
        /* A new search starts at the top, as in the app, even typed from
         * the bottom of an article (user, 2026-12-01) */
        window.scrollTo(0, 0);
        /* Links written for the search page, followed from an article */
        for (const link of main.querySelectorAll('a[href]'))
          link.href = new URL(link.getAttribute('href'), asked).href;
        showHistory();
        placeLanguageMenu();
        showAnalysis();
        const found = main.querySelectorAll('.rezultoj li').length;
        status.textContent = typed === '' ? '' : found === 0 ? 'Neniu rezulto' : found === 1 ? 'Unu rezulto' : `${found} rezultoj`;
      })
      .catch(error => {
        if (error.name === 'AbortError')
          return;
        main.innerHTML = '<p class="averto">La serĉo ne funkcias nun. Bonvolu reprovi poste.</p>';
        status.textContent = 'La serĉo ne funkcias nun';
      })
      .finally(() => {
        main.removeAttribute('aria-busy');
        main.classList.remove('sxargas');
      });
  }

  /* Back and forward: the article the search started from, or a search */
  window.addEventListener('popstate', event => {
    /* A link to another word of the article: the browser's own move */
    if (article && !showingResults && !event.state?.search)
      return;
    pushed = false;
    const query = new URLSearchParams(location.search).get('q') ?? '';
    chosenTab = new URLSearchParams(location.search).get('en');
    pageLanguages = new URLSearchParams(location.search).get('l') ?? pageLanguages;
    if (article && query === '' && location.pathname === new URL(article.address).pathname) {
      word.value = '';
      showClear();
      showArticle(event.state?.scroll ?? 0);
    } else {
      word.value = query;
      showClear();
      showResults(query);
    }
  });

  word.addEventListener('input', () => {
    showClear();
    clearTimeout(timer);
    timer = setTimeout(search, PAUSE);
  });
  clear?.addEventListener('click', () => {
    word.value = '';
    search();
    word.focus();
  });
  /* The form, sent with Enter, in the languages of the settings too */
  const languagesField = element('input', { type: 'hidden', name: 'l' });
  const tabField = element('input', { type: 'hidden', name: 'en' });
  form.append(languagesField, tabField);
  form.addEventListener('submit', () => {
    languagesField.value = pageLanguages ?? settings.serco.join(',');
    tabField.value = chosenTab || '';
    tabField.disabled = !chosenTab;
  });
  if (gear) {
    gear.hidden = false;
    gear.addEventListener('click', openSettings);
    /* The names of the languages fetched as the pointer or the focus
     * comes, so that the first opening doesn't wait for them */
    for (const coming of ['pointerenter', 'focus', 'touchstart'])
      gear.addEventListener(coming, languageNames, { once: true, passive: true });
  }
  /* The shortcut of the theme: to the other one, kept as the Etoso */
  const themeButton = document.querySelector('.etoso-butono');
  if (themeButton) {
    themeButton.hidden = false;
    themeButton.addEventListener('click', () => {
      settings.etoso = dark() ? 'hela' : 'malhela';
      saveSettings();
      applySettings();
    });
  }
  /* The tab "+", as in the app: in the results, replaced at each search */
  function showPlus() {
    main.querySelectorAll('.langeto-plus').forEach(plus => { plus.hidden = false; });
  }
  new MutationObserver(showPlus).observe(main, { childList: true });

  /* ---- How a word may be built ----
   * When nothing is found in Esperanto, as in the app: the word cut into
   * its roots and affixes, "kafej + estro", each piece with its entry and
   * the start of its definition. The cut is the app's own code (core's
   * WordAnalysis, compiled to JavaScript in analizo/), on the forms of the
   * index the export lists; the entries come from eroj.php */
  let analyser = null;
  function loadAnalyser() {
    analyser = analyser || (async () => {
      const [module, forms, texts] = await Promise.all([
        import(new URL('analizo/bona-vortaro-analizo.mjs', searchPage).href),
        fetch(new URL('analizo/formoj.txt', searchPage)).then(answer => answer.ok ? answer.text() : Promise.reject(new Error(String(answer.status)))),
        fetch(new URL('analizo/tekstoj.json', searchPage)).then(answer => answer.json()),
      ]);
      module.prepari(forms);
      return { analyse: module.analizi, parts: module.partoj, texts };
    })();
    /* Tried again at the next word, if the network failed */
    analyser.catch(() => { analyser = null; });
    return analyser;
  }

  /* The rows shown at first; the others on demand, as in the app */
  const SHOWN_PIECES = 5;

  async function showAnalysis() {
    const place = main.querySelector('.analizo[data-vorto]');
    if (!place)
      return;
    let found;
    try {
      found = await loadAnalyser();
    } catch (error) {
      return;
    }
    /* A word the list proposes: its parts as the group cut it */
    const fromList = 'partoj' in place.dataset;
    /* A whole word, on its page, rather than one being typed */
    let readings = JSON.parse(fromList ? found.parts(place.dataset.partoj) : found.analyse(place.dataset.vorto, 'tuta' in place.dataset));
    /* Beside a proposal of the list, only what explains the whole word */
    if ('kompletaj' in place.dataset)
      readings = readings.filter(reading => reading.nerekonita === '');
    if (readings.length === 0 || !place.isConnected)
      return;
    const entries = [...new Set(readings.flatMap(reading => reading.vicoj.map(row => row.enigo).filter(Boolean)))];
    let known = {};
    try {
      const answer = await fetch(new URL('eroj.php?f=' + encodeURIComponent(entries.join(',')), searchPage));
      if (answer.ok)
        known = await answer.json();
    } catch (error) {
      /* The pieces without their links */
    }
    if (place.isConnected)
      drawAnalysis(place, readings, known, found.texts, fromList);
  }

  function drawAnalysis(place, readings, known, texts, fromList) {
    let selected = 0;
    let all = false;
    /* "kafej + estro", what couldn't be recognised fainter */
    const cut = reading => element('span', { class: 'analizo-trancxo' }, reading.partoj.join(' + '),
      ...(reading.nerekonita ? [element('span', { class: 'nerekonita' }, ' + …' + reading.nerekonita)] : []));
    function draw() {
      const reading = readings[selected];
      const other = readings[1 - selected];
      /* One row more is shown, rather than a button as tall to hide it */
      const folds = reading.vicoj.length > SHOWN_PIECES + 1;
      const rows = all || !folds ? reading.vicoj : reading.vicoj.slice(0, SHOWN_PIECES);
      const list = element('ul', { class: 'analizo-eroj' }, ...rows.map(row => {
        const entry = row.enigo ? known[row.enigo] : null;
        const gloss = entry ? entry.difino : row.finajxo ? texts['ending_' + row.finajxo] : '';
        return element('li', {},
          entry ? element('a', { href: new URL(entry.ligilo, searchPage).href }, row.etikedo) : element('span', { class: 'etikedo' }, row.etikedo),
          ...(gloss ? [element('span', { class: 'gloso' }, gloss)] : []));
      }));
      const parts = [
        /* The group's parts, not a guess */
        element('p', { class: 'analizo-eble' }, fromList ? texts.analysis_parts : texts.analysis_maybe),
        element('p', { class: 'analizo-vorto' }, cut(reading)),
        list,
      ];
      if (folds && !all) {
        const more = element('button', { type: 'button', class: 'analizo-pli' },
          texts.analysis_more.replace('%1$d', reading.vicoj.length - SHOWN_PIECES));
        more.addEventListener('click', () => { all = true; draw(); });
        parts.push(more);
      }
      if (other) {
        /* The other reading, discreet until it is asked for */
        const swap = element('button', { type: 'button', class: 'analizo-alia' },
          texts.analysis_or + ' ', cut(other), element('span', { class: 'nerekonita' }, '  ⇄'));
        swap.addEventListener('click', () => { selected = 1 - selected; all = false; draw(); });
        parts.push(swap);
      }
      parts.push(element('p', { class: 'analizo-noto' }, texts.analysis_note));
      place.replaceChildren(...parts);
      place.hidden = false;
    }
    draw();
  }
  showPlus();
  main.addEventListener('click', event => {
    if (event.target.closest('.langeto-plus')) {
      openLanguageMenu();
      return;
    }
    /* A tab: its language first from now on, without loading the page */
    const tab = event.target.closest('.langetoj a');
    if (tab && !event.ctrlKey && !event.metaKey && !event.shiftKey) {
      event.preventDefault();
      chosenTab = new URL(tab.href).searchParams.get('en');
      settings.langeto = chosenTab;
      saveSettings();
      search();
      typeAfterTab();
    }
  });

  /* After a tab, the next word typed goes into the search (user,
   * 2026-12-05): the field takes the focus, its word selected, so that
   * typing replaces it. With a mouse only: on a touch screen, the
   * keyboard would cover the results the tab was chosen for */
  const finePointer = matchMedia('(hover: hover) and (pointer: fine)');
  function typeAfterTab() {
    if (!finePointer.matches)
      return;
    word.focus({ preventScroll: true });
    word.select();
  }

  /* ---- Moving and removing the tabs (user, 2026-12-05) ----
   * A tab dragged sideways to another place, or down into a bin that
   * appears under it; after a long press on a touch screen. No ×: it was
   * in the way of a tap on the tab. The settings keep their list, for
   * the keyboard */

  /* Each tab but EO in a holder, at each new page of results */
  function decorateTabs() {
    const nav = main.querySelector('.langetoj');
    if (!nav || nav.dataset.ornamita)
      return;
    nav.dataset.ornamita = 'jes';
    /* The chosen tab answers a click too: to the search */
    nav.querySelector(':scope > strong')?.addEventListener('click', typeAfterTab);
    for (const tab of nav.querySelectorAll(':scope > a, :scope > strong')) {
      const code = tab.textContent.trim().toLowerCase();
      if (code === 'eo')
        continue;
      const name = tab.title || code;
      const holder = element('span', { class: 'langeto-ujo' + (tab.matches('strong') ? ' elektita' : ''),
        'data-kodo': code, 'data-nomo': name });
      tab.before(holder);
      holder.append(tab);
    }
  }
  decorateTabs();
  new MutationObserver(decorateTabs).observe(main, { childList: true });

  /* The languages of the tabs: those of a shared link, while it is shown */
  const tabLanguages = () => pageLanguages ? pageLanguages.split(',') : settings.serco.slice();

  /* As the "+" menu: the translations follow the search, at once */
  function setLanguages(languages, translations) {
    settings.serco = languages;
    settings.tradukoj = translations;
    settings.tradukojElektitaj = true;
    pageLanguages = null;
    saveSettings();
    search();
  }

  function removeTab(holder) {
    const code = holder.dataset.kodo;
    const before = { serco: tabLanguages(), tradukoj: settings.tradukoj.slice(), tab: chosenTab, langeto: settings.langeto };
    if (holder.classList.contains('elektita') || chosenTab === code) {
      chosenTab = null;
      settings.langeto = null;
    }
    setLanguages(before.serco.filter(it => it !== code), settings.tradukoj.filter(it => it !== code));
    const name = holder.dataset.nomo;
    showUndo(name.charAt(0).toUpperCase() + name.slice(1) + ' forigita', () => {
      chosenTab = before.tab;
      settings.langeto = before.langeto;
      setLanguages(before.serco, before.tradukoj);
    });
  }

  /* "Franca forigita · Malfari", a few seconds: a tap by mistake costs
   * nothing */
  let undoBar = null;
  let undoTimer = null;
  function hideUndo() {
    undoBar?.remove();
    undoBar = null;
    clearTimeout(undoTimer);
  }
  function showUndo(text, undo) {
    hideUndo();
    const button = element('button', { type: 'button' }, 'Malfari');
    button.addEventListener('click', () => { hideUndo(); undo(); });
    undoBar = element('div', { class: 'malfari', role: 'status' }, element('span', {}, text), button);
    document.body.append(undoBar);
    undoTimer = setTimeout(hideUndo, 7000);
  }

  /* Dragging: with the mouse after a few pixels; on a touch screen after
   * a long press, so that a swipe still scrolls the page */
  let drag = null;
  let justDragged = false;
  main.addEventListener('pointerdown', event => {
    const holder = event.target.closest('.langeto-ujo');
    if (!holder || event.button !== 0)
      return;
    drag = { holder, x: event.clientX, y: event.clientY, id: event.pointerId, touch: event.pointerType !== 'mouse', started: false, timer: null, marker: null };
    if (drag.touch)
      drag.timer = setTimeout(startDrag, 400);
  });
  /* How far below where it was taken a tab is removed when let go */
  const REMOVE_DISTANCE = 48;
  const BIN_ICON = '<svg viewBox="0 0 24 24"><path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/></svg>';
  /* Once a tab is held, the page doesn't scroll under the finger: the
   * tab goes where the finger goes, down too */
  main.addEventListener('touchmove', event => {
    if (drag?.started)
      event.preventDefault();
  }, { passive: false });
  function startDrag() {
    if (!drag)
      return;
    drag.started = true;
    drag.holder.classList.add('portata');
    const nav = drag.holder.parentElement;
    nav.classList.add('portante');
    /* The bin, under the tab where it was taken */
    const navBox = nav.getBoundingClientRect(), box = drag.holder.getBoundingClientRect();
    drag.bin = element('div', { class: 'rubujo', 'aria-hidden': 'true' },
      element('span', { class: 'sago' }, '↓'), element('span', { class: 'ujo' }), element('span', { class: 'klarigo' }, 'forigi'));
    drag.bin.querySelector('.ujo').innerHTML = BIN_ICON;
    drag.bin.style.left = `${box.left - navBox.left + box.width / 2}px`;
    drag.bin.style.top = `${box.bottom - navBox.top + 22}px`;
    nav.append(drag.bin);
    drag.marker = element('span', { class: 'langeto-loko', 'aria-hidden': 'true' });
    navigator.vibrate?.(10);
  }
  /* Where the tab would go: before the first other tab whose middle is
   * right of the pointer */
  function dropIndex(x) {
    const others = [...main.querySelectorAll('.langeto-ujo')].filter(it => it !== drag.holder);
    const index = others.findIndex(it => { const box = it.getBoundingClientRect(); return x < box.left + box.width / 2; });
    return { others, index: index < 0 ? others.length : index };
  }
  document.addEventListener('pointermove', event => {
    if (!drag || event.pointerId !== drag.id)
      return;
    const dx = event.clientX - drag.x;
    if (!drag.started) {
      if (drag.touch) {
        /* A swipe before the long press: the page scrolls */
        if (Math.hypot(dx, event.clientY - drag.y) > 8)
          endDrag();
        return;
      }
      /* With a mouse, at once, but not for a click: in any direction,
       * down too, to the bin */
      if (Math.hypot(dx, event.clientY - drag.y) < 6)
        return;
      startDrag();
    }
    event.preventDefault();
    /* Down, out of the bar: to remove it */
    const dy = Math.max(0, event.clientY - drag.y);
    drag.out = dy > REMOVE_DISTANCE;
    drag.holder.classList.toggle('forigota', drag.out);
    drag.bin.classList.toggle('preta', drag.out);
    drag.holder.style.transform = `translate(${dx}px, ${dy}px)`;
    if (drag.out) {
      drag.marker.remove();
      return;
    }
    const { others, index } = dropIndex(event.clientX);
    if (index < others.length)
      others[index].before(drag.marker);
    else
      (others.at(-1) ?? drag.holder).after(drag.marker);
  });
  function endDrag() {
    if (!drag)
      return;
    clearTimeout(drag.timer);
    drag.holder.classList.remove('portata', 'forigota');
    drag.holder.parentElement?.classList.remove('portante');
    drag.bin?.remove();
    drag.holder.style.transform = '';
    drag.marker?.remove();
    drag = null;
  }
  document.addEventListener('pointerup', event => {
    if (!drag || event.pointerId !== drag.id)
      return;
    if (!drag.started) {
      endDrag();
      return;
    }
    if (drag.out) {
      const holder = drag.holder;
      justDragged = true;
      endDrag();
      removeTab(holder);
      return;
    }
    const { others, index } = dropIndex(event.clientX);
    const order = others.map(it => it.dataset.kodo);
    order.splice(index, 0, drag.holder.dataset.kodo);
    const shown = tabLanguages();
    /* The languages without a tab (unknown here) after those shown */
    const languages = order.concat(shown.filter(it => !order.includes(it)));
    justDragged = true;
    endDrag();
    if (languages.join() !== shown.join())
      setLanguages(languages, settings.tradukoj);
  });
  document.addEventListener('pointercancel', endDrag);
  /* No page opened by the tab dropped, nor a menu by the long press */
  main.addEventListener('click', event => {
    if (justDragged && event.target.closest('.langeto-ujo')) {
      event.preventDefault();
      event.stopImmediatePropagation();
    }
    justDragged = false;
  }, true);
  main.addEventListener('contextmenu', event => {
    if (event.target.closest('.langeto-ujo') && drag?.touch)
      event.preventDefault();
  });
  /* Not the browser's own dragging of a link */
  main.addEventListener('dragstart', event => {
    if (event.target.closest?.('.langeto-ujo'))
      event.preventDefault();
  });

  /* ---- Wiktionary's words: where they come from, in a bubble, as the
   * app's (user, 2026-12-05): under the mouse, or tapped where it isn't
   * a link ---- */
  let bubble = null;
  let lastPointer = 'mouse';
  let hideTimer = null;
  function hideBubble() {
    clearTimeout(hideTimer);
    bubble?.remove();
    bubble = null;
  }
  /* In an article's translations, the word's page in its Wiktionary, to
   * check or correct it there (user, 2026-12-06: where to send a
   * correction); not for a word that is itself a link, in the search */
  function wiktionaryLink(word) {
    const code = word.closest('[data-lingvo]')?.dataset.lingvo;
    if (word.closest('a') || !['fr', 'en', 'de'].includes(code))
      return null;
    const page = encodeURIComponent(word.textContent.trim().replace(/ /g, '_'));
    return element('a', { class: 'ekstera', href: `https://${code}.wiktionary.org/wiki/${page}` }, 'Vidi aŭ korekti en Vikivortaro');
  }
  function showBubble(word) {
    hideBubble();
    const link = wiktionaryLink(word);
    bubble = element('div', { class: 'veziko' + (link ? ' kun-ligilo' : ''), role: link ? 'group' : 'tooltip' },
      'El Vikivortaro, ne el Reta Vortaro');
    if (link)
      bubble.append(element('br'), link);
    /* The mouse on its way to the link: the bubble stays */
    bubble.addEventListener('mouseenter', () => clearTimeout(hideTimer));
    bubble.addEventListener('mouseleave', () => { if (lastPointer === 'mouse') hideBubble(); });
    document.body.append(bubble);
    const at = word.getBoundingClientRect();
    const size = bubble.getBoundingClientRect();
    const left = Math.max(8, Math.min(at.left + at.width / 2 - size.width / 2, window.innerWidth - size.width - 8));
    const top = at.top - size.height - 8 < 8 ? at.bottom + 8 : at.top - size.height - 8;
    bubble.style.left = left + window.scrollX + 'px';
    bubble.style.top = top + window.scrollY + 'px';
  }
  document.addEventListener('pointerdown', event => { lastPointer = event.pointerType; }, true);
  main.addEventListener('mouseover', event => {
    const word = event.target.closest('.viki');
    if (word && lastPointer === 'mouse' && !bubble?.contains(event.target))
      showBubble(word);
  });
  main.addEventListener('mouseout', event => {
    if (event.target.closest('.viki') && lastPointer === 'mouse' && !event.relatedTarget?.closest?.('.viki, .veziko')) {
      /* A moment to reach the bubble's link, across the gap */
      clearTimeout(hideTimer);
      hideTimer = setTimeout(hideBubble, 300);
    }
  });
  document.addEventListener('click', event => {
    if (event.target.closest('.veziko'))
      return;
    const word = event.target.closest('.viki');
    if (word && lastPointer !== 'mouse' && !word.closest('a'))
      showBubble(word);
    else if (lastPointer !== 'mouse')
      hideBubble();
  });
  window.addEventListener('scroll', () => { if (lastPointer !== 'mouse') hideBubble(); }, { passive: true });

  /* The search page, sent by the form or opened from a link: in the
   * languages of the settings, if the reader chose them */
  const asked = new URLSearchParams(location.search);
  const typedAtLoad = word.value.trim();
  if (!article && ((settings.kept && !asked.has('l')) || (chosenTab && !asked.has('en')))) {
    /* The home page too, whose tabs are the browser's languages until
     * then; its address stays the site's */
    if (typedAtLoad !== '')
      history.replaceState(null, '', new URL('?' + searchParameters(typedAtLoad), searchPage));
    showResults(typedAtLoad);
  }
  /* Opened at its first word (an older link, the history): at its top,
   * with its title and its list of words */
  if (article && location.hash) {
    const first = main.querySelector('article .vorto');
    if (first && '#' + first.id === location.hash) {
      /* Without the anchor, which the browser would go back to once the
       * fonts are there */
      history.replaceState(history.state, '', location.pathname + location.search);
      const top = () => window.scrollTo(0, 0);
      top();
      window.addEventListener('load', () => setTimeout(top), { once: true });
      document.fonts?.ready.then(top);
    } else {
      /* Opened at another word: the browser goes to it at once, but the
       * script then hides translations and folds the list above it, and
       * the fonts come; Firefox was left at the bottom of the page, the
       * word above the screen (user, 2026-12-01). Brought back under the
       * bar once all is there, unless the reader has scrolled meanwhile */
      /* "#%" can't be decoded: then no word to go back to, rather than
       * the rest of the script stopped */
      let target = null;
      try {
        target = document.getElementById(decodeURIComponent(location.hash.slice(1)));
      } catch (error) {
        /* An address made by hand */
      }
      if (target) {
        let moved = false;
        const stop = () => { moved = true; };
        for (const kind of ['wheel', 'touchmove', 'keydown', 'pointerdown'])
          window.addEventListener(kind, stop, { once: true, passive: true });
        const back = () => { if (!moved) target.scrollIntoView({ block: 'start' }); };
        requestAnimationFrame(back);
        window.addEventListener('load', () => setTimeout(back), { once: true });
        document.fonts?.ready.then(back);
      }
    }
  }

  /* The words of a long article past the first ones, behind "+ N" */
  function foldWordList() {
    for (const list of main.querySelectorAll('.vortlisto')) {
      const more = list.querySelectorAll('.pli');
      if (more.length === 0 || list.querySelector('button'))
        continue;
      list.classList.add('faldita');
      const unfold = element('button', { type: 'button', 'aria-expanded': 'false' }, `+ ${more.length}`);
      unfold.addEventListener('click', () => {
        list.classList.remove('faldita');
        unfold.remove();
      });
      list.querySelector('.vortlisto-ena').append(unfold);
    }
    followWordList();
  }

  /* On a wide screen, the list in the margin shows the word being read */
  let reading = null;
  function followWordList() {
    reading?.disconnect();
    const links = new Map([...main.querySelectorAll('.vortlisto a')].map(link => [link.getAttribute('href').slice(1), link]));
    if (links.size === 0 || !window.IntersectionObserver)
      return;
    const visible = new Set();
    reading = new IntersectionObserver(entries => {
      for (const entry of entries)
        if (entry.isIntersecting) visible.add(entry.target); else visible.delete(entry.target);
      /* The highest of the cards in view */
      const top = [...visible].sort((a, b) => a.getBoundingClientRect().top - b.getBoundingClientRect().top)[0];
      for (const [id, link] of links)
        link.classList.toggle('nuna', top?.id === id);
    }, { rootMargin: '-120px 0px -40% 0px' });
    for (const id of links.keys()) {
      const card = document.getElementById(id);
      if (card)
        reading.observe(card);
    }
  }
  foldWordList();

  /* The way home in the bar: the star, once the name of the site, at the
   * top, is out of view (user, 2026-12-01). From 1200 px, the name and
   * "laŭ Reta Vortaro" are always beside the bar instead, and the top line
   * is there only for screen readers (stilo.css; user and UX review,
   * 2026-12-02); with the settings open, the margins have room for them
   * from 1580 px only, and the star stands for them until then */
  const homeButton = document.querySelector('.hejmo-butono');
  const name = document.querySelector('.marko');
  const wide = window.matchMedia('(min-width: 1200px)');
  const margins = document.querySelectorAll('.supro-nomo, .supro-lau');
  let nameInView = true;
  function placeName() {
    const shown = !nameInView || wide.matches;
    homeButton.classList.toggle('videbla', shown);
    /* The keyboard reaches only what is seen */
    homeButton.tabIndex = shown ? 0 : -1;
    for (const link of name.querySelectorAll('a')) link.tabIndex = wide.matches ? -1 : 0;
    for (const link of margins) {
      link.tabIndex = wide.matches ? 0 : -1;
      if (wide.matches) link.removeAttribute('aria-hidden'); else link.setAttribute('aria-hidden', 'true');
    }
  }
  if (homeButton && name) {
    if (window.IntersectionObserver)
      new IntersectionObserver(([entry]) => { nameInView = entry.isIntersecting; placeName(); }).observe(name);
    wide.addEventListener('change', placeName);
    placeName();
  }

  /* The height of the bar, under which the tabs stay and the words opened
   * stop */
  const bar = document.querySelector('.supro');
  if (bar && window.ResizeObserver)
    new ResizeObserver(() => root.style.setProperty('--supro-alteco', bar.offsetHeight + 'px')).observe(bar);
  showClear();
  applySettings();
  showHistory();
  showAnalysis();
})();
