package bh.beyonmoney.cardsystem.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * The waiting queue is drawn twice: by the server when the page opens, and by a script every few seconds.
 * Reject is for every waiting chat, so both must show it; if the script drew it only for some chats, the button
 * would appear and then disappear a moment after the page opened.
 */
class QueueRejectButtonTest {

    @Test
    void scriptDrawsRejectForEveryWaitingChat() throws Exception {
        String page = new String(new ClassPathResource("templates/agent-chats.html").getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);

        // the server-side rows have the Reject form without any condition
        assertTrue(page.contains("/reject(n=${c.chatNumber})"), "the server draws a Reject form");
        assertFalse(page.contains("th:if=\"${!c.recordFound}\""), "the server does not hide Reject for chats with a record");

        // the script draws it for every row, not only when no record was found
        int reject = page.indexOf("actionForm(c.chatNumber, 'reject'");
        assertTrue(reject > 0, "the script draws a Reject form");
        String before = page.substring(Math.max(0, reject - 120), reject);
        assertFalse(before.contains("recordFound"), "the script must not draw Reject only for some chats");
    }
}
