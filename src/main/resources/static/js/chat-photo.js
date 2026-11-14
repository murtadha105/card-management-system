/*
 * The customer sends a photo in the chat. The browser checks the type and the size first (so a wrong file is refused
 * at once), then posts it; the server checks everything again, because a browser check can always be skipped.
 */
(function () {
    var button = document.getElementById('photo-button');
    var input = document.getElementById('photo-input');
    var note = document.getElementById('photo-note');
    var token = document.getElementById('photo-csrf');
    if (!button || !input || !token) { return; }

    var MAX_BYTES = 2 * 1024 * 1024;

    function say(text, bad) {
        if (!note) { return; }
        note.textContent = text;
        note.classList.toggle('chat-photo-bad', !!bad);
    }

    button.addEventListener('click', function () { input.click(); });

    input.addEventListener('change', function () {
        var file = input.files && input.files[0];
        if (!file) { return; }
        if (file.type !== 'image/jpeg' && file.type !== 'image/png') {
            say('Only JPG and PNG photos can be sent.', true);
            input.value = '';
            return;
        }
        if (file.size > MAX_BYTES) {
            say('The photo is too big. The limit is 2 MB.', true);
            input.value = '';
            return;
        }
        // The warning is shown once per visit, before the first photo is sent.
        var warned = false;
        try { warned = sessionStorage.getItem('photo-warned') === '1'; } catch (e) { /* the page works without it */ }
        if (!warned) {
            var ok = window.confirm('Send this photo only if the agent asked for it. '
                + 'Do not send a photo that shows your PIN or the security code on the back of your card. Send it now?');
            if (!ok) { input.value = ''; return; }
            try { sessionStorage.setItem('photo-warned', '1'); } catch (e) { /* ignore */ }
        }
        var data = new FormData();
        data.append('file', file);
        button.disabled = true;
        say('Sending the photo...', false);
        fetch('/chat/' + encodeURIComponent(button.getAttribute('data-chat')) + '/documents', {
            method: 'POST',
            headers: { 'X-CSRF-TOKEN': token.value },
            body: data,
            credentials: 'same-origin'
        }).then(function (response) {
            return response.json().catch(function () { return { ok: false, error: 'The photo could not be sent.' }; });
        }).then(function (result) {
            say(result.ok ? 'Photo sent.' : (result.error || 'The photo could not be sent.'), !result.ok);
        }).catch(function () {
            say('The photo could not be sent. Check the connection and try again.', true);
        }).then(function () {
            button.disabled = false;
            input.value = '';
        });
    });
})();
