/*
 * The app shell (presentation only):
 * - the three-line button narrows the side menu to an icon rail and remembers the choice in this browser;
 *   on a small screen the same button opens and closes the menu as a drawer;
 * - the top bar shows the title of the page next to the area name;
 * - the account menu closes when you click outside it or press Escape.
 */
(function () {
    var KEY = 'sidebar-collapsed';
    var root = document.documentElement;
    var narrow = window.matchMedia('(max-width: 900px)');

    function read() {
        try { return localStorage.getItem(KEY) === '1'; } catch (e) { return false; }
    }

    function save(collapsed) {
        try { localStorage.setItem(KEY, collapsed ? '1' : '0'); } catch (e) { /* the page still works without it */ }
    }

    root.classList.toggle('sidebar-collapsed', read());

    function ready() {
        var page = document.querySelector('.shell-crumb [data-page-title]');
        if (page) { page.textContent = document.title; }
        var button = document.querySelector('.sidebar-toggle');
        if (button) { button.setAttribute('aria-expanded', String(narrow.matches ? false : !read())); }
    }
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', ready);
    } else {
        ready();
    }

    function closeAccountMenu(except) {
        document.querySelectorAll('details.shell-user[open]').forEach(function (menu) {
            if (menu !== except) { menu.removeAttribute('open'); }
        });
    }

    document.addEventListener('click', function (event) {
        var button = event.target.closest('.sidebar-toggle');
        if (button) {
            if (narrow.matches) {
                button.setAttribute('aria-expanded', String(root.classList.toggle('drawer-open')));
            } else {
                var collapsed = root.classList.toggle('sidebar-collapsed');
                button.setAttribute('aria-expanded', String(!collapsed));
                save(collapsed);
            }
            return;
        }
        closeAccountMenu(event.target.closest('details.shell-user'));
        if (root.classList.contains('drawer-open') && !event.target.closest('.sidebar')) {
            root.classList.remove('drawer-open');
        }
    });

    document.addEventListener('keydown', function (event) {
        if (event.key === 'Escape') {
            closeAccountMenu(null);
            root.classList.remove('drawer-open');
        }
    });
})();
