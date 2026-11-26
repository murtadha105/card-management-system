package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.ActorRole;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.Customer;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Service
public class ChatService {

    private final ChatSessionRepository chatRepository;
    private final CustomerRepository customerRepository;
    private final AuditService auditService;
    private final StaffAccountRepository staffRepository;
    private final ChatAccess chatAccess;

    public ChatService(ChatSessionRepository chatRepository,
                       CustomerRepository customerRepository,
                       AuditService auditService,
                       StaffAccountRepository staffRepository,
                       ChatAccess chatAccess) {
        this.chatAccess = chatAccess;
        this.chatRepository = chatRepository;
        this.customerRepository = customerRepository;
        this.auditService = auditService;
        this.staffRepository = staffRepository;
    }

    @Transactional
    public StartedChat start(String name, String cpr, String phone, String topic) {
        String cleanName = name == null ? "" : name.trim();
        if (cleanName.length() < 2 || cleanName.length() > 100) {
            throw new IllegalArgumentException("Please enter your full name");
        }

        //TO CONFIRM THE DATA IS SUITABLE WITH THE NORMALIZE METHOD
        String cleanCpr = CustomerService.normalize(SearchType.CPR, cpr);

        String cleanPhone = CustomerService.normalize(SearchType.MOBILE, phone);

        String cleanTopic = (topic == null || topic.isBlank()) ? null : topic.trim();

        if (cleanTopic != null && cleanTopic.length() > 60) {
            cleanTopic = cleanTopic.substring(0, 60);
        }

        // The chat is linked to the record by the CPR alone: a customer who changed the mobile number must still
        // be served. The registered mobile number is then a required question of the verification (the agent asks it).
        UUID customerId = customerRepository.findByCpr(cleanCpr)
                .map(Customer::getId)
                .orElse(null);

        // The secret key goes to the customer's browser once; the database keeps only its fingerprint.
        // chat Access comes from chatService file
        String accessKey = chatAccess.newKey();
        ChatSession newChat = new ChatSession(customerId, cleanName, cleanCpr, cleanPhone, cleanTopic);
        newChat.setAccessKeyHash(chatAccess.hash(accessKey));
        ChatSession chat = chatRepository.saveAndFlush(newChat);

        auditService.log(null, ActorRole.SYSTEM, AuditAction.CHAT_STARTED,
                "Chat " + chat.getChatNumber() + " started, record "
                        + (chat.isRecordFound() ? "found" : "not found"),
                AuditContext.of(chat.getCustomerId(), null, null, chat.getId()));
        return new StartedChat(chat.getChatNumber(), accessKey);
    }

    @Transactional(readOnly = true)
    public Optional<ChatSession> find(String chatNumber) {
        return chatRepository.findByChatNumber(chatNumber);
    }

