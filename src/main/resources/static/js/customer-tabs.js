/*
 * The customer page: the switch between "Chat" and "Request status" (a pill slides from one button to the other
 * and the content fades), and the CPR / Email switch of the check form. Without this script both tabs are still
 * there; only the movement is missing.
 */
(function () {
    // ---- Chat | Request status
    var sw = document.getElementById('cs-switch');
    if (sw) {
        var tabs = sw.querySelectorAll('.cs-tab');
        var panes = document.querySelectorAll('.cs-pane[data-pane]');
        var dot = document.getElementById('cs-dot');
        var messages = document.getElementById('messages');
        var active = sw.getAttribute('data-active') || 'chat';

        function select(name, moveFocus) {
            active = name;
            sw.setAttribute('data-active', name);
            tabs.forEach(function (tab) {
                var on = tab.getAttribute('data-tab') === name;
                tab.setAttribute('aria-selected', String(on));
                tab.tabIndex = on ? 0 : -1;
                if (on && moveFocus) { tab.focus(); }
            });
            panes.forEach(function (pane) {
                pane.classList.toggle('cs-active', pane.getAttribute('data-pane') === name);
            });
            if (name === 'chat') {
                if (dot) { dot.hidden = true; }
                if (messages) { messages.scrollTop = messages.scrollHeight; }
            }
            // The address keeps the tab, so a refresh stays where the customer was.
            try { history.replaceState(null, '', location.pathname + (name === 'status' ? '?tab=status' : '')); } catch (e) { /* not important */ }
        }

        tabs.forEach(function (tab, index) {
            tab.addEventListener('click', function () { select(tab.getAttribute('data-tab'), false); });
            tab.addEventListener('keydown', function (event) {
                if (event.key === 'ArrowRight' || event.key === 'ArrowLeft') {
                    select(tabs[(index + 1) % tabs.length].getAttribute('data-tab'), true);
                    event.preventDefault();
                }
            });
        });

        // A new message while the customer looks at the other tab: a small dot on "Chat".
        document.addEventListener('chat-incoming', function () {
            if (active !== 'chat' && dot) { dot.hidden = false; }
        });
        select(active, false);
    }

    // ---- CPR | Email in the check form
    document.querySelectorAll('[data-seg]').forEach(function (seg) {
        var radios = seg.querySelectorAll('input[type=radio]');
        var form = seg.closest('form');
        var label = form ? form.querySelector('#cs-secret-label') : null;
        var secret = form ? form.querySelector('#cs-secret') : null;
        function sync() {
            var value = seg.querySelector('input:checked').value;
            seg.setAttribute('data-active', value);
            if (label && secret) {
                label.textContent = value === 'email' ? 'Registered email' : 'CPR (9 digits)';
                secret.placeholder = value === 'email' ? 'name@example.com' : '9 digits';
                secret.inputMode = value === 'email' ? 'email' : 'numeric';
                secret.value = '';
            }
        }
        radios.forEach(function (radio) { radio.addEventListener('change', sync); });
        sync();
    });
})();
