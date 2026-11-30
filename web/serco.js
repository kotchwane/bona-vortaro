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

  /* What the settings change in the page itself */
  function applySettings() {
    root.classList.toggle('sen-deveno', !settings.deveno);
    root.classList.toggle('sen-fontoj', !settings.fontoj);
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

  function checkbox(key, label) {
    const box = element('input', { type: 'checkbox' });
    box.checked = settings[key];
    box.addEventListener('change', () => {
      settings[key] = box.checked;
      saveSettings();
      applySettings();
    });
    return element('label', { class: 'elekto' }, box, ' ', label);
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
        element('p', { class: 'klarigo' }, 'La agordoj restas nur en ĉi tiu retumilo.'),
        element('button', { class: 'fermi', value: 'fermi' }, 'Fermi')));
    document.body.append(dialog);
    /* A click on the darkened page around it closes it, as Esc does */
    dialog.addEventListener('click', event => { if (event.target === dialog) dialog.close(); });
    dialog.showModal();
    dialog.querySelector('h2').focus();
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
  /* The height of the bar, under which the tabs stay and the words opened
   * stop */
  const bar = document.querySelector('.supro');
  if (bar && window.ResizeObserver)
    new ResizeObserver(() => root.style.setProperty('--supro-alteco', bar.offsetHeight + 'px')).observe(bar);
  showClear();
  applySettings();
})();