    @Transactional(readOnly = true)
    public List<EndedChatRow> endedFor(String agentEmail) {
        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        return chatRepository.findTop50ByStatusAndAgentIdOrderByEndedAtDesc(ChatStatus.ENDED, agent.getId()).stream()
                .map(chat -> new EndedChatRow(
                        chat.getChatNumber(),
                        chat.getTypedName(),
                        chat.getTopic(),
                        chat.isRecordFound(),
                        chat.getAcceptedAt() == null ? "Rejected" : "Completed",
                        chat.getEndedAt() == null ? "" : chat.getEndedAt().format(format)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ActiveChatRow> activeFor(String agentEmail) {
        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        LocalDateTime now = LocalDateTime.now();
        return chatRepository.findByStatusAndAgentIdOrderByAcceptedAtAsc(ChatStatus.ACTIVE, agent.getId()).stream()
                .map(chat -> new ActiveChatRow(
                        chat.getChatNumber(),
                        chat.getTypedName(),
                        chat.getTopic(),
                        chat.isRecordFound(),
                        chat.getAcceptedAt() == null ? 0 : Duration.between(chat.getAcceptedAt(), now).toMinutes()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ChatQueueRow> waiting() {
        LocalDateTime now = LocalDateTime.now();
                return chatRepository.findByStatusOrderByStartedAtAsc(ChatStatus.WAITING).stream()
                .map(chat -> new ChatQueueRow(
                        chat.getChatNumber(),
                        chat.getTypedName(),
                        maskCpr(chat.getTypedCpr()),
                        "+973 " + chat.getTypedPhone(),   // staff need it to call back; the CPR stays masked
                        chat.isRecordFound(),
                        chat.getTopic(),
                        Duration.between(chat.getStartedAt(), now).toMinutes()))
                .toList();
    }

    @Transactional
    public boolean accept(String chatNumber, String agentEmail) {
        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null) {
            return false;
        }
        int updated = chatRepository.accept(chat.getId(), agent.getId(),
                ChatStatus.WAITING, ChatStatus.ACTIVE, LocalDateTime.now());
        if (updated == 0) {
            return false;
        }
        auditService.logAs(agent, AuditAction.CHAT_ACCEPTED, "Accepted chat " + chatNumber,
                AuditContext.of(chat.getCustomerId(), null, null, chat.getId()));
        return true;
    }

    @Transactional
    public boolean reject(String chatNumber, String agentEmail) {
        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        // Every waiting chat is treated the same: a record found or not does not change who may be rejected.
        if (chat == null) {
            return false;
        }
        int updated = chatRepository.reject(chat.getId(), agent.getId(),
                ChatStatus.WAITING, ChatStatus.ENDED, LocalDateTime.now());
        if (updated == 0) {
            return false;
        }
        auditService.logAs(agent, AuditAction.CHAT_REJECTED, "Rejected chat " + chatNumber + (chat.isRecordFound() ? " (record found)" : " (no record)"),
                AuditContext.of(chat.getCustomerId(), null, null, chat.getId()));
        return true;

    }

    /** Whether a customer record was found for the chat (it decides which message the customer reads). */
    @Transactional(readOnly = true)
    public boolean hasRecord(String chatNumber) {
        return chatRepository.findByChatNumber(chatNumber).map(ChatSession::isRecordFound).orElse(false);
    }

    /** What the customer reads when the agent rejects the chat. */
    public static String rejectionMessage(boolean recordFound) {
        return recordFound
                ? "We are not able to continue this chat now. Please try again later or contact Beyon Money customer service."
                : "We could not find a customer record for these details. Please contact the bank or visit a branch.";
    }

    @Transactional(readOnly = true)
    public Optional<ChatWorkspace> workspace(String chatNumber, String agentEmail) {
        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        return chatRepository.findByChatNumber(chatNumber)
                .filter(chat -> agent.getId().equals(chat.getAgentId()))
                .map(chat -> new ChatWorkspace(
                        chat.getChatNumber(),
                        chat.getTypedName(),
                        maskCpr(chat.getTypedCpr()),
                        // The agent who accepted the chat handles it and may need to call the customer, so the number
                        // is shown in full here; in the waiting queue it stays masked.
                        "+973 " + chat.getTypedPhone(),
                        chat.getTopic(),
                        chat.isRecordFound(),
                        chat.getStatus().name(),
                        chat.isRecordFound()
                                ? customerRepository.findById(chat.getCustomerId())
                                        .map(Customer::getCustomerRef).orElse(null)
                                : null,
                        chat.getStartedAt() == null ? "" : chat.getStartedAt().format(format),
                        chat.getAcceptedAt() == null ? "" : chat.getAcceptedAt().format(format)));
    }

    /** A chat that waits longer than this without an agent is closed by the system. */
    public static final int WAITING_LIMIT_MINUTES = 60;

    /**
     * Closes the chats that waited longer than the limit and whose customer has left (the chat page is closed), so
     * the agents' queue shows only customers who are still there. A customer who is still waiting on the page is
     * never closed: the chat stays in the queue, marked as waiting too long, until an agent takes it. The update is
     * conditional, so a chat that an agent accepts at the same moment is left alone.
     */
    @Transactional
    public List<String> expireWaiting(LocalDateTime now, java.util.function.Predicate<String> customerStillThere) {
        List<String> closed = new java.util.ArrayList<>();
        for (ChatSession chat : chatRepository.findByStatusAndStartedAtBefore(
                ChatStatus.WAITING, now.minusMinutes(WAITING_LIMIT_MINUTES))) {
            if (customerStillThere.test(chat.getChatNumber())) {
                continue;   // the customer is still waiting on the page: never close it
            }
            if (chatRepository.cancel(chat.getId(), ChatStatus.WAITING, ChatStatus.ENDED, now) == 0) {
                continue;
            }
            auditService.log(null, ActorRole.SYSTEM, AuditAction.CHAT_ENDED,
                    "Chat " + chat.getChatNumber() + " closed automatically: the customer left after waiting more than "
                            + WAITING_LIMIT_MINUTES + " minutes without an agent",
                    AuditContext.of(chat.getCustomerId(), null, null, chat.getId()));
            closed.add(chat.getChatNumber());
        }
        return closed;
    }

    /** The customer gives up while still waiting. If an agent accepted first, the update finds nothing to change. */
    @Transactional
    public boolean cancelWaiting(ChatSession chat) {
        if (chatRepository.cancel(chat.getId(), ChatStatus.WAITING, ChatStatus.ENDED, LocalDateTime.now()) == 0) {
            return false;
        }
        auditService.log(null, ActorRole.SYSTEM, AuditAction.CHAT_ENDED,
                "Chat " + chat.getChatNumber() + " cancelled by the customer while waiting",
                AuditContext.of(chat.getCustomerId(), null, null, chat.getId()));
        return true;
    }

    @Transactional
    public boolean end(String chatNumber, String agentEmail, String reason) {
        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null) {
            return false;
        }
        int updated = chatRepository.end(chat.getId(), agent.getId(),
                ChatStatus.ACTIVE, ChatStatus.ENDED, LocalDateTime.now());
        if (updated == 0) {
            return false;
        }
        auditService.logAs(agent, AuditAction.CHAT_ENDED, "Ended chat " + chatNumber + " (" + reason + ")",
                AuditContext.of(chat.getCustomerId(), null, null, chat.getId()));
        return true;
    }

    private static String maskCpr(String cpr) {
        return "•••••" + cpr.substring(5);
    }

}
