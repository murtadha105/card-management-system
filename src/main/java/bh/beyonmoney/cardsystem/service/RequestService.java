package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import bh.beyonmoney.cardsystem.repository.CustomerRepository;

@Service
public class RequestService {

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


    private void checkCardState(RequestType type, CardStatus status) {
        switch (type) {
            //case UNBLOCK -> {
            case UNBLOCK -> {
                if (status != CardStatus.BLOCKED_PIN && status != CardStatus.BLOCKED_FRAUD) {
                    throw new IllegalArgumentException("Only a blocked card can have an unblock request");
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