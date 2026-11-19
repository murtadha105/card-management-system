/*
 * Chat window for both sides. The page gives this script three things on the #messages element:
 *   data-chat-number  the public chat number (CHT-...)
 *   data-role         CUSTOMER or AGENT (which side this page is)
 *   data-ws           the WebSocket path prefix, for example /chat/ws/
 */
(function () {
    var box = document.getElementById('messages');
    if (!box) { return; }

    var chatNumber = box.getAttribute('data-chat-number');
    var role = box.getAttribute('data-role');
    var wsPath = box.getAttribute('data-ws');
    var form = document.getElementById('chat-form');
    var input = document.getElementById('chat-input');
    var sendButton = form ? form.querySelector('.chat-send') : null;
    var stateLabel = document.getElementById('chat-state');

    var socket = null;
    var retries = 0;
    var ended = false;

// this function try to make the each message content of
    function el(tag, className, text) {
        var node = document.createElement(tag);
        if (className) { node.className = className; }
        if (text !== undefined) { node.textContent = text; }
        return node;
    }

    var historyLoaded = false;

    function addMessage(message) {
        var placeholder = document.getElementById('chat-empty');

        if (placeholder) { placeholder.remove(); }
        // Tells the customer page that something new arrived (it shows a dot when the other tab is open).
        if (historyLoaded && message.sender !== role) {
            document.dispatchEvent(new CustomEvent('chat-incoming'));
        }

        if (message.sender === 'SYSTEM') {
            box.appendChild(el('div', 'chat-notice', message.text));
        } else {
            var own = message.sender === role;
            var bubble = el('div', 'bubble ' + (own ? 'bubble-own' : 'bubble-other'));
            var photo = /^\[photo:([0-9a-f-]{36})\]$/.exec(message.text);
            if (photo) {
                // A photo of the customer: a picture in the bubble, opened larger by a click.
                var src = (role === 'CUSTOMER' ? '/chat/' : '/agent/chats/') + encodeURIComponent(chatNumber)
                        + '/documents/' + photo[1];
                var link = el('a', 'chat-photo-link');
                link.href = src;
                link.target = '_blank';
                link.rel = 'noopener';
                var image = el('img', 'chat-photo');
                image.src = src;
                image.alt = 'Photo';
                image.loading = 'lazy';
                image.addEventListener('load', function () { box.scrollTop = box.scrollHeight; });
                link.appendChild(image);
                bubble.appendChild(link);
            } else {
                bubble.appendChild(el('span', null, message.text));
            }
            bubble.appendChild(el('small', null, (own ? 'You' : message.author) + ' · ' + message.time));
            box.appendChild(bubble);
        }
        box.scrollTop = box.scrollHeight;
    }

    function setState(status) {
        var cancel = document.getElementById('chat-cancel');
        if (cancel && status !== 'WAITING') { cancel.hidden = true; }
        if (stateLabel) {
            if (status === 'WAITING') {
                stateLabel.textContent = 'Waiting for an agent';
            } else if (status === 'ACTIVE') {
                stateLabel.textContent = role === 'CUSTOMER' ? 'Connected to an agent' : 'Active';
            } else {
                stateLabel.textContent = 'Chat ended';
            }
        }
        if (status === 'ENDED') {
            ended = true;
            if (input) { input.disabled = true; input.placeholder = 'This chat has ended'; }
            // A chat that ends before any message keeps its placeholder, so it now says the chat is over.
            // A page that was loaded as ended already shows the server's text (for example why it closed): keep it.
            var chatWindow = document.querySelector('.chat-window');
            var endedAtLoad = chatWindow && chatWindow.getAttribute('data-ended-at-load') === 'true';
            var waiting = document.getElementById('chat-empty');
            if (waiting && !endedAtLoad) { waiting.innerHTML = '<h2>This chat has ended</h2><p>You can start a new chat at any time.</p>'; }
            if (sendButton) { sendButton.disabled = true; }
            // The chat ended while the customer's page was open: load it once more so the page can offer the
            // optional rating. A page that was already loaded as ended never reloads, so there is no loop.
            if (role === 'CUSTOMER' && chatWindow && chatWindow.getAttribute('data-ended-at-load') === 'false') {
                setTimeout(function () { location.reload(); }, 1500);
            }
        }
    }

    function showHistory(messages, status) {
        box.querySelectorAll('.bubble, .chat-notice').forEach(function (node) { node.remove(); });
        historyLoaded = false;
        messages.forEach(addMessage);
        historyLoaded = true;
        setState(status);
    }

    function connect() {
        var scheme = location.protocol === 'https:' ? 'wss://' : 'ws://';
        socket = new WebSocket(scheme + location.host + wsPath + encodeURIComponent(chatNumber));

        // The server sends the whole chat and its state as soon as the connection opens, which also puts the
        // state label back after a "Connection lost" notice.
        socket.onopen = function () { retries = 0; };

        socket.onmessage = function (event) {
            var data = JSON.parse(event.data);
            if (data.type === 'history') {
                showHistory(data.messages, data.status);
            } else if (data.type === 'message') {
                addMessage(data.message);
            } else if (data.type === 'state') {
                setState(data.status);
            }
        };

        socket.onclose = function () {
            if (ended) { return; }
            // Never quiet: a dropped connection looks like "nobody is writing", so the label says what is happening.
            // The wait grows (2, 4, 6 ... up to 10 seconds) and the tries last about five minutes.
            if (retries < 40) {
                retries++;
                if (stateLabel) { stateLabel.textContent = 'Connection lost. Reconnecting...'; }
                setTimeout(connect, Math.min(2000 * retries, 10000));
            } else if (stateLabel) {
                stateLabel.textContent = 'Connection lost. Reload the page.';
            }
        };
    }

    if (form) {
        form.addEventListener('submit', function (event) {
            event.preventDefault();
            var text = input.value.trim();
            if (!text) { return; }
            if (!socket || socket.readyState !== WebSocket.OPEN) {
                // The text stays in the box, and the label tells the sender that nothing was sent.
                if (stateLabel) { stateLabel.textContent = 'Not connected. Your message was not sent yet.'; }
                return;
            }
            socket.send(JSON.stringify({ text: text }));
            input.value = '';
        });
    }

    connect();
})();
