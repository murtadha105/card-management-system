package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;

@Service
public class RequestService {
    private static final Set<String> FREEZE_REASONS = Set.of("LOST", "STOLEN", "SUSPICIOUS");
    private final CardRequestRepository requestRepository;
    private final ChatSessionRepository chatRepository;
    private final CardRepository cardRepository;
    private final StaffAccountRepository staffRepository;
    private final AuditService auditService;
    private final CustomerRepository customerRepository;
    public RequestService(CardRequestRepository requestRepository,
                          ChatSessionRepository chatRepository,
                          CardRepository cardRepository,
                          StaffAccountRepository staffRepository,
                          AuditService auditService,
                          CustomerRepository customerRepository
                          ) {
        this.requestRepository = requestRepository;
        this.chatRepository = chatRepository;
        this.cardRepository = cardRepository;
        this.staffRepository = staffRepository;
        this.auditService = auditService;
        this.customerRepository=customerRepository;
    }

    @Transactional
    public CardRequest create(String chatNumber, String agentEmail, String cardRef,
                              RequestType type, String reason) {
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.length() < 5 || cleanReason.length() > 500) {
            throw new IllegalArgumentException("Please write the reason (5 to 500 characters)");
        }


        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null || chat.getStatus() != ChatStatus.ACTIVE || !chat.isRecordFound()
                || !agent.getId().equals(chat.getAgentId())) {
            throw new IllegalArgumentException("This chat is not available for requests");
        }

        Card card = cardRepository.findByCardRef(cardRef).orElse(null);
        if (card == null || !card.getCustomerId().equals(chat.getCustomerId())) {
            throw new IllegalArgumentException("Card not found for this customer");
        }

        checkCardState(type, card.getStatus());
        RequestTeam team = routeTo(type, card.getStatus());

        CardRequest saved;
        try {
            saved = requestRepository.saveAndFlush(new CardRequest(
                    type, card.getId(), chat.getCustomerId(), chat.getId(), team, cleanReason, agent.getId()));
        } catch (DataIntegrityViolationException e) {
            throw new IllegalArgumentException("There is already an open request of this type for this card");
        }

        auditService.logAs(agent, AuditAction.REQUEST_CREATED,
                "Request " + saved.getRequestNo() + " (" + type + ") for card " + card.getCardRef()
                        + " sent to " + team + ", chat " + chatNumber);
        return saved;
    }


    @Transactional(readOnly = true)
    public List<RequestView> forCustomer(String chatNumber) {
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null || chat.getCustomerId() == null) {
            return List.of();
        }



        List<CardRequest> requests = requestRepository.findByCustomerIdOrderByCreatedAtDesc(chat.getCustomerId());

        Set<Long> staffIds = new HashSet<>();
        requests.forEach(r -> staffIds.add(r.getCreatedBy()));
        Map<Long, String> names = new HashMap<>();
        staffRepository.findAllById(staffIds).forEach(s -> names.put(s.getId(), s.getFullName()));

        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM HH:mm");

        return requests.stream()
                .map(r -> new RequestView(
                        r.getRequestNo(),
                        r.getRequestType().name(),
                        cardRepository.findById(r.getCardId()).map(c -> "•••• " + c.getLast4()).orElse("•••• ----"),
                        r.getOwnerTeam().name(),
                        r.getStatus().name(),
                        r.getReason(),
                        r.getCreatedAt() == null ? "" : r.getCreatedAt().format(format),
                        names.getOrDefault(r.getCreatedBy(), "Agent"),
                        r.getDecisionReason() == null ? "" : r.getDecisionReason(),
                        r.getChatId().equals(chat.getId())))
                .toList();
    }
    @Transactional(readOnly = true)
    public List<MyRequestRow> mine(String agentEmail, String filter) {
        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM HH:mm");

        return requestRepository.findByCreatedByOrderByCreatedAtDesc(agent.getId()).stream()
                .filter(r -> matches(r.getStatus(), filter))
                .map(r -> new MyRequestRow(
                        r.getRequestNo(),
                        r.getRequestType().name(),
                        customerRepository.findById(r.getCustomerId()).map(Customer::getFullName).orElse("Unknown"),
                        cardRepository.findById(r.getCardId()).map(c -> "•••• " + c.getLast4()).orElse("•••• ----"),
                        r.getOwnerTeam().name(),
                        r.getCreatedAt() == null ? "" : r.getCreatedAt().format(format),
                        r.getStatus().name()))
                .toList();
    }

    private boolean matches(RequestStatus status, String filter) {
        return switch (filter) {
            case "executed" -> status == RequestStatus.EXECUTED;
            case "rejected" -> status == RequestStatus.REJECTED;
            case "all" -> true;
            default -> status == RequestStatus.PENDING
                    || status == RequestStatus.IN_REVIEW
                    || status == RequestStatus.WAITING_FOR_BALANCE;
        };
    }

    @Transactional(readOnly = true)
    public List<TeamRequestRow> forTeam(RequestTeam team, String staffEmail) {
        StaffAccount me = staffRepository.findByEmail(staffEmail).orElseThrow();
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM HH:mm");

        List<CardRequest> open = new ArrayList<>();
        open.addAll(requestRepository.findByOwnerTeamAndStatusOrderByCreatedAtAsc(team, RequestStatus.PENDING));
        open.addAll(requestRepository.findByOwnerTeamAndStatusOrderByCreatedAtAsc(team, RequestStatus.IN_REVIEW));

        Set<Long> creatorIds = new HashSet<>();
        open.forEach(r -> creatorIds.add(r.getCreatedBy()));
        Map<Long, String> creators = new HashMap<>();
        staffRepository.findAllById(creatorIds).forEach(s -> creators.put(s.getId(), s.getFullName()));

        return open.stream()
                .map(r -> {
                    Card card = cardRepository.findById(r.getCardId()).orElse(null);
                    return new TeamRequestRow(
                            r.getRequestNo(),
                            r.getRequestType().name(),
                            customerRepository.findById(r.getCustomerId()).map(Customer::getFullName).orElse("Unknown"),
                            card == null ? "•••• ----" : "•••• " + card.getLast4(),
                            card == null ? "UNKNOWN" : card.getStatus().name(),
                            r.getReason(),
                            creators.getOrDefault(r.getCreatedBy(), "Agent"),
                            r.getCreatedAt() == null ? "" : r.getCreatedAt().format(format),
                            r.getStatus().name(),
                            me.getId().equals(r.getDecidedBy()));
                })
                .toList();
    }
    @Transactional
    public boolean claim(String requestNo, RequestTeam team, String staffEmail) {
        StaffAccount staff = staffRepository.findByEmail(staffEmail).orElseThrow();
        CardRequest request = requestRepository.findByRequestNo(requestNo).orElse(null);
        if (request == null) {
            return false;
        }
        int updated = requestRepository.claim(request.getId(), staff.getId(), team,
                RequestStatus.PENDING, RequestStatus.IN_REVIEW);
        if (updated == 0) {
            return false;
        }
        auditService.logAs(staff, AuditAction.REQUEST_CLAIMED,
                "Opened request " + requestNo + " (" + request.getRequestType() + ")");
        return true;
    }

    @Transactional
    public void execute(String requestNo, RequestTeam team, String staffEmail) {
        StaffAccount staff = staffRepository.findByEmail(staffEmail).orElseThrow();
        CardRequest request = requestFor(requestNo, team);
        Card card = cardRepository.findById(request.getCardId()).orElseThrow();

        String from;
        String to;
        if (request.getRequestType() == RequestType.UNBLOCK) {
            if (card.getStatus() != CardStatus.BLOCKED_PIN && card.getStatus() != CardStatus.BLOCKED_FRAUD
                    && card.getStatus() != CardStatus.FROZEN) {
                throw new IllegalArgumentException("The card is no longer blocked or frozen");
            }
            from = card.getStatus().name();
            to = CardStatus.ACTIVE.name();
        } else if (request.getRequestType() == RequestType.CLOSE_REPLACE) {
            if (card.getStatus() == CardStatus.CLOSED || card.getStatus() == CardStatus.REPLACED) {
                throw new IllegalArgumentException("The card is already closed or replaced");
            }
            from = card.getStatus().name();
            to = CardStatus.CLOSED.name();
        } else {
            throw new IllegalArgumentException("This request type is handled with held payments");
        }

        int decided = requestRepository.decide(request.getId(), staff.getId(),
                RequestStatus.IN_REVIEW, RequestStatus.EXECUTED, "Executed", LocalDateTime.now());
        if (decided == 0) {
            throw new IllegalArgumentException("You must open this request first");
        }
        if (cardRepository.changeStatus(card.getId(), from, to) == 0) {
            throw new IllegalArgumentException("The card status changed meanwhile. Refresh and try again");
        }
        auditService.logAs(staff, AuditAction.REQUEST_EXECUTED,
                "Executed " + requestNo + ": card " + card.getCardRef() + " " + from + " to " + to);
    }

    @Transactional
    public void reject(String requestNo, RequestTeam team, String staffEmail, String reason) {
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.length() < 5 || cleanReason.length() > 500) {
            throw new IllegalArgumentException("Please write the reason (5 to 500 characters)");
        }
        StaffAccount staff = staffRepository.findByEmail(staffEmail).orElseThrow();
        CardRequest request = requestFor(requestNo, team);

        int decided = requestRepository.decide(request.getId(), staff.getId(),
                RequestStatus.IN_REVIEW, RequestStatus.REJECTED, cleanReason, LocalDateTime.now());
        if (decided == 0) {
            throw new IllegalArgumentException("You must open this request first");
        }
        auditService.logAs(staff, AuditAction.REQUEST_REJECTED, "Rejected " + requestNo);
    }

    private CardRequest requestFor(String requestNo, RequestTeam team) {
        CardRequest request = requestRepository.findByRequestNo(requestNo).orElse(null);
        if (request == null || request.getOwnerTeam() != team) {
            throw new IllegalArgumentException("Request not found");
        }
        return request;
    }

    @Transactional
    public void freeze(String chatNumber, String agentEmail, String cardRef, String reasonCode) {
        if (!FREEZE_REASONS.contains(reasonCode)) {
            throw new IllegalArgumentException("Choose why the card is being frozen");
        }
        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null || chat.getStatus() != ChatStatus.ACTIVE || !chat.isRecordFound()
                || !agent.getId().equals(chat.getAgentId())) {
            throw new IllegalArgumentException("This chat is not available for this action");
        }

        Card card = cardRepository.findByCardRef(cardRef).orElse(null);
        if (card == null || !card.getCustomerId().equals(chat.getCustomerId())) {
            throw new IllegalArgumentException("Card not found for this customer");
        }
        if (card.getStatus() != CardStatus.ACTIVE) {
            throw new IllegalArgumentException("Only an active card can be frozen");
        }

        int changed = cardRepository.changeStatus(card.getId(),
                CardStatus.ACTIVE.name(), CardStatus.FROZEN.name());
        if (changed == 0) {
            throw new IllegalArgumentException("The card status changed meanwhile. Refresh and try again");
        }
        auditService.logAs(agent, AuditAction.CARD_FROZEN,
                "Froze card " + card.getCardRef() + " (" + reasonCode + "), chat " + chatNumber);
    }


    private void checkCardState(RequestType type, CardStatus status) {
        switch (type) {
            //case UNBLOCK -> {
            case UNBLOCK -> {
                if (status != CardStatus.BLOCKED_PIN && status != CardStatus.BLOCKED_FRAUD
                        && status != CardStatus.FROZEN) {
                    throw new IllegalArgumentException("Only a blocked or frozen card can have an unblock request");
                }
            }
            case CLOSE_REPLACE -> {
                if (status == CardStatus.CLOSED || status == CardStatus.REPLACED) {
                    throw new IllegalArgumentException("This card is already closed or replaced");
                }
            }
        //    case REFUND -> throw new IllegalArgumentException("Refund requests are added with held payments")

            case REFUND -> throw new IllegalArgumentException("Refund requests are added with held payments");


        }
    }

    private RequestTeam routeTo(RequestType type, CardStatus status) {
        if (type == RequestType.UNBLOCK && status == CardStatus.BLOCKED_FRAUD) {
            return RequestTeam.FRAUD_MANAGER;
        }
        return RequestTeam.CARDS_TEAM;
    }
}