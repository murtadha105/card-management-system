/* The three-line button: hides the side menu for a wider page and remembers the choice in this browser. */
(function () {
    var KEY = 'sidebar-collapsed';
    var root = document.documentElement;

    function read() {
        try { return localStorage.getItem(KEY) === '1'; } catch (e) { return false; }
    }

    function save(collapsed) {
        try { localStorage.setItem(KEY, collapsed ? '1' : '0'); } catch (e) { /* the page still works without it */ }
    }

    root.classList.toggle('sidebar-collapsed', read());

    document.addEventListener('click', function (event) {
        var button = event.target.closest('.sidebar-toggle');
        if (!button) { return; }
        var collapsed = root.classList.toggle('sidebar-collapsed');
        button.setAttribute('aria-expanded', String(!collapsed));
        save(collapsed);
    });
})();
