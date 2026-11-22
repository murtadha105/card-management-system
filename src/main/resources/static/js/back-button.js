/*
 * A "Back" link at the top of the staff pages that are not a menu page (for example an open request or a finished chat).
 * - It goes one step back in the browser history, the same as the Back button of the browser, so the page the user came
 *   from is shown again (with the filters and the scroll position the browser keeps).
 * - If the page was opened directly (no earlier page of this site), it goes to the first page of the menu instead.
 * - It does nothing to the page itself: no request is sent and no connection is touched, so a live chat is not affected.
 * Pages without the side menu (sign-in, customer pages) are left alone.
 */
(function () {
    function start() {
        var menu = Array.prototype.slice.call(document.querySelectorAll('aside.sidebar nav a[href]'));
        var head = document.querySelector('main#main .page-head');
        if (!menu.length || !head || head.querySelector('.back-link')) { return; }

        var here = location.pathname.replace(/\/+$/, '') || '/';
        var onMenuPage = menu.some(function (a) {
            return (new URL(a.href, location.href).pathname.replace(/\/+$/, '') || '/') === here;
        });
        if (onMenuPage) { return; }

        var cameFromHere = false;
        try { cameFromHere = !!document.referrer && new URL(document.referrer).origin === location.origin; } catch (e) { /* ignore */ }

        var link = document.createElement('a');
        link.className = 'back-link';
        link.href = menu[0].href;
        link.innerHTML = '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m15 18-6-6 6-6"/></svg><span>Back</span>';
        link.addEventListener('click', function (event) {
            if (cameFromHere && window.history.length > 1) {
                event.preventDefault();
                window.history.back();
            }
        });
        head.parentNode.insertBefore(link, head);
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', start);
    } else {
        start();
    }
})();
