package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.chat.ChatHub;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Every 5 minutes, closes the chats that waited more than an hour without an agent and whose customer has left the
 * page. A customer who is still waiting is never closed.
 */
@Component
public class ChatExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(ChatExpiryScheduler.class);

    private final ChatService chats;
    private final ChatHub hub;

    public ChatExpiryScheduler(ChatService chats, ChatHub hub) {
        this.chats = chats;
        this.hub = hub;
    }

    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void run() {
        try {
            // A chat whose customer still has the page open is never closed.
            List<String> closed = chats.expireWaiting(LocalDateTime.now(), hub::hasOpenConnection);
            closed.forEach(number -> hub.broadcastState(number, "ENDED"));
            if (!closed.isEmpty()) {
                log.info("Waiting chats closed after the waiting limit: {}", closed.size());
            }
        } catch (RuntimeException e) {
            log.warn("The check for old waiting chats failed: {}", e.getMessage());
        }
    }
}
