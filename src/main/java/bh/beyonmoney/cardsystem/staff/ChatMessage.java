package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

@Entity
@Immutable
@Table(name = "chat_message")
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chat_id", nullable = false)
    private UUID chatId;

    @Enumerated(EnumType.STRING)
    @Column(name = "sender", nullable = false)
    private MessageSender sender;

    @Column(name = "agent_id")
    private UUID agentId;

    @Column(name = "body", nullable = false, length = 1000)
    private String body;

    @Column(name = "sent_at", nullable = false)
    private LocalDateTime sentAt;

    protected ChatMessage() { }

    public ChatMessage(UUID chatId, MessageSender sender, UUID agentId, String body) {
        this.chatId = chatId;
        this.sender = sender;
        this.agentId = agentId;
        this.body = body;
        this.sentAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public UUID getChatId() { return chatId; }
    public MessageSender getSender() { return sender; }
    public UUID getAgentId() { return agentId; }
    public String getBody() { return body; }
    public LocalDateTime getSentAt() { return sentAt; }
}
