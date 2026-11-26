package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.chat.ChatHub;
import bh.beyonmoney.cardsystem.chat.ChatSocketHandler;
import bh.beyonmoney.cardsystem.controller.ChatController;
import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Chat access key, rate limits, chat controller and WebSocket entry */
class ChatAccessTest {
    private static final java.util.List<org.junit.jupiter.api.function.Executable> RESULTS = new java.util.ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    static ChatSession chatWithKey(ChatAccess access, String key) {
        ChatSession chat = mock(ChatSession.class);
        when(chat.getAccessKeyHash()).thenReturn(key == null ? null : access.hash(key));
        when(chat.getChatNumber()).thenReturn("CH-1");
        return chat;
    }

    static HttpServletRequest request(String ip, Cookie... cookies) {
        HttpServletRequest r = mock(HttpServletRequest.class);
        when(r.getRemoteAddr()).thenReturn(ip);
        when(r.getCookies()).thenReturn(cookies.length == 0 ? null : cookies);
        when(r.isSecure()).thenReturn(false);
        return r;
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Chat access key, rate limits, chat controller and WebSocket entry")
    void everythingHolds() throws Exception {
        RESULTS.clear();
        ChatAccess access = new ChatAccess();

        // ---- ChatAccess
        String k1 = access.newKey(), k2 = access.newKey();
        check("keys are different each time and long enough", !k1.equals(k2) && k1.length() >= 43);
        check("hash is 64 hex characters and always the same", access.hash(k1).matches("[0-9a-f]{64}") && access.hash(k1).equals(access.hash(k1)));
        check("different keys give different hashes", !access.hash(k1).equals(access.hash(k2)));
        ChatSession mine = chatWithKey(access, k1);
        check("right key opens", access.allows(mine, k1));
        check("wrong key refused", !access.allows(mine, k2));
        check("no key refused", !access.allows(mine, null) && !access.allows(mine, "  "));
        check("old chat without a fingerprint opens for nobody", !access.allows(chatWithKey(access, null), k1));
        Cookie[] jar = { new Cookie("chat_key_CH-2", "other"), new Cookie("chat_key_CH-1", k1), new Cookie("JSESSIONID", "x") };
        check("cookie picked per chat number", access.keyFrom(jar, "CH-1").equals(k1) && access.keyFrom(jar, "CH-2").equals("other") && access.keyFrom(jar, "CH-3") == null);
        check("no cookies at all gives null", access.keyFrom(null, "CH-1") == null && access.keyFromHeader(null, "CH-1") == null);
        check("header parsed", k1.equals(access.keyFromHeader(List.of("a=b; chat_key_CH-1=" + k1 + "; z=1"), "CH-1")));
        check("header of another chat ignored", access.keyFromHeader(List.of("chat_key_CH-2=zzz"), "CH-1") == null);
        check("prefix of another number not mixed up", access.keyFromHeader(List.of("chat_key_CH-11=zzz"), "CH-1") == null);
        Cookie c = access.cookieFor("CH-1", k1, true);
        check("cookie flags: HttpOnly, Secure when asked, path /, 24 h, SameSite Lax",
                c.isHttpOnly() && c.getSecure() && "/".equals(c.getPath()) && c.getMaxAge() == 24 * 3600 && "Lax".equals(c.getAttribute("SameSite")) && c.getName().equals("chat_key_CH-1"));
        check("cookie not Secure on plain http (local testing)", !access.cookieFor("CH-1", k1, false).getSecure());

        // ---- AttemptLimiter with its own limit
        AtomicReference<LocalDateTime> now = new AtomicReference<>(LocalDateTime.of(2026, 11, 2, 10, 0));
        AttemptLimiter lim = new AttemptLimiter(now::get);
        for (int i = 0; i < 2; i++) lim.recordFailure("start:1");
        check("2 of 3 starts: not blocked", !lim.isBlocked("start:1", 3));
        lim.recordFailure("start:1");
        check("3 of 3 starts: blocked", lim.isBlocked("start:1", 3));
        check("another address is free", !lim.isBlocked("start:2", 3));
        check("the old one-argument check still uses 5", !lim.isBlocked("start:1"));
        now.set(now.get().plusMinutes(16));
        check("after 15 minutes the block is gone", !lim.isBlocked("start:1", 3));

        // ---- ChatService.start stores only the hash of the key it returns
        ChatSessionRepository repo = mock(ChatSessionRepository.class);
        CustomerRepository custs = mock(CustomerRepository.class);
        when(custs.findByCpr(anyString())).thenReturn(Optional.empty());
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        ChatService service = new ChatService(repo, custs, mock(AuditService.class), mock(StaffAccountRepository.class), access);
        StartedChat started = service.start("Ali Hasan", "900101010", "33112233", "Card");
        ArgumentCaptor<ChatSession> saved = ArgumentCaptor.forClass(ChatSession.class);
        verify(repo).saveAndFlush(saved.capture());
        check("start returns a key and the saved chat holds its hash, not the key",
                started.accessKey() != null && access.hash(started.accessKey()).equals(saved.getValue().getAccessKeyHash())
                        && !started.accessKey().equals(saved.getValue().getAccessKeyHash()) && access.allows(saved.getValue(), started.accessKey()));

        // ---- ChatController
        ChatService cs = mock(ChatService.class);
        ChatRatingService rating = mock(ChatRatingService.class);
        AttemptLimiter limiter = new AttemptLimiter();
        ChatController ctl = new ChatController(cs, rating, mock(RequestStatusService.class), mock(RequestStatusSession.class), access, limiter);
        ChatSession chat = chatWithKey(access, k1);
        when(cs.find("CH-1")).thenReturn(Optional.of(chat));
        when(cs.find("CH-404")).thenReturn(Optional.empty());

        RedirectAttributes ra = mock(RedirectAttributes.class);
        String page = ctl.chat("CH-1", request("1.1.1.1", new Cookie("chat_key_CH-1", k1)), ra, new ExtendedModelMap());
        check("owner opens the chat page", "chat".equals(page));

        ra = mock(RedirectAttributes.class);
        page = ctl.chat("CH-1", request("2.2.2.2"), ra, new ExtendedModelMap());
        check("no key: sent to start with the 'another browser' message", "redirect:/chat/start".equals(page));
        verify(ra).addFlashAttribute("error", ChatController.NOT_YOURS);

        RedirectAttributes ra2 = mock(RedirectAttributes.class);
        String page2 = ctl.chat("CH-404", request("3.3.3.3"), ra2, new ExtendedModelMap());
        check("unknown number gives the very same answer", "redirect:/chat/start".equals(page2));
        verify(ra2).addFlashAttribute("error", ChatController.NOT_YOURS);

        ra = mock(RedirectAttributes.class);
        page = ctl.chat("CH-1", request("4.4.4.4", new Cookie("chat_key_CH-1", k2)), ra, new ExtendedModelMap());
        check("wrong key refused", "redirect:/chat/start".equals(page));

        ra = mock(RedirectAttributes.class);
        page = ctl.rate("CH-1", "yes", null, false, request("5.5.5.5"), ra);
        check("rating without the key refused and nothing saved", "redirect:/chat/start".equals(page));
        verify(rating, never()).rate(anyString(), anyBoolean(), any(), anyBoolean());

        ra = mock(RedirectAttributes.class);
        page = ctl.rate("CH-1", "yes", "ok", false, request("1.1.1.1", new Cookie("chat_key_CH-1", k1)), ra);
        check("rating with the key goes through", "redirect:/chat/CH-1".equals(page));
        verify(rating).rate("CH-1", true, "ok", false);

        ra = mock(RedirectAttributes.class);
        page = ctl.rate("CH-1", "no", "too slow", true, request("1.1.1.1", new Cookie("chat_key_CH-1", k1)), ra);
        check("a thumbs down with the permission to be contacted goes through", "redirect:/chat/CH-1".equals(page));
        verify(rating).rate("CH-1", false, "too slow", true);

        ra = mock(RedirectAttributes.class);
        page = ctl.rate("CH-1", null, "no choice", false, request("1.1.1.1", new Cookie("chat_key_CH-1", k1)), ra);
        check("no thumbs chosen: refused with a clear message and nothing more is saved", "redirect:/chat/CH-1".equals(page));
        verify(ra).addFlashAttribute("ratingError", "Choose thumbs up or thumbs down");
        verify(rating, never()).rate("CH-1", true, "no choice", false);

        // 20 wrong lookups from one address, then even the right key waits
        for (int i = 0; i < 20; i++) ctl.chat("CH-" + i, request("9.9.9.9"), mock(RedirectAttributes.class), new ExtendedModelMap());
        ra = mock(RedirectAttributes.class);
        page = ctl.chat("CH-1", request("9.9.9.9", new Cookie("chat_key_CH-1", k2)), ra, new ExtendedModelMap());
        check("after 20 wrong tries a wrong key from the address has to wait", "redirect:/chat/start".equals(page));
        verify(ra).addFlashAttribute("error", ChatController.TOO_MANY_TRIES);
        ra = mock(RedirectAttributes.class);
        page = ctl.chat("CH-1", request("9.9.9.9", new Cookie("chat_key_CH-1", k1)), ra, new ExtendedModelMap());
        check("the owner with the right key still opens the chat from a waiting address", "chat".equals(page));
        ra = mock(RedirectAttributes.class);
        page = ctl.chat("CH-1", request("1.1.1.1", new Cookie("chat_key_CH-1", k1)), ra, new ExtendedModelMap());
        check("a different address is not affected", "chat".equals(page));

        // start: cookie is set, limit of 5 chats per device (a browser with its own device cookie)
        ChatService cs2 = mock(ChatService.class);
        when(cs2.start(anyString(), anyString(), anyString(), any())).thenReturn(new StartedChat("CH-7", "KEY7"));
        ChatController ctl2 = new ChatController(cs2, rating, mock(RequestStatusService.class), mock(RequestStatusSession.class), access, new AttemptLimiter());
        Cookie device = new Cookie("cms_device", "11111111-1111-1111-1111-111111111111");
        HttpServletResponse resp = mock(HttpServletResponse.class);
        ra = mock(RedirectAttributes.class);
        page = ctl2.start("Ali Hasan", "900101010", "33112233", "x", request("7.7.7.7", device), resp, ra);
        ArgumentCaptor<Cookie> cookie = ArgumentCaptor.forClass(Cookie.class);
        verify(resp).addCookie(cookie.capture());
        check("start redirects to the chat and gives the browser its key cookie",
                "redirect:/chat/CH-7".equals(page) && cookie.getValue().getName().equals("chat_key_CH-7") && cookie.getValue().getValue().equals("KEY7") && cookie.getValue().isHttpOnly());
        for (int i = 0; i < 4; i++) {
            ctl2.start("Ali Hasan", "900101010", "33112233", "x", request("7.7.7.7", device), mock(HttpServletResponse.class), mock(RedirectAttributes.class));
        }
        ra = mock(RedirectAttributes.class);
        HttpServletResponse resp4 = mock(HttpServletResponse.class);
        page = ctl2.start("Ali Hasan", "900101010", "33112233", "x", request("7.7.7.7", device), resp4, ra);
        check("6th chat from the same device in 15 minutes refused, no cookie, no chat created", "redirect:/chat/start".equals(page));
        verify(ra).addFlashAttribute("error", ChatController.TOO_MANY_CHATS);
        verify(resp4, never()).addCookie(any());
        verify(cs2, times(5)).start(anyString(), anyString(), anyString(), any());
        page = ctl2.start("Ali Hasan", "900101010", "33112233", "x", request("7.7.7.7", new Cookie("cms_device", "22222222-2222-2222-2222-222222222222")), mock(HttpServletResponse.class), mock(RedirectAttributes.class));
        check("another device on the same Wi-Fi can still start", "redirect:/chat/CH-7".equals(page));
        page = ctl2.start("Ali Hasan", "900101010", "33112233", "x", request("8.8.8.8"), mock(HttpServletResponse.class), mock(RedirectAttributes.class));
        check("another address can still start", "redirect:/chat/CH-7".equals(page));

        ChatService cs3 = mock(ChatService.class);
        when(cs3.start(anyString(), anyString(), anyString(), any())).thenThrow(new IllegalArgumentException("Please enter your full name"));
        AttemptLimiter l3 = new AttemptLimiter();
        ChatController ctl3 = new ChatController(cs3, rating, mock(RequestStatusService.class), mock(RequestStatusSession.class), access, l3);
        for (int i = 0; i < 5; i++) ctl3.start("", "x", "y", null, request("6.6.6.6"), mock(HttpServletResponse.class), mock(RedirectAttributes.class));
        check("invalid forms do not use up the 3 chat starts", !l3.isBlocked("start:6.6.6.6", 3));

        // ---- Socket handler
        ChatHub hub = mock(ChatHub.class);
        ChatMessageService msgs = mock(ChatMessageService.class);
        ChatService cs4 = mock(ChatService.class);
        when(cs4.find("CH-1")).thenReturn(Optional.of(chat));
        when(cs4.find("CH-404")).thenReturn(Optional.empty());
        AttemptLimiter l4 = new AttemptLimiter();
        ChatSocketHandler handler = new ChatSocketHandler(hub, cs4, msgs, access, l4);

        WebSocketSession ok = socket("/chat/ws/CH-1", "chat_key_CH-1=" + k1, "1.1.1.1");
        handler.afterConnectionEstablished(ok);
        check("socket with the key joins the chat", verifyJoined(hub, ok));

        WebSocketSession nokey = socket("/chat/ws/CH-1", null, "2.2.2.2");
        handler.afterConnectionEstablished(nokey);
        verify(nokey).close(CloseStatus.POLICY_VIOLATION);
        check("socket without the key is closed", true);

        WebSocketSession wrong = socket("/chat/ws/CH-1", "chat_key_CH-1=" + k2, "2.2.2.2");
        handler.afterConnectionEstablished(wrong);
        verify(wrong).close(CloseStatus.POLICY_VIOLATION);
        check("socket with a wrong key is closed", true);

        WebSocketSession missing = socket("/chat/ws/CH-404", "chat_key_CH-404=" + k1, "2.2.2.2");
        handler.afterConnectionEstablished(missing);
        verify(missing).close(CloseStatus.POLICY_VIOLATION);
        check("socket for an unknown chat is closed", true);

        for (int i = 0; i < 20; i++) handler.afterConnectionEstablished(socket("/chat/ws/CH-1", null, "3.3.3.3"));
        WebSocketSession blocked = socket("/chat/ws/CH-1", "chat_key_CH-1=" + k2, "3.3.3.3");
        handler.afterConnectionEstablished(blocked);
        verify(blocked).close(CloseStatus.POLICY_VIOLATION);
        check("after 20 wrong socket tries a wrong key from the address is closed", true);
        WebSocketSession owner = socket("/chat/ws/CH-1", "chat_key_CH-1=" + k1, "3.3.3.3");
        handler.afterConnectionEstablished(owner);
        verify(owner, never()).close(any(CloseStatus.class));
        check("the owner with the right key still joins from a waiting address", true);

        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }

    static WebSocketSession socket(String path, String cookieHeader, String ip) throws Exception {
        WebSocketSession s = mock(WebSocketSession.class);
        when(s.getUri()).thenReturn(new URI("ws://localhost" + path));
        HttpHeaders h = new HttpHeaders();
        if (cookieHeader != null) h.add(HttpHeaders.COOKIE, cookieHeader);
        when(s.getHandshakeHeaders()).thenReturn(h);
        when(s.getRemoteAddress()).thenReturn(new InetSocketAddress(InetAddress.getByName(ip), 5555));
        when(s.getAttributes()).thenReturn(new HashMap<>());
        when(s.getPrincipal()).thenReturn(null);
        return s;
    }

    static boolean verifyJoined(ChatHub hub, WebSocketSession s) {
        try { verify(hub).join("CH-1", s); return true; } catch (Throwable t) { return false; }
    }
}
