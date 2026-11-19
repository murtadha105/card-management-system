/*
 * Forms of the staff pages feel lighter (presentation only, nothing about what the form sends changes):
 * - the button that was pressed shows a small spinner and ignores a second click while the answer is on its way;
 * - the form is sent in the background and only the main content is replaced by the answer, so the menu, the bell
 *   and the top bar stay where they are, the scroll position stays, and nothing flashes;
 * - a form that cannot be handled this way is sent normally: a form with data-hard, a file upload, a sign-in or
 *   sign-out form, and every form of a live chat page (those pages keep an open connection).
 * If the answer is not a normal page of this site, the browser simply goes to it, as it would have done anyway.
 */
(function () {
    var KEY = 'soft-scroll';
    var SKIP_ACTIONS = ['/login', '/logout', '/demo/login', '/set-password', '/forgot-password', '/account-locked'];

    // A form with a field called "action", "method" or "target" hides the real property of the form (form.action is then
    // that field), so the attributes are read directly. A button with its own formaction decides where the form goes.
    function attr(element, name) { return Element.prototype.getAttribute.call(element, name); }

    function targetUrl(form, submitter) {
        var own = submitter && submitter.hasAttribute('formaction') ? attr(submitter, 'formaction') : null;
        return new URL(own || attr(form, 'action') || location.href, location.href);
    }

    function methodOf(form, submitter) {
        var own = submitter && submitter.hasAttribute('formmethod') ? attr(submitter, 'formmethod') : null;
        return (own || attr(form, 'method') || 'get').toLowerCase();
    }

    function remember() {
        try {
            sessionStorage.setItem(KEY, JSON.stringify({ path: location.pathname, y: window.scrollY, at: Date.now() }));
        } catch (e) { /* the page works without it */ }
    }

    function restore() {
        try {
            var saved = JSON.parse(sessionStorage.getItem(KEY) || 'null');
            sessionStorage.removeItem(KEY);
            if (saved && saved.path === location.pathname && Date.now() - saved.at < 8000 && saved.y > 0) {
                window.scrollTo(0, saved.y);
            }
        } catch (e) { /* ignore */ }
    }

    function clearPending() {
        document.querySelectorAll('.is-pending').forEach(function (button) {
            button.classList.remove('is-pending');
            button.removeAttribute('aria-busy');
        });
    }

    function pend(button) {
        if (button) {
            button.classList.add('is-pending');
            button.setAttribute('aria-busy', 'true');
        }
    }

    /** True when this form may be sent in the background. */
    function canSendInBackground(form, submitter) {
        if (!window.fetch || !window.DOMParser) { return false; }
        if (methodOf(form, submitter) !== 'post') { return false; }
        var target = attr(form, 'target');
        if (form.hasAttribute('data-hard') || target && target !== '_self') { return false; }
        if ((attr(form, 'enctype') || '').toLowerCase().indexOf('multipart') === 0) { return false; }
        if (!document.querySelector('main#main')) { return false; }
        if (document.querySelector('script[src*="chat-client.js"]')) { return false; }
        var url;
        try { url = targetUrl(form, submitter); } catch (e) { return false; }
        if (url.origin !== location.origin) { return false; }
        return SKIP_ACTIONS.every(function (path) { return url.pathname !== path; });
    }

    /** Puts the new content in place of the old one in one step; scripts of the content are started again. */
    function swapContent(doc, finalUrl) {
        var current = document.querySelector('main#main');
        var next = doc.querySelector('main#main');
        if (!current || !next) { return false; }
        var y = window.scrollY;
        var nextNav = doc.querySelector('aside.sidebar nav');
        var currentNav = document.querySelector('aside.sidebar nav');
        if (nextNav && currentNav) { currentNav.innerHTML = nextNav.innerHTML; }   // counters and the active page
        var fresh = document.importNode(next, true);
        fresh.querySelectorAll('script').forEach(function (old) {
            var script = document.createElement('script');
            Array.prototype.forEach.call(old.attributes, function (a) { script.setAttribute(a.name, a.value); });
            script.text = old.text;
            old.parentNode.replaceChild(script, old);
        });
        current.replaceChildren.apply(current, Array.prototype.slice.call(fresh.childNodes));
        if (doc.title) { document.title = doc.title; }
        if (finalUrl && finalUrl !== location.href) { history.pushState({ soft: true }, '', finalUrl); }
        window.scrollTo(0, y);
        return true;
    }

    function sendInBackground(form, submitter) {
        var data;
        try { data = new FormData(form, submitter || undefined); } catch (e) { data = new FormData(form); }
        pend(submitter);
        fetch(targetUrl(form, submitter).href, {
            method: 'POST',
            body: data,
            credentials: 'same-origin',
            headers: { 'X-Requested-With': 'soft-submit' },
            redirect: 'follow'
        }).then(function (response) {
            var sameSite = new URL(response.url).origin === location.origin;
            var isPage = (response.headers.get('content-type') || '').indexOf('text/html') === 0;
            if (!sameSite || !isPage) { window.location.assign(response.url); return null; }
            return response.text().then(function (html) {
                var doc = new DOMParser().parseFromString(html, 'text/html');
                var sameArea = doc.querySelector('aside.sidebar') && document.querySelector('aside.sidebar');
                // A live chat page keeps an open connection started by its own script, so it is loaded as a whole page.
                var liveChat = doc.querySelector('script[src*="chat-client.js"]');
                if (!sameArea || liveChat || !swapContent(doc, response.url)) { window.location.assign(response.url); }
            });
        }).catch(function () {
            // The form may or may not have reached the server, so it is never sent again: the page is loaded to show
            // the real state.
            window.location.reload();
        }).then(clearPending);
    }

    document.addEventListener('submit', function (event) {
        var form = event.target;
        var button = event.submitter || form.querySelector('button[type=submit], button:not([type])');
        // The handlers written on the form itself have already run when this one runs (it listens on the page).
        // A form that another script handles itself (it called preventDefault) is left alone.
        if (event.defaultPrevented) { return; }
        if (canSendInBackground(form, event.submitter)) {
            event.preventDefault();   // must happen now: after this moment the browser has already started to leave the page
            if (button && button.classList.contains('is-pending')) { return; }   // a second click is ignored
            sendInBackground(form, event.submitter);
            return;
        }
        // Wait one tick, as before, in case a later script prevents the submit.
        setTimeout(function () {
            if (event.defaultPrevented) { return; }
            remember();
            pend(button);
        }, 0);
    });

    // A page the browser reached through the Back button after a background step is loaded again, so it is current.
    window.addEventListener('popstate', function (event) {
        if (event.state && event.state.soft) { window.location.reload(); }
    });

    // Coming back with the Back button must not show a button that is still waiting.
    window.addEventListener('pageshow', clearPending);
    restore();
})();
