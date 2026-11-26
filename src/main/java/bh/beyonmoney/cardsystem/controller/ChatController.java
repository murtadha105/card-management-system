package bh.beyonmoney.cardsystem.controller;

import java.util.UUID;

import bh.beyonmoney.cardsystem.service.AttemptLimiter;
import bh.beyonmoney.cardsystem.service.ChatAccess;
import bh.beyonmoney.cardsystem.service.ChatRatingService;
import bh.beyonmoney.cardsystem.service.ChatService;
import bh.beyonmoney.cardsystem.service.RequestStatusService;
import bh.beyonmoney.cardsystem.service.RequestStatusSession;
import bh.beyonmoney.cardsystem.service.StartedChat;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The customer's side of a chat. The page is public (no sign-in), so two things protect it: a chat opens only
 * for the browser that started it (it holds the secret key), and wrong tries and chat starts are limited.
 */
@Controller
public class ChatController {

    /** Wrong chat numbers or keys one address may try in 15 minutes. */
    public static final int LOOKUP_LIMIT = 20;
    /** Chats one device (one browser) may start in 15 minutes. */
    public static final int START_LIMIT = 5;
    /**
     * Chats one network address may start in 15 minutes, whoever the device is. It is high on purpose: a home or an
     * office shares one address, so it only stops someone who clears the device cookie again and again.
     */
    public static final int START_LIMIT_PER_ADDRESS = 50;
    private static final String DEVICE_COOKIE = "cms_device";

    public static final String NOT_YOURS = "This chat belongs to another browser. Please start a new chat.";
    public static final String TOO_MANY_TRIES = "Too many tries. Please wait 15 minutes and try again.";
    public static final String TOO_MANY_CHATS = "Too many chats were started from this device. Please wait 15 minutes and try again.";

    private final ChatService chatService;
    private final ChatRatingService chatRatingService;
    private final RequestStatusService requestStatusService;
    private final RequestStatusSession requestStatusSession;
    private final ChatAccess chatAccess;
    private final AttemptLimiter limiter;

    public ChatController(ChatService chatService,
                          ChatRatingService chatRatingService,
                          RequestStatusService requestStatusService,
                          RequestStatusSession requestStatusSession,
                          ChatAccess chatAccess,
                          AttemptLimiter limiter) {
        this.chatService = chatService;
        this.chatRatingService = chatRatingService;
        this.requestStatusService = requestStatusService;
        this.requestStatusSession = requestStatusSession;
        this.chatAccess = chatAccess;
        this.limiter = limiter;
    }

    /**
     * The first page of the customer: start a chat (details first), or check a request already made.
     * The second tab shows the requests only after the customer was checked in this visit.
     */
    @GetMapping("/chat/start")
    public String startPage(@RequestParam(required = false) String tab, HttpSession session, Model model) {
        UUID customerId = requestStatusSession.customerId(session);
        model.addAttribute("statusRequests", customerId == null ? null : requestStatusService.requestsOf(customerId));
        model.addAttribute("startTab", "status".equals(tab) ? "status" : "start");
        return "chat-start";
    }

    @PostMapping("/chat/start")
    public String start(@RequestParam String name,
                        @RequestParam String cpr,
                        @RequestParam String phone,
                        @RequestParam(required = false) String topic,
                        HttpServletRequest request,
                        HttpServletResponse response,
                        RedirectAttributes redirect) {
        // The count belongs to the device (a random id kept in a cookie), so customers who share one Wi-Fi do not
        // use each other's chats. The address has its own, much higher count as a safety net.
        String deviceId = deviceId(request, response);
        String deviceKey = "start:device:" + deviceId;
        String addressKey = "start:address:" + request.getRemoteAddr();
        if (limiter.isBlocked(deviceKey, START_LIMIT) || limiter.isBlocked(addressKey, START_LIMIT_PER_ADDRESS)) {
            redirect.addFlashAttribute("error", TOO_MANY_CHATS);
            return "redirect:/chat/start";
        }
        try {
            StartedChat started = chatService.start(name, cpr, phone, topic);
            limiter.recordFailure(deviceKey);
            limiter.recordFailure(addressKey);
            // The browser that started the chat receives its key; nobody else ever does.

            response.addCookie(chatAccess.cookieFor(started.chatNumber(), started.accessKey(), request.isSecure()));
            return "redirect:/chat/" + started.chatNumber();
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/chat/start";
        }
    }

