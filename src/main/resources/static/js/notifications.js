/* The notification bell: a number on the bell, a list that opens under it, a click on a line opens the page it is about. */
(function () {
  var bell = document.querySelector('[data-bell]');
  if (!bell) { return; }
  var button = bell.querySelector('.bell-btn');
  var count = bell.querySelector('.bell-count');
  var panel = bell.querySelector('.bell-panel');
  var list = bell.querySelector('.bell-list');
  var empty = bell.querySelector('.bell-empty');
  var all = bell.querySelector('.bell-all');
  var clear = bell.querySelector('.bell-clear');
  var csrfName = bell.getAttribute('data-csrf-name');
  var csrfToken = bell.getAttribute('data-csrf-token');
  var REFRESH_MS = 10000;   // the server writes new lines every 5 seconds, so a line shows within about 15 seconds

  function post(url) {
    var headers = {};
    headers[csrfName.indexOf('_') === 0 ? 'X-CSRF-TOKEN' : csrfName] = csrfToken;
    return fetch(url, { method: 'POST', headers: headers, credentials: 'same-origin' });
  }

  function render(data) {
    var unread = data.unread || 0;
    count.textContent = unread > 99 ? '99+' : String(unread);
    count.hidden = unread === 0;
    button.setAttribute('aria-label', unread === 0 ? 'Notifications' : 'Notifications, ' + unread + ' unread');
    list.textContent = '';
    (data.items || []).forEach(function (item) {
      var li = document.createElement('li');
      var a = document.createElement('button');
      a.type = 'button';
      a.className = 'bell-item' + (item.read ? '' : ' bell-unread');
      var text = document.createElement('span');
      text.className = 'bell-text';
      text.textContent = item.message;
      var when = document.createElement('span');
      when.className = 'bell-when';
      when.textContent = item.ago;
      a.appendChild(text);
      a.appendChild(when);
      a.addEventListener('click', function () {
        post(bell.getAttribute('data-open-url') + item.id + '/open')
          .then(function (r) { return r.ok ? r.json() : null; })
          .then(function (json) { if (json && json.url) { window.location.href = json.url; } });
      });
      li.appendChild(a);
      list.appendChild(li);
    });
    empty.hidden = (data.items || []).length > 0;
    if (typeof data.pendingAccess === 'number') { showPendingAccess(data.pendingAccess); }
  }

  /** The red number on "Access requests" (menu) and on the Pending tab follows the real count, without a reload. */
  function setBadge(host, className, number) {
    var badge = host.querySelector('.' + className);
    if (number <= 0) { if (badge) { badge.remove(); } return; }
    if (!badge) {
      badge = document.createElement('span');
      badge.className = className;
      host.appendChild(badge);
    }
    badge.textContent = String(number);
  }

  function showPendingAccess(number) {
    var menu = document.querySelector('aside.sidebar nav a[href$="/admin/requests"]');
    var tab = document.querySelector('.tabs a.tab[href*="status=pending"]');
    var badge = (tab || menu) && (tab || menu).querySelector(tab ? '.tab-count' : '.nav-count');
    var shown = badge ? parseInt(badge.textContent, 10) || 0 : 0;   // what this page was drawn with
    if (menu) { setBadge(menu, 'nav-count', number); }
    if (tab) { setBadge(tab, 'tab-count', number); }
    if (tab && tab.classList.contains('tab-active') && shown !== number) { reloadRequestList(); }
  }

  /**
   * The list of pending requests is drawn by the server when the page opens, so a request that arrives later made the
   * number grow but not the list. The new requests are fetched and ADDED to the list: the rows already there, and any
   * note the admin is typing in them, are never touched. (An empty list has nothing to type in, so it is simply redrawn.)
   */
  function reloadRequestList() {
    var current = document.querySelector('main#main');
    if (!current) { return; }
    fetch(window.location.href, { credentials: 'same-origin', cache: 'no-store' })
      .then(function (r) { return r.ok ? r.text() : null; })
      .then(function (html) {
        if (!html) { return; }
        var next = new DOMParser().parseFromString(html, 'text/html').querySelector('main#main');
        if (!next) { return; }
        var oldBody = current.querySelector('table.table tbody');
        var newBody = next.querySelector('table.table tbody');
        if (!oldBody || !newBody) {
          // No table yet ("No pending requests"): nothing can be typed, so the whole content is replaced.
          current.replaceChildren.apply(current, Array.prototype.slice.call(document.importNode(next, true).childNodes));
          return;
        }
        var known = {};
        var still = {};
        Array.prototype.forEach.call(oldBody.querySelectorAll('tr'), function (row) { known[rowKey(row)] = true; });
        Array.prototype.forEach.call(newBody.querySelectorAll('tr'), function (row) {
          still[rowKey(row)] = true;
          if (!known[rowKey(row)]) {
            var added = document.importNode(row, true);
            added.classList.add('row-new');
            oldBody.appendChild(added);
          }
        });
        // A request decided elsewhere (another admin) is no longer pending: its row goes, unless a note is being typed in it;
        // then it stays, its buttons are switched off and it says why, so nothing typed is lost and no wrong decision is sent.
        Array.prototype.forEach.call(oldBody.querySelectorAll('tr'), function (row) {
          if (still[rowKey(row)] || row.classList.contains('row-gone')) { return; }
          var note = row.querySelector('input.admin-note');
          if (!note || note.value.trim() === '') { row.remove(); return; }
          row.classList.add('row-gone');
          Array.prototype.forEach.call(row.querySelectorAll('button'), function (b) { b.disabled = true; });
          var label = document.createElement('p');
          label.className = 'card-sub';
          label.textContent = 'This request was already decided by someone else.';
          note.parentNode.appendChild(label);
        });
      })
      .catch(function () { /* the next round tries again */ });
  }

  /** A row is known by the request it decides (the id inside the form address); a row without one by its text. */
  function rowKey(row) {
    var form = row.querySelector('form[action*="/admin/requests/"]');
    return form ? form.getAttribute('action') : row.textContent.replace(/\s+/g, ' ').trim();
  }

  function refresh() {
    fetch(bell.getAttribute('data-list-url'), { credentials: 'same-origin', cache: 'no-store' })
      .then(function (r) { return r.ok ? r.json() : null; })
      .then(function (data) { if (data) { render(data); } })
      .catch(function () { /* the bell stays as it was; the next round tries again */ });
  }

  button.addEventListener('click', function () {
    var open = panel.hidden;
    panel.hidden = !open;
    button.setAttribute('aria-expanded', String(open));
    if (open) { refresh(); }
  });
  document.addEventListener('click', function (e) {
    if (!bell.contains(e.target)) { panel.hidden = true; button.setAttribute('aria-expanded', 'false'); }
  });
  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape') { panel.hidden = true; button.setAttribute('aria-expanded', 'false'); }
  });
  all.addEventListener('click', function () {
    post(bell.getAttribute('data-read-all-url')).then(refresh);
  });

  clear.addEventListener('click', function () {
    post(bell.getAttribute('data-clear-url')).then(refresh);
  });

  refresh();
  window.setInterval(function () { if (!document.hidden) { refresh(); } }, REFRESH_MS);
})();
