/*
 * Quick replies for the support agent: ready messages that fill the message box. They never send anything:
 * the agent reads, edits and sends the message. {customer} and {agent} are replaced with the first names.
 * To change a message or add a group, edit the list below.
 */
(function () {
    var panel = document.getElementById('quick-replies');
    var input = document.getElementById('chat-input');
    if (!panel || !input) { return; }

    var groups = {
        'Greeting': [
            'Hello {customer}, this is {agent} from Beyon Money Card Support. How can I help you?',
            'Thank you for contacting us, {customer}. I am here to help.'
        ],
        'Verification': [
            'To protect your card, I will ask a few security questions first.',
            'Thank you, {customer}. Your identity is confirmed. How can I help?'
        ],
        'Waiting': [
            'Thank you. Please give me a moment while I check this for you.',
            'I am still checking this. Thank you for your patience.'
        ],
        'After a request': [
            'I have sent your request to our specialist team. I will tell you here when there is an update.',
            'Your request was sent to our specialist team, and they will contact you regarding it.',
            'Your payment did not reach the merchant. I have asked the Cards team to refund it once.'
        ],
        'Closing': [
            'Is there anything else I can help you with today?',
            'Thank you for contacting Beyon Money, {customer}. Have a good day.'
        ]
    };

    var customer = (panel.getAttribute('data-customer') || '').trim().split(/\s+/)[0] || 'there';
    var agent = (panel.getAttribute('data-agent') || '').trim() || 'your support agent';
    var names = Object.keys(groups);
    var current = names[0];
    var tabs = document.getElementById('qr-groups');
    var list = document.getElementById('qr-list');
    var body = document.getElementById('qr-body');
    var toggle = document.getElementById('qr-toggle');

    function fill(text) {
        return text.split('{customer}').join(customer).split('{agent}').join(agent);
    }

    function render() {
        tabs.textContent = '';
        list.textContent = '';
        names.forEach(function (name) {
            var tab = document.createElement('button');
            tab.type = 'button';
            tab.className = 'qr-tab' + (name === current ? ' qr-tab-active' : '');
            tab.textContent = name;
            tab.addEventListener('click', function () { current = name; render(); });
            tabs.appendChild(tab);
        });
        groups[current].forEach(function (template) {
            var text = fill(template);
            var item = document.createElement('button');
            item.type = 'button';
            item.className = 'qr-item';
            item.textContent = text;
            item.title = text;
            item.addEventListener('click', function () {
                if (input.disabled) { return; }
                input.value = text.slice(0, input.maxLength > 0 ? input.maxLength : text.length);
                input.focus();
                input.setSelectionRange(input.value.length, input.value.length);
            });
            list.appendChild(item);
        });
    }

    // The panel can be hidden to leave more room for the conversation. The choice is kept in this browser.
    function setOpen(open) {
        body.hidden = !open;
        toggle.textContent = open ? 'Hide' : 'Show';
        toggle.setAttribute('aria-expanded', String(open));
        try { localStorage.setItem('quick-replies-open', open ? '1' : '0'); } catch (e) { /* works without it */ }
    }

    toggle.addEventListener('click', function () { setOpen(body.hidden); });
    var saved = null;
    try { saved = localStorage.getItem('quick-replies-open'); } catch (e) { /* works without it */ }
    setOpen(saved !== '0');
    render();
})();
