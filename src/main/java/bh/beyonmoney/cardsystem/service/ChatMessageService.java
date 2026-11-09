package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.ChatMessageRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.ChatMessage;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.MessageSender;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ChatMessageService {

    private static final int MAX_LENGTH = 1000;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final ChatMessageRepository messageRepository;
    private final ChatSessionRepository chatRepository;
    private final StaffAccountRepository staffRepository;

    public ChatMessageService(ChatMessageRepository messageRepository,
                              ChatSessionRepository chatRepository,
                              StaffAccountRepository staffRepository) {
        this.messageRepository = messageRepository;
        this.chatRepository = chatRepository;
        this.staffRepository = staffRepository;
    }

    @Transactional
    public Optional<MessageView> post(String chatNumber, MessageSender sender, String agentEmail, String text) {
        String body = text == null ? "" : text.trim();
        if (body.isEmpty() || body.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null) {
            return Optional.empty();
        }

        UUID agentId = null;
        String author;
        if (sender == MessageSender.AGENT) {
            StaffAccount agent = staffRepository.findByEmail(agentEmail).orElse(null);
            if (agent == null || chat.getStatus() != ChatStatus.ACTIVE
                    || !agent.getId().equals(chat.getAgentId())) {
                return Optional.empty();
            }
            agentId = agent.getId();
            author = agent.getFullName();
        } else if (sender == MessageSender.CUSTOMER) {
            if (chat.getStatus() == ChatStatus.ENDED) {
                return Optional.empty();
            }
            author = chat.getTypedName();
        } else {
            author = "Support";
        }

        ChatMessage saved = messageRepository.save(new ChatMessage(chat.getId(), sender, agentId, body));
        return Optional.of(new MessageView(sender.name(), author, saved.getBody(), saved.getSentAt().format(TIME)));
    }

    @Transactional(readOnly = true)
    public List<MessageView> history(String chatNumber) {
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null) {
            return List.of();
        }
        List<ChatMessage> messages = messageRepository.findByChatIdOrderBySentAtAscIdAsc(chat.getId());

        Set<UUID> agentIds = messages.stream()
                .map(ChatMessage::getAgentId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<UUID, String> names = new HashMap<>();
        staffRepository.findAllById(agentIds).forEach(s -> names.put(s.getId(), s.getFullName()));

        return messages.stream()
                .map(m -> new MessageView(
                        m.getSender().name(),
                        switch (m.getSender()) {
                            case AGENT -> names.getOrDefault(m.getAgentId(), "Agent");
                            case CUSTOMER -> chat.getTypedName();
                            case SYSTEM -> "Support";
                        },
                        m.getBody(),
                        m.getSentAt().format(TIME)))
                .toList();
    }

    @Transactional(readOnly = true)
    public String status(String chatNumber) {
        return chatRepository.findByChatNumber(chatNumber)
                .map(chat -> chat.getStatus().name())
                .orElse(ChatStatus.ENDED.name());
    }
}
