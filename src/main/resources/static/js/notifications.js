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
  var REFRESH_MS = 20000;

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
