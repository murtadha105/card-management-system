package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.ChatSession;
import jakarta.servlet.http.Cookie;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * Who may open a chat as the customer. The chat number is only the name of the chat, like a room number. The
 * key is what opens it: a secret made when the chat starts, handed to the customer's browser as a cookie, while
 * only its fingerprint is kept in the database. A person who knows the number but has no key gets nothing.
 */
@Component
public class ChatAccess {

    public static final Duration COOKIE_LIFE = Duration.ofHours(24);
    static final String COOKIE_PREFIX = "chat_key_";

    private final SecureRandom random = new SecureRandom();

    /** 32 random bytes, written as text that is safe inside a cookie. */
    public String newKey() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** The fingerprint kept in the database:*  the same key always gives the same 64 characters. */

    public String hash(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** True only when the key presented fits the fingerprint of this chat. A chat without a fingerprint opens for nobody. */
    public boolean allows(ChatSession chat, String presentedKey) {
        String stored = chat.getAccessKeyHash();
        if (stored == null || presentedKey == null || presentedKey.isBlank()) {
            return false;
        }
        // Compared in constant time, so the time taken does not tell how much of a guess was right.
        return MessageDigest.isEqual(stored.getBytes(StandardCharsets.UTF_8), hash(presentedKey).getBytes(StandardCharsets.UTF_8));
    }

    /** The key this browser holds for this chat (cookies of other chats are ignored), or null. */
    public String keyFrom(Cookie[] cookies, String chatNumber) {
        if (cookies == null) {
            return null;
        }
        String name = COOKIE_PREFIX + chatNumber;
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /** The same, for a WebSocket: it only has the raw Cookie header of the handshake. */
    public String keyFromHeader(List<String> cookieHeaders, String chatNumber) {
        if (cookieHeaders == null) {
            return null;
        }
        String name = COOKIE_PREFIX + chatNumber;
        for (String header : cookieHeaders) {
            for (String pair : header.split(";")) {
                String[] parts = pair.trim().split("=", 2);
                if (parts.length == 2 && name.equals(parts[0])) {
                    return parts[1];
                }
            }
        }
        return null;
    }

    /** The cookie that carries the key: not readable by scripts, sent only to this site, gone after 24 hours. */
    public Cookie cookieFor(String chatNumber, String key, boolean secure) {
        Cookie cookie = new Cookie(COOKIE_PREFIX + chatNumber, key);
        cookie.setHttpOnly(true);
        cookie.setSecure(secure);
        cookie.setPath("/");
        cookie.setMaxAge((int) COOKIE_LIFE.toSeconds());
        cookie.setAttribute("SameSite", "Lax");
        return cookie;
    }
}
