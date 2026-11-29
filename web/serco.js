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

/* The search as one types, as in the app: the results are fetched again
 * at each change of the word or of the language (index.php?parto=1 gives
 * them alone), and the address follows, so that it can be shared. Without
 * JavaScript, the form still searches when it is sent. */
(() => {
  const form = document.querySelector('header form');
  const main = document.querySelector('main');
  if (!form || !main || !form.elements.l || !window.fetch)
    return;
  const word = form.elements.q;
  const language = form.elements.l;
  /* Waits for a pause in the typing: one search, not one per letter */
  const PAUSE = 150;
  let timer = null;
  let running = null;

  function search() {
    const typed = word.value.trim();
    const parameters = new URLSearchParams({ q: typed, l: language.value });
    history.replaceState(null, '', typed ? '?' + parameters : './');
    document.title = (typed ? typed + ' – ' : '') + 'Bona vortaro';
    /* An answer to an older word must not replace the newer one */
    if (running)
      running.abort();
    running = new AbortController();
    parameters.set('parto', '1');
    fetch('./?' + parameters, { signal: running.signal })
      .then(answer => answer.ok ? answer.text() : Promise.reject(new Error(String(answer.status))))
      .then(results => { main.innerHTML = results; })
      .catch(error => { if (error.name !== 'AbortError') console.warn('Bona vortaro:', error); });
  }

  word.addEventListener('input', () => {
    clearTimeout(timer);
    timer = setTimeout(search, PAUSE);
  });
  language.addEventListener('change', search);
})();
