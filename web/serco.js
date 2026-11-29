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
 * - the reader's language, kept in the browser: the search's second tab,
 *   and the language of the translations shown in the articles' cards.
 * Without JavaScript, the form searches when it is sent, and the cards
 * show all their translations.
 */
(() => {
  const form = document.getElementById('serco');
  const main = document.querySelector('main');
  if (!form || !main || !window.fetch)
    return;
  const word = form.elements.q;
  const clear = form.querySelector('.vakigi');
  /* The search page, from any page: "./" or "../" */
  const searchPage = new URL(form.getAttribute('action'), location.href);
  /* An article: emptying the field brings it back */
  const article = main.querySelector('article') ? { html: main.innerHTML, address: location.href, title: document.title } : null;

  /* Waits for a pause in the typing: one search, not one per letter */
  const PAUSE = 150;
  const LANGUAGE = 'bonavortaro-lingvo';
  let timer = null;
  let running = null;

  function stored() {
    try { return localStorage.getItem(LANGUAGE); } catch (e) { return null; }
  }

  function store(language) {
    try { localStorage.setItem(LANGUAGE, language); } catch (e) { /* kept for this page only */ }
  }

  /* The language menu of the search page, which the results replace */
  const menu = () => document.querySelector('select[name=l]');

  /* The reader's language: the menu's, else the one kept, else French */
  function language() {
    return menu()?.value || stored() || 'fr';
  }

  function showClear() {
    if (clear)
      clear.hidden = word.value === '';
  }

  function search() {
    const typed = word.value.trim();
    showClear();
    if (running)
      running.abort();
    running = null;
    if (typed === '' && article) {
      main.innerHTML = article.html;
      history.replaceState(null, '', article.address);
      document.title = article.title;
      showTranslations();
      return;
    }
    const parameters = new URLSearchParams({ q: typed, l: language() });
    const address = new URL(typed ? '?' + parameters : '', searchPage);
    history.replaceState(null, '', address);
    document.title = (typed ? typed + ' – ' : '') + 'Bona vortaro';
    /* An answer to an older word must not replace the newer one */
    running = new AbortController();
    parameters.set('parto', '1');
    const asked = new URL('?' + parameters, searchPage);
    fetch(asked, { signal: running.signal })
      .then(answer => answer.ok ? answer.text() : Promise.reject(new Error(String(answer.status))))
      .then(results => {
        main.innerHTML = results;
        /* Links written for the search page, followed from an article */
        for (const link of main.querySelectorAll('a[href]'))
          link.href = new URL(link.getAttribute('href'), asked).href;
      })
      .catch(error => { if (error.name !== 'AbortError') console.warn('Bona vortaro:', error); });
  }

  /* In each card of an article, the translations in the reader's language
   * only, with a button for the others */
  function showTranslations() {
    const chosen = language();
    for (const box of main.querySelectorAll('.tradukoj')) {
      box.querySelector('.pliaj-lingvoj')?.remove();
      const lines = [...box.querySelectorAll('.traduko')];
      const others = lines.filter(line => line.dataset.lingvo !== chosen);
      for (const line of lines)
        line.classList.toggle('kasxita', line.dataset.lingvo !== chosen);
      if (others.length === 0)
        continue;
      const more = document.createElement('button');
      more.type = 'button';
      more.className = 'pliaj-lingvoj';
      more.textContent = others.length < lines.length
        ? `+ ${others.length} ${others.length === 1 ? 'alia lingvo' : 'aliaj lingvoj'}`
        : `Montri la tradukojn (${others.length} ${others.length === 1 ? 'lingvo' : 'lingvoj'})`;
      more.addEventListener('click', () => {
        for (const line of others)
          line.classList.remove('kasxita');
        more.remove();
      });
      box.append(more);
    }
  }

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
  /* The menu is in the results, replaced at each search */
  document.addEventListener('change', event => {
    if (event.target === menu()) {
      store(event.target.value);
      search();
    }
  });

  /* The language kept, when the address doesn't say one */
  const kept = stored();
  const select = menu();
  if (select && kept && !new URLSearchParams(location.search).has('l') && select.value !== kept &&
      [...select.options].some(option => option.value === kept)) {
    select.value = kept;
    if (word.value.trim() !== '')
      search();
  }
  showClear();
  showTranslations();
})();
