package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.ChatRatingRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.ChatRating;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.Role;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The Operations Manager's view of the support agents: how many chats each one finished, the requests made in
 * them and the customer rating, and the finished chats themselves, read-only. Opening a chat is written to the
 * audit log, and a card number typed inside a message is masked.
 */
@Service
public class AgentActivityService {

    /** The most chats listed for one agent, newest first. */
    public static final int CHAT_LIMIT = 50;

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
    /** 13 to 19 digits, which may be written in groups with spaces or dashes: a card number. */
    private static final Pattern CARD_NUMBER = Pattern.compile("(?<!\\d)(?:\\d[ -]?){12,18}\\d(?!\\d)");

    private final ChatSessionRepository chats;
    private final ChatRatingRepository ratings;
    private final CardRequestRepository requests;
    private final StaffAccountRepository staff;
    private final RatingsService ratingsService;
    private final ChatMessageService messages;
    private final AuditService auditService;

    public AgentActivityService(ChatSessionRepository chats,
                                ChatRatingRepository ratings,
                                CardRequestRepository requests,
                                StaffAccountRepository staff,
                                RatingsService ratingsService,
                                ChatMessageService messages,
                                AuditService auditService) {
        this.chats = chats;
        this.ratings = ratings;
        this.requests = requests;
        this.staff = staff;
        this.ratingsService = ratingsService;
        this.messages = messages;
        this.auditService = auditService;
    }

    /** One support agent in the list on the left. */
    public record AgentRow(UUID id, String name, int chats, int requests, String rating) { }

    /** One finished chat in the list on the right. */
    public record ChatRow(String chatNumber, String customer, String topic, String requestNos, String rating, String comment, String endedAt) { }

    public record Overview(List<AgentRow> agents, UUID selectedId, String selectedName, List<ChatRow> chats, String rangeLabel) { }

    /** A finished chat opened for reading. */
    public record Transcript(String chatNumber, String customer, String phone, String maskedCpr, String agent, String topic, String requestNos,
                             String rating, String comment, String startedAt, String endedAt, List<MessageView> messages) { }

    // ------------------------------------------------------------------ the list page

