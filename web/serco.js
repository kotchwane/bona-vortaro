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

  /* In each card of an article, the translations in the reader's languages,
   * in their order, with a button for the others */
  function showTranslations() {
    const chosen = settings.tradukoj;
    for (const box of main.querySelectorAll('.tradukoj')) {
      box.querySelector('.pliaj-lingvoj')?.remove();
      const lines = [...box.querySelectorAll('.traduko')];
      const rank = line => { const at = chosen.indexOf(line.dataset.lingvo); return at < 0 ? chosen.length : at; };
      const sorted = lines.map((line, at) => ({ line, at })).sort((a, b) => rank(a.line) - rank(b.line) || a.at - b.at).map(it => it.line);
      for (const line of sorted) {
        line.classList.toggle('kasxita', !chosen.includes(line.dataset.lingvo));
        box.append(line);
      }
      const others = sorted.filter(line => !chosen.includes(line.dataset.lingvo));
      if (others.length === 0)
        continue;
      /* Shows the others, then hides them again */
      const more = element('button', { type: 'button', class: 'pliaj-lingvoj', 'aria-expanded': 'false' });
      const languages = `${others.length} ${others.length === 1 ? 'lingvo' : 'lingvoj'}`;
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

  function checkbox(key, label, changed = () => {}) {
    const box = element('input', { type: 'checkbox' });
    box.checked = settings[key];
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
  async function openSettings() {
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
          ...translations.elements),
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
            ['pri/apo.html', 'Pri Bona vortaro'], ['pri/gvidilo.html', 'Kiel uzi la apon'],
            ['pri/nomo.html', 'Kial „Bona vortaro“?'], ['pri/kontribui.html', 'Plibonigi la vortaron'],
            ['pri/oficialeco.html', 'Oficialeco de la vortoj'],
          ].map(([page, label]) => element('li', {}, element('a', { href: new URL(page, searchPage).href }, label))))),
        element('p', { class: 'klarigo' }, 'La agordoj restas nur en ĉi tiu retumilo.'),
        element('button', { class: 'fermi', value: 'fermi' }, 'Fermi')));
    document.body.append(dialog);
    /* A click on the darkened page around it closes it, as Esc does */
    dialog.addEventListener('click', event => { if (event.target === dialog) dialog.close(); });
    dialog.showModal();
    dialog.querySelector('h2').focus();
  }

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
    const section = element('section', { class: 'historio', 'aria-labelledby': 'historio-titolo' },
      element('h2', { id: 'historio-titolo' }, 'Lastaj serĉoj'));
    if (!settings.historio)
      section.append(element('p', { class: 'konsilo' }, 'La historio estas malŝaltita en la agordoj.'));
    else if (history.length === 0)
      section.append(element('p', { class: 'konsilo' }, 'Ĉi tie aperos la vortoj, kiujn vi serĉos.'));
    else {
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
    /* After the random root, as in the app */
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
        /* Links written for the search page, followed from an article */
        for (const link of main.querySelectorAll('a[href]'))
          link.href = new URL(link.getAttribute('href'), asked).href;
        showHistory();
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
  const showPlus = () => main.querySelectorAll('.langeto-plus').forEach(plus => { plus.hidden = false; });
  new MutationObserver(showPlus).observe(main, { childList: true });
  showPlus();
  main.addEventListener('click', event => {
    if (event.target.closest('.langeto-plus')) {
      openSettings();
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
    }
  });

  /* The search page, sent by the form or opened from a link: in the
   * languages of the settings, if the reader chose them */
  const asked = new URLSearchParams(location.search);
  const typedAtLoad = word.value.trim();
  if (!article && typedAtLoad !== '' &&
      ((settings.kept && !asked.has('l')) || (chosenTab && !asked.has('en')))) {
    history.replaceState(null, '', new URL('?' + searchParameters(typedAtLoad), searchPage));
    showResults(typedAtLoad);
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
      list.append(unfold);
    }
  }
  foldWordList();

  /* The height of the bar, under which the tabs stay and the words opened
   * stop */
  const bar = document.querySelector('.supro');
  if (bar && window.ResizeObserver)
    new ResizeObserver(() => root.style.setProperty('--supro-alteco', bar.offsetHeight + 'px')).observe(bar);
  showClear();
  applySettings();
  showHistory();
})();
