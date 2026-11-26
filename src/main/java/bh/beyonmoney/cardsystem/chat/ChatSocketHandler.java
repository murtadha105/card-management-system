package bh.beyonmoney.cardsystem.chat;

import bh.beyonmoney.cardsystem.controller.ChatController;
import bh.beyonmoney.cardsystem.service.AttemptLimiter;
import bh.beyonmoney.cardsystem.service.ChatAccess;
import bh.beyonmoney.cardsystem.service.ChatMessageService;
import bh.beyonmoney.cardsystem.service.ChatService;
import bh.beyonmoney.cardsystem.service.MessageView;
import bh.beyonmoney.cardsystem.staff.MessageSender;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.security.Principal;

/**
 * One WebSocket handler for both sides of a chat.
 * Customers connect to /chat/ws/{chatNumber}, agents to /agent/ws/{chatNumber}.
 */
@Component
public class ChatSocketHandler extends TextWebSocketHandler {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String CHAT = "chat";
    private static final String ROLE = "role";
    private static final String EMAIL = "email";

    private final ChatHub hub;
    private final ChatService chatService;
    private final ChatMessageService messageService;
    private final ChatAccess chatAccess;
    private final AttemptLimiter limiter;

    public ChatSocketHandler(ChatHub hub,
                             ChatService chatService,
                             ChatMessageService messageService,
                             ChatAccess chatAccess,
                             AttemptLimiter limiter) {
        this.hub = hub;
        this.chatService = chatService;
        this.messageService = messageService;
        this.chatAccess = chatAccess;
        this.limiter = limiter;
    }

    /**
     * A customer joins only with the key of that chat (sent in the browser's cookie header), the same rule as the
     * chat page. Wrong tries count on the same limit as the page, so the socket cannot be used to guess either.
     */
    private boolean customerMayJoin(WebSocketSession session, String chatNumber) {
        String lookupKey = "lookup:" + (session.getRemoteAddress() == null
                ? "unknown" : session.getRemoteAddress().getAddress().getHostAddress());
        String key = chatAccess.keyFromHeader(session.getHandshakeHeaders().getOrEmpty(HttpHeaders.COOKIE), chatNumber);
        boolean allowed = chatService.find(chatNumber)
                .map(chat -> chatAccess.allows(chat, key))
                .orElse(false);
        if (allowed) {
            return true;   // the key is checked first, so the owner of the chat is never locked out by wrong tries
        }
        if (limiter.isBlocked(lookupKey, ChatController.LOOKUP_LIMIT)) {
            return false;
        }
        limiter.recordFailure(lookupKey);
        return false;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        String path = session.getUri() == null ? "" : session.getUri().getPath();
        String chatNumber = path.substring(path.lastIndexOf('/') + 1);
        Principal principal = session.getPrincipal();

        MessageSender role;
        if (path.startsWith("/agent/ws/")) {
            boolean owner = principal != null
                    && chatService.workspace(chatNumber, principal.getName()).isPresent();
            if (!owner) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
            role = MessageSender.AGENT;
            session.getAttributes().put(EMAIL, principal.getName());
        } else if (path.startsWith("/chat/ws/") && customerMayJoin(session, chatNumber)) {
            role = MessageSender.CUSTOMER;

        } else {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        //write the chat number
        session.getAttributes().put(CHAT, chatNumber);
        //your role agent or customer
        session.getAttributes().put(ROLE, role);
        hub.join(chatNumber, session);
        hub.sendHistory(session, messageService.history(chatNumber), messageService.status(chatNumber));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String chatNumber = (String) session.getAttributes().get(CHAT);
        MessageSender role = (MessageSender) session.getAttributes().get(ROLE);
        if (chatNumber == null || role == null) {
            return;
        }
        JsonNode node = JSON.readTree(message.getPayload());
        String text = node.path("text").asString("");

        messageService.post(chatNumber, role, (String) session.getAttributes().get(EMAIL), text)
                .ifPresent((MessageView view) -> hub.broadcastMessage(chatNumber, view));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String chatNumber = (String) session.getAttributes().get(CHAT);
        if (chatNumber != null) {
            hub.leave(chatNumber, session);
        }
    }
}
