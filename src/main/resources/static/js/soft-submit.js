/*
 * Forms of the staff pages feel lighter (presentation only, nothing about what the form sends changes):
 * - the button that was pressed shows a small spinner and ignores a second click while the page is on its way;
 * - after the form is answered, the page comes back at the same scroll position instead of jumping to the top.
 */
(function () {
    var KEY = 'soft-scroll';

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

    document.addEventListener('submit', function (event) {
        var form = event.target;
        var button = event.submitter || form.querySelector('button[type=submit], button:not([type])');
        // Wait one tick: a form that another script handles itself (it calls preventDefault) is left alone.
        setTimeout(function () {
            if (event.defaultPrevented) { return; }
            remember();
            if (button) {
                button.classList.add('is-pending');
                button.setAttribute('aria-busy', 'true');
            }
        }, 0);
    });

    // Coming back with the Back button must not show a button that is still waiting.
    window.addEventListener('pageshow', clearPending);
    restore();
})();