    @GetMapping("/chat/{chatNumber}")
    public String chat(@PathVariable String chatNumber,
                       HttpServletRequest request,
                       RedirectAttributes redirect,
                       Model model) {
        ChatSession chat = ownChat(chatNumber, request, redirect);
        if (chat == null) {
            return "redirect:/chat/start";
        }
        model.addAttribute("chat", chat);
        model.addAttribute("canRate", chatRatingService.canRate(chat));
        return "chat";
    }

    /** The customer stops waiting for an agent. A chat that was already accepted is left as it is. */
    @PostMapping("/chat/{chatNumber}/cancel")
    public String cancel(@PathVariable String chatNumber, HttpServletRequest request, RedirectAttributes redirect) {
        ChatSession chat = ownChat(chatNumber, request, redirect);
        if (chat == null) {
            return "redirect:/chat/start";
        }
        chatService.cancelWaiting(chat);
        return "redirect:/chat/" + chatNumber;
    }

    /** The optional rating after the chat ended. Skipping it simply means never posting this form. */
    @PostMapping("/chat/{chatNumber}/rating")
    public String rate(@PathVariable String chatNumber,
                       @RequestParam(required = false) String solved,
                       @RequestParam(required = false) String comment,
                       @RequestParam(required = false, defaultValue = "false") boolean contactOk,
                       HttpServletRequest request,
                       RedirectAttributes redirect) {
        if (ownChat(chatNumber, request, redirect) == null) {
            return "redirect:/chat/start";
        }
        try {
            if (!"yes".equals(solved) && !"no".equals(solved)) {
                throw new IllegalArgumentException("Choose thumbs up or thumbs down");
            }
            chatRatingService.rate(chatNumber, "yes".equals(solved), comment, contactOk);
            redirect.addFlashAttribute("thanks", "Thank you for your feedback.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("ratingError", e.getMessage());
        }
        return "redirect:/chat/" + chatNumber;
    }

    /**
     * The chat, if this browser holds its key. A chat that does not exist and a chat that belongs to another
     * browser get the very same answer, so the page cannot be used to find out which numbers are real. Every
     * refusal counts against the address, and an address with too many refusals has to wait.
     */
    private ChatSession ownChat(String chatNumber, HttpServletRequest request, RedirectAttributes redirect) {
        String lookupKey = "lookup:" + request.getRemoteAddr();
        ChatSession chat = chatService.find(chatNumber).orElse(null);
        // The owner of a chat holds its key, so the key is checked first: an address that has already made many wrong
        // tries must not lock out a customer whose own chat has just started. The wait only applies to wrong tries.
        if (chat != null && chatAccess.allows(chat, chatAccess.keyFrom(request.getCookies(), chatNumber))) {
            return chat;
        }
        if (limiter.isBlocked(lookupKey, LOOKUP_LIMIT)) {
            redirect.addFlashAttribute("error", TOO_MANY_TRIES);
            return null;
        }
        limiter.recordFailure(lookupKey);
        redirect.addFlashAttribute("error", NOT_YOURS);
        return null;
    }

    /** The id of this browser: read from its cookie, or made (random, no personal data) and sent for next time. */
    private String deviceId(HttpServletRequest request, HttpServletResponse response) {
        if (request.getCookies() != null) {
            for (jakarta.servlet.http.Cookie c : request.getCookies()) {
                if (DEVICE_COOKIE.equals(c.getName()) && c.getValue() != null && c.getValue().matches("[0-9a-f-]{36}")) {
                    return c.getValue();
                }
            }
        }
        String id = UUID.randomUUID().toString();
        jakarta.servlet.http.Cookie cookie = new jakarta.servlet.http.Cookie(DEVICE_COOKIE, id);
        cookie.setHttpOnly(true);
        cookie.setSecure(request.isSecure());
        cookie.setPath("/");
        cookie.setMaxAge(60 * 60 * 24 * 30);
        cookie.setAttribute("SameSite", "Lax");
        response.addCookie(cookie);
        return id;
    }
}