    @Transactional(readOnly = true)
    public Overview overview(LocalDate from, LocalDate to, UUID selectedId) {
        List<ChatSession> finished = chats.findByStatusAndEndedAtGreaterThanEqualAndEndedAtLessThan(
                        ChatStatus.ENDED, from.atStartOfDay(), to.plusDays(1).atStartOfDay()).stream()
                .filter(c -> c.getAgentId() != null && c.getAcceptedAt() != null)
                .toList();
        Set<UUID> chatIds = finished.stream().map(ChatSession::getId).collect(Collectors.toSet());

        Map<UUID, Boolean> solvedByChat = solvedByChat(chatIds);
        Map<UUID, List<CardRequest>> requestsByChat = requestsByChat(chatIds);

        List<AgentRow> agents = new ArrayList<>();
        for (StaffAccount agent : supportAgents()) {
            List<ChatSession> mine = finished.stream().filter(c -> agent.getId().equals(c.getAgentId())).toList();
            int requestCount = mine.stream().mapToInt(c -> requestsByChat.getOrDefault(c.getId(), List.of()).size()).sum();
            agents.add(new AgentRow(agent.getId(), agent.getFullName(), mine.size(), requestCount, rateText(mine, solvedByChat)));
        }
        agents.sort(Comparator.comparingInt(AgentRow::chats).reversed()
                .thenComparing(AgentRow::name, String.CASE_INSENSITIVE_ORDER));

        AgentRow selected = agents.stream().filter(a -> a.id().equals(selectedId)).findFirst()
                .orElse(agents.isEmpty() ? null : agents.get(0));
        List<ChatRow> rows = List.of();
        if (selected != null) {
            List<ChatSession> mine = finished.stream()
                    .filter(c -> selected.id().equals(c.getAgentId()))
                    .sorted(Comparator.comparing(ChatSession::getEndedAt).reversed())
                    .limit(CHAT_LIMIT)
                    .toList();
            Map<UUID, String> topics = ratingsService.serviceByChat(mine.stream().map(ChatSession::getId).collect(Collectors.toSet()));
            Map<UUID, String> commentsByChat = commentsByChat(mine.stream().map(ChatSession::getId).collect(Collectors.toSet()));
            rows = mine.stream().map(c -> new ChatRow(
                    c.getChatNumber(),
                    c.getTypedName(),
                    topics.get(c.getId()),
                    requestNumbers(requestsByChat.get(c.getId())),
                    resultText(solvedByChat.get(c.getId())),
                    commentsByChat.getOrDefault(c.getId(), ""),
                    c.getEndedAt().format(WHEN))).toList();
        }
        String range = from.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) + " to "
                + to.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH));
        return new Overview(agents, selected == null ? null : selected.id(), selected == null ? null : selected.name(), rows, range);
    }

    // ------------------------------------------------------------------ one finished chat

    /**
     * A finished chat for reading. A chat still going, a chat nobody accepted and a number that does not exist
     * all give nothing. Every chat that is opened is written to the audit log.
     */
    @Transactional
    public Optional<Transcript> open(String chatNumber) {
        ChatSession chat = chats.findByChatNumber(chatNumber).orElse(null);
        if (chat == null || chat.getStatus() != ChatStatus.ENDED || chat.getAcceptedAt() == null) {
            return Optional.empty();
        }
        auditService.logCurrentUser(AuditAction.CHAT_VIEWED, "Opened chat " + chat.getChatNumber() + " to read it",
                AuditContext.of(chat.getCustomerId(), null, null, chat.getId()));

        Set<UUID> ids = Set.of(chat.getId());
        String agent = chat.getAgentId() == null ? "" : staff.findById(chat.getAgentId()).map(StaffAccount::getFullName).orElse("");
        List<MessageView> text = messages.history(chatNumber).stream()
                .map(m -> new MessageView(m.sender(), m.author(), maskCardNumbers(m.text()), m.time()))
                .toList();
        return Optional.of(new Transcript(
                chat.getChatNumber(),
                chat.getTypedName(),
                // What the customer typed to open the chat (it may differ from the registered number); the CPR stays masked.
                "+973 " + chat.getTypedPhone(),
                "•••••" + chat.getTypedCpr().substring(5),
                agent,
                ratingsService.serviceByChat(ids).get(chat.getId()),
                requestNumbers(requestsByChat(ids).get(chat.getId())),
                resultText(solvedByChat(ids).get(chat.getId())),
                commentsByChat(ids).getOrDefault(chat.getId(), ""),
                chat.getStartedAt() == null ? "" : chat.getStartedAt().format(WHEN),
                chat.getEndedAt() == null ? "" : chat.getEndedAt().format(WHEN),
                text));
    }

    /** Every long run of digits that looks like a card number shows only its last 4 digits. */
    public static String maskCardNumbers(String text) {
        if (text == null) {
            return "";
        }
        return CARD_NUMBER.matcher(text).replaceAll(match -> {
            String digits = match.group().replaceAll("\\D", "");
            return "•••• " + digits.substring(digits.length() - 4);
        });
    }

    // ------------------------------------------------------------------ helpers

    private List<StaffAccount> supportAgents() {
        return staff.findAll().stream().filter(s -> s.getRole() == Role.SUPPORT_AGENT).toList();
    }

    /** For each rated chat: true for a thumbs up (solved), false for a thumbs down. */
    private Map<UUID, Boolean> solvedByChat(Set<UUID> chatIds) {
        if (chatIds.isEmpty()) {
            return Map.of();
        }
        return ratings.findByChatIdIn(chatIds).stream()
                .collect(Collectors.toMap(ChatRating::getChatId, ChatRating::isSolved, (a, b) -> a));
    }

    /** The customer's comment of each rated chat, card numbers masked. Chats without a comment are left out. */
    private Map<UUID, String> commentsByChat(Set<UUID> chatIds) {
        if (chatIds.isEmpty()) {
            return Map.of();
        }
        return ratings.findByChatIdIn(chatIds).stream()
                .filter(r -> r.getComment() != null && !r.getComment().isBlank())
                .collect(Collectors.toMap(ChatRating::getChatId, r -> maskCardNumbers(r.getComment().trim()), (a, b) -> a));
    }

    private Map<UUID, List<CardRequest>> requestsByChat(Set<UUID> chatIds) {
        if (chatIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<CardRequest>> byChat = new HashMap<>();
        requests.findByChatIdIn(chatIds).stream()
                .sorted(Comparator.comparing(CardRequest::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                .forEach(r -> byChat.computeIfAbsent(r.getChatId(), k -> new ArrayList<>()).add(r));
        return byChat;
    }

    private static String requestNumbers(List<CardRequest> list) {
        if (list == null || list.isEmpty()) {
            return "no request";
        }
        return list.stream().map(CardRequest::getRequestNo).collect(Collectors.joining(", "));
    }

    private static String resultText(Boolean solved) {
        return solved == null ? "no answer" : (solved ? "solved" : "not solved");
    }

    /** The share of rated chats of an agent where the customer said the problem was solved. */
    private static String rateText(List<ChatSession> mine, Map<UUID, Boolean> solvedByChat) {
        List<Boolean> given = mine.stream().map(c -> solvedByChat.get(c.getId())).filter(s -> s != null).toList();
        if (given.isEmpty()) {
            return "no ratings";
        }
        long solved = given.stream().filter(Boolean::booleanValue).count();
        return "solved " + Math.round(solved * 100.0 / given.size()) + "%";
    }
}
