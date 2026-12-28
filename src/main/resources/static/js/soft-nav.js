/*
 * Moving between the menu pages and the filters of the staff pages without loading the whole page again:
 * - a click on a menu link, or on a filter or tab link inside the page, fetches the next page in the background and
 *   replaces only the main content; the menu, the bell and the top bar stay where they are;
 * - a search or filter form that uses GET is handled the same way;
 * - the address bar follows (pushState), so the Back and Forward buttons, a manual refresh and a copied link all work;
 * - while the answer is on its way, the main content is only dimmed a little (no layout change).
 * A link or form that cannot be handled this way is followed normally: sign-out, downloads, a link with data-hard, a
 * new tab, a click with Ctrl/Shift, a page that starts its own timers or connection (live chat, lists that refresh by
 * themselves), a page that is not a menu page (it needs its own Back link), or any answer that is not a normal page of
 * this area. Nothing about what is sent to the server changes.
 */
(function () {
    var SKIP = ['/login', '/logout', '/demo/login', '/set-password', '/forgot-password', '/account-locked', '/notifications'];
    var MARK = 'data-soft-nav-script';
    var controller = null;

    function samePath(a, b) { return (a.replace(/\/+$/, '') || '/') === (b.replace(/\/+$/, '') || '/'); }

    /** A page without scripts of its own in the body: such a page is safe to leave and to enter in the background. */
    function isClean(doc) {
        return Array.prototype.every.call(doc.querySelectorAll('body script:not([src])'), function (script) {
            return !!script.closest('main#main') || !!script.closest('aside.sidebar');
        }) && !doc.querySelector('script[src*="chat-client.js"]');
    }

    function menuPaths(doc) {
        return Array.prototype.map.call(doc.querySelectorAll('aside.sidebar nav a[href]'), function (a) {
            return new URL(a.getAttribute('href'), location.href).pathname;
        });
    }

    function usable(url) {
        if (!window.fetch || !window.DOMParser || !window.history.pushState) { return false; }
        if (url.origin !== location.origin) { return false; }
        if (!document.querySelector('main#main') || !document.querySelector('aside.sidebar')) { return false; }
        if (!isClean(document)) { return false; }
        if (/\/(export|download)/i.test(url.pathname)) { return false; }
        return SKIP.every(function (path) { return url.pathname !== path && url.pathname.indexOf(path + '/') !== 0; });
    }

    function runScripts(root) {
        root.querySelectorAll('script').forEach(function (old) {
            var script = document.createElement('script');
            Array.prototype.forEach.call(old.attributes, function (a) { script.setAttribute(a.name, a.value); });
            script.text = old.text;
            old.parentNode.replaceChild(script, old);
        });
    }

    function swap(doc, finalUrl, push, keepScroll) {
        var current = document.querySelector('main#main');
        var next = doc.querySelector('main#main');
        var nextNav = doc.querySelector('aside.sidebar nav');
        var currentNav = document.querySelector('aside.sidebar nav');
        if (!current || !next) { return false; }
        if (nextNav && currentNav) { currentNav.innerHTML = nextNav.innerHTML; }   // the active page and the counters

        var fresh = document.importNode(next, true);
        runScripts(fresh);
        current.className = fresh.className;   // a page can have its own style class (for example settings-page)
        current.replaceChildren.apply(current, Array.prototype.slice.call(fresh.childNodes));

        // Scripts that sit after the main content (for example the table search) are loaded again for the new content.
        document.querySelectorAll('script[' + MARK + ']').forEach(function (old) { old.remove(); });
        doc.querySelectorAll('body script[src]').forEach(function (src) {
            if (src.closest('main#main') || src.closest('aside.sidebar')) { return; }
            var script = document.createElement('script');
            script.src = src.getAttribute('src');
            script.setAttribute(MARK, '');
            document.body.appendChild(script);
        });

        if (doc.title) { document.title = doc.title; }
        var crumb = document.querySelector('[data-page-title]');
        if (crumb) { crumb.textContent = document.title; }
        if (push && finalUrl !== location.href) { history.pushState({ softNav: true }, '', finalUrl); }
        if (!keepScroll) { window.scrollTo(0, 0); }
        return true;
    }

    function go(url, push) {
        var main = document.querySelector('main#main');
        var keepScroll = samePath(url.pathname, location.pathname);
        if (controller) { controller.abort(); }
        controller = window.AbortController ? new AbortController() : null;
        main.classList.add('soft-loading');
        main.setAttribute('aria-busy', 'true');

        function leave(target) { window.location.assign(target || url.href); }
        function done() { main.classList.remove('soft-loading'); main.removeAttribute('aria-busy'); }

        fetch(url.href, {
            credentials: 'same-origin',
            headers: { 'X-Requested-With': 'soft-nav', 'Accept': 'text/html' },
            signal: controller ? controller.signal : undefined
        }).then(function (response) {
            var finalUrl = new URL(response.url);
            var isPage = (response.headers.get('content-type') || '').indexOf('text/html') === 0;
            if (!response.ok || !isPage || finalUrl.origin !== location.origin) { leave(response.url); return null; }
            return response.text().then(function (html) {
                var doc = new DOMParser().parseFromString(html, 'text/html');
                var area = function (d) { var e = d.querySelector('aside.sidebar .shell-area'); return e ? e.textContent.trim() : null; };
                var sameArea = area(doc) !== null && area(doc) === area(document);
                var allowed = samePath(finalUrl.pathname, location.pathname) ||
                    menuPaths(doc).some(function (p) { return samePath(p, finalUrl.pathname); });
                if (!sameArea || !allowed || !isClean(doc) || !doc.querySelector('main#main') ||
                        !swap(doc, finalUrl.href, push, keepScroll)) {
                    leave(finalUrl.href);
                }
            });
        }).catch(function (error) {
            if (error && error.name === 'AbortError') { return; }
            leave();
        }).then(done);
    }

    document.addEventListener('click', function (event) {
        if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) { return; }
        var link = event.target.closest ? event.target.closest('a[href]') : null;
        if (!link || !link.closest('aside.sidebar nav, main#main')) { return; }
        if ((link.target && link.target !== '_self') || link.hasAttribute('download') || link.hasAttribute('data-hard')) { return; }
        var url;
        try { url = new URL(link.href, location.href); } catch (e) { return; }
        if (url.pathname === location.pathname && url.search === location.search) {
            if (url.hash) { return; }                  // a jump inside the page
        }
        if (!usable(url)) { return; }
        event.preventDefault();
        go(url, true);
    });

    document.addEventListener('submit', function (event) {
        var form = event.target;
        if (event.defaultPrevented || !form.closest || !form.closest('main#main')) { return; }
        var method = (Element.prototype.getAttribute.call(form, 'method') || 'get').toLowerCase();
        var target = Element.prototype.getAttribute.call(form, 'target');
        if (method !== 'get' || form.hasAttribute('data-hard') || (target && target !== '_self')) { return; }
        var action = Element.prototype.getAttribute.call(form, 'action') || location.pathname;
        var url;
        try { url = new URL(action, location.href); } catch (e) { return; }
        if (!usable(url)) { return; }
        var data;
        try { data = new FormData(form, event.submitter || undefined); } catch (e) { data = new FormData(form); }
        var query = new URLSearchParams();
        data.forEach(function (value, key) { if (typeof value === 'string') { query.append(key, value); } });
        url.search = query.toString();
        event.preventDefault();
        go(url, true);
    });

    // Back and Forward: the page of that entry is shown in the same way, without adding another entry.
    window.addEventListener('popstate', function (event) {
        if (event.state && event.state.softNav) {
            var url = new URL(location.href);
            if (usable(url)) { go(url, false); } else { window.location.reload(); }
        }
    });

    // The first entry is marked too, so that Back to it shows its content again.
    try { history.replaceState(Object.assign({}, history.state, { softNav: true }), '', location.href); } catch (e) { /* ignore */ }
})();
