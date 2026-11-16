package bh.beyonmoney.cardsystem.chat;

import bh.beyonmoney.cardsystem.service.MessageView;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps the open WebSocket connections of every chat and sends messages to everyone in that chat.
 */
@Component
public class ChatHub {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Map<String, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();

    public void join(String chatNumber, WebSocketSession session) {
        rooms.computeIfAbsent(chatNumber, key -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void leave(String chatNumber, WebSocketSession session) {
        Set<WebSocketSession> room = rooms.get(chatNumber);
        if (room != null) {
            room.remove(session);
        }
    }

    /** True while someone still has this chat open in the browser (for a waiting chat: the customer). */
    public boolean hasOpenConnection(String chatNumber) {
        Set<WebSocketSession> room = rooms.get(chatNumber);
        return room != null && room.stream().anyMatch(WebSocketSession::isOpen);
    }

    public void sendHistory(WebSocketSession session, List<MessageView> messages, String status) {
        send(session, Map.of("type", "history", "messages", messages, "status", status));
    }

    public void broadcastMessage(String chatNumber, MessageView message) {
        broadcast(chatNumber, Map.of("type", "message", "message", message));
    }

    public void broadcastState(String chatNumber, String status) {
        broadcast(chatNumber, Map.of("type", "state", "status", status));
    }

    private void broadcast(String chatNumber, Object payload) {
        Set<WebSocketSession> room = rooms.get(chatNumber);
        if (room == null) {
            return;
        }

        //
        for (WebSocketSession session : room) {
            send(session, payload);
        }
    }

    private void send(WebSocketSession session, Object payload) {
        if (!session.isOpen()) {
            return;
        }
        String json = JSON.writeValueAsString(payload);
        synchronized (session) {
            try {
                session.sendMessage(new TextMessage(json));
            } catch (IOException e) {
                // the browser went away; it will be removed when the connection closes
            }
        }
    }
}
