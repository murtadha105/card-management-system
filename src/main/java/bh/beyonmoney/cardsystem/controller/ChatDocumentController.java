package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.chat.ChatHub;
import bh.beyonmoney.cardsystem.service.AttemptLimiter;
import bh.beyonmoney.cardsystem.service.ChatAccess;
import bh.beyonmoney.cardsystem.service.ChatDocumentService;
import bh.beyonmoney.cardsystem.service.ChatMessageService;
import bh.beyonmoney.cardsystem.service.ChatService;
import bh.beyonmoney.cardsystem.service.RequestService;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.MessageSender;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * Customer photos in a chat. Three doors, each with its own rule:
 * the customer sends a photo (only from the browser that holds the chat key), the agent who holds the chat opens it,
 * and the Cards team or the Fraud team opens a photo that is attached to a request of theirs.
 * A photo is never a static file: it is decrypted here, for these people only, and every opening is audited.
 */
@Controller
public class ChatDocumentController {

    /** Photos one address may send in 15 minutes. */
    public static final int UPLOAD_LIMIT = 15;

    private final ChatService chatService;
    private final ChatAccess chatAccess;
    private final AttemptLimiter limiter;
    private final ChatDocumentService documents;
    private final ChatMessageService messages;
    private final ChatHub hub;
    private final RequestService requestService;

    public ChatDocumentController(ChatService chatService,
                                  ChatAccess chatAccess,
                                  AttemptLimiter limiter,
                                  ChatDocumentService documents,
                                  ChatMessageService messages,
                                  ChatHub hub,
                                  RequestService requestService) {
        this.chatService = chatService;
        this.chatAccess = chatAccess;
        this.limiter = limiter;
        this.documents = documents;
        this.messages = messages;
        this.hub = hub;
        this.requestService = requestService;
    }

    // ------------------------------------------------------------------ the customer

    @PostMapping("/chat/{chatNumber}/documents")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> send(@PathVariable String chatNumber,
                                                    @RequestParam("file") MultipartFile file,
                                                    HttpServletRequest request) {
        String address = request.getRemoteAddr();
        String lookupKey = "lookup:" + address;
        String uploadKey = "upload:" + address;
        if (limiter.isBlocked(lookupKey, ChatController.LOOKUP_LIMIT) || limiter.isBlocked(uploadKey, UPLOAD_LIMIT)) {
            return answer(HttpStatus.TOO_MANY_REQUESTS, ChatController.TOO_MANY_TRIES);
        }
        ChatSession chat = chatService.find(chatNumber).orElse(null);
        if (chat == null || !chatAccess.allows(chat, chatAccess.keyFrom(request.getCookies(), chatNumber))) {
            limiter.recordFailure(lookupKey);
            return answer(HttpStatus.FORBIDDEN, ChatController.NOT_YOURS);
        }
        limiter.recordFailure(uploadKey);
        ChatDocumentService.DocumentView sent;
        try {
            sent = documents.upload(chat, file.getBytes());
        } catch (IllegalArgumentException e) {
            return answer(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (IOException e) {
            return answer(HttpStatus.BAD_REQUEST, "The photo could not be read. Try again");
        }
        // The photo appears in the chat like a message of the customer. The text of the message is only a marker
        // ([photo:id]); both chat pages show it as a picture, loaded through the doors below.
        messages.post(chatNumber, MessageSender.CUSTOMER, null, "[photo:" + sent.id() + "]")
                .ifPresent(view -> hub.broadcastMessage(chatNumber, view));
        return ResponseEntity.ok(Map.of("ok", true, "message", "Photo sent."));
    }

    private static ResponseEntity<Map<String, Object>> answer(HttpStatus status, String error) {
        return ResponseEntity.status(status).body(Map.of("ok", false, "error", error));
    }

    /** The customer sees the photos of the chat they hold the key of (their own photos). */
    @GetMapping("/chat/{chatNumber}/documents/{id}")
    public ResponseEntity<byte[]> customerOpen(@PathVariable String chatNumber, @PathVariable UUID id,
                                               HttpServletRequest request) {
        String lookupKey = "lookup:" + request.getRemoteAddr();
        ChatSession chat = chatService.find(chatNumber).orElse(null);
        // The key is checked first, so the owner of the chat is never locked out by wrong tries from the same address.
        if (chat == null || !chatAccess.allows(chat, chatAccess.keyFrom(request.getCookies(), chatNumber))) {
            if (limiter.isBlocked(lookupKey, ChatController.LOOKUP_LIMIT)) {
                return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
            }
            limiter.recordFailure(lookupKey);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return documents.openForCustomer(chat, id)
                .map(ChatDocumentController::image)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // ------------------------------------------------------------------ the agent

    @GetMapping("/agent/chats/{chatNumber}/documents/{id}")
    public ResponseEntity<byte[]> agentOpen(@PathVariable String chatNumber, @PathVariable UUID id,
                                            Authentication authentication) {
        return documents.openForAgent(chatNumber, authentication.getName(), id)
                .map(ChatDocumentController::image)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // ------------------------------------------------------------------ the Cards team and the Fraud team

    @GetMapping({"/cards/requests/{requestNo}/documents/{id}", "/fraud/requests/{requestNo}/documents/{id}"})
    public ResponseEntity<byte[]> teamOpen(@PathVariable String requestNo, @PathVariable UUID id,
                                           Authentication authentication) {
        RequestTeam team = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_FRAUD_MANAGER".equals(a.getAuthority()))
                ? RequestTeam.FRAUD_MANAGER : RequestTeam.CARDS_TEAM;
        CardRequest request = requestService.findForTeam(requestNo, team).orElse(null);
        if (request == null) {
            return ResponseEntity.notFound().build();
        }
        return documents.openForTeam(request.getId(), request.getCustomerId(), request.getChatId(),
                        authentication.getName(), id)
                .map(ChatDocumentController::image)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** The picture, with headers that keep it from being stored, shown as anything else, or kept by a proxy. */
    private static ResponseEntity<byte[]> image(ChatDocumentService.OpenedDocument opened) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(opened.mimeType()))
                .header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", "inline; filename=\"photo\"")
                .body(opened.bytes());
    }
}
