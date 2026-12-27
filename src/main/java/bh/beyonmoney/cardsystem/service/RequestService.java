package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.HeldPaymentRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;

@Service
public class RequestService {
    private static final Set<String> FREEZE_REASONS = Set.of("LOST", "STOLEN", "DAMAGED", "SUSPICIOUS");
    private final CardRequestRepository requestRepository;
    private final ChatSessionRepository chatRepository;
    private final CardRepository cardRepository;
    private final StaffAccountRepository staffRepository;
    private final AuditService auditService;
    private final CustomerRepository customerRepository;
    private final WalletRepository walletRepository;
    private final CardTransactionRepository transactionRepository;
    private final SettingsService settingsService;
    private final CardNumberGenerator cardNumberGenerator;
    private final RequestHistoryService history;
    private final HeldPaymentRepository heldPaymentRepository;
    private final HeldPaymentService heldPaymentService;
    public RequestService(CardRequestRepository requestRepository,
                          ChatSessionRepository chatRepository,
                          CardRepository cardRepository,
                          StaffAccountRepository staffRepository,
                          AuditService auditService,
                          CustomerRepository customerRepository,
                          WalletRepository walletRepository,
                          CardTransactionRepository transactionRepository,
                          SettingsService settingsService,
                          CardNumberGenerator cardNumberGenerator,
                          RequestHistoryService history,
                          HeldPaymentRepository heldPaymentRepository,
                          HeldPaymentService heldPaymentService
                          ) {
        this.heldPaymentRepository = heldPaymentRepository;
        this.heldPaymentService = heldPaymentService;
        this.history = history;
        this.cardNumberGenerator = cardNumberGenerator;
        this.requestRepository = requestRepository;
        this.chatRepository = chatRepository;
        this.cardRepository = cardRepository;
        this.staffRepository = staffRepository;
        this.auditService = auditService;
        this.customerRepository=customerRepository;
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.settingsService = settingsService;
    }

    @Transactional
    public CardRequest create(String chatNumber, String agentEmail, String cardRef,
                              RequestType type, String reason, String category) {
        String cleanReason = reason == null ? "" : reason.replace("\r\n", "\n").trim();
        if (cleanReason.length() < 5 || cleanReason.length() > 500) {
            throw new IllegalArgumentException("Please write the reason (5 to 500 characters)");
        }

        ReplaceReason replaceReason = null;
        if (type == RequestType.CLOSE_REPLACE) {
            try {
                replaceReason = ReplaceReason.valueOf(category == null ? "" : category);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Choose why the card is replaced");
            }
        }


        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null || chat.getStatus() != ChatStatus.ACTIVE || !chat.isRecordFound()
                || !agent.getId().equals(chat.getAgentId())) {
            throw new IllegalArgumentException("This chat is not available for requests");
        }

        // The card row is locked until the end of this transaction, so two employees cannot open conflicting
        // requests for the same card at the same moment.
        Card card = cardRepository.findByCardRefForUpdate(cardRef).orElse(null);
        if (card == null || !card.getCustomerId().equals(chat.getCustomerId())) {
            throw new IllegalArgumentException("Card not found for this customer");
        }

        checkCardState(type, card.getStatus());
        RequestTeam team = routeTo(card.getStatus(), replaceReason);
        supersedeConflictingRequests(card, type, agent);

        CardRequest saved;
        try {
            saved = requestRepository.saveAndFlush(new CardRequest(
                    type, card.getId(), chat.getCustomerId(), chat.getId(), team, cleanReason,
                    replaceReason, agent.getId()));
        } catch (DataIntegrityViolationException e) {
            throw new IllegalArgumentException("There is already an open request of this type for this card");
        }

        history.record(saved.getId(), null, RequestStatus.PENDING, agent.getId(),
                "Created from chat " + chatNumber + ", sent to " + (team == RequestTeam.FRAUD_MANAGER ? "Fraud team" : "Cards team"));
        auditService.logAs(agent, AuditAction.REQUEST_CREATED,
                "Request " + saved.getRequestNo() + " (" + type + ") for card " + card.getCardRef()
                        + " sent to " + team + ", chat " + chatNumber,
                AuditContext.of(chat.getCustomerId(), card.getId(), saved.getId(), chat.getId()));
        return saved;
    }

    /**
     * The agent asks the Cards team to refund a held payment. It is possible only when the processor did
     * not return the money after the waiting time (the payment is NEEDS_REVIEW), so it can never overlap
     * with the automatic return.
     */
    @Transactional
    public CardRequest createRefund(String chatNumber, String agentEmail, String txReference, String reason) {
        String cleanReason = reason == null ? "" : reason.replace("\r\n", "\n").trim();
        if (cleanReason.length() < 5 || cleanReason.length() > 500) {
            throw new IllegalArgumentException("Please write the reason (5 to 500 characters)");
        }

        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null || chat.getStatus() != ChatStatus.ACTIVE || !chat.isRecordFound()
                || !agent.getId().equals(chat.getAgentId())) {
            throw new IllegalArgumentException("This chat is not available for requests");
        }

        CardTransaction payment = transactionRepository.findByTxReference(txReference == null ? "" : txReference.trim())
                .orElse(null);
        Card card = payment == null ? null : cardRepository.findById(payment.getCardId()).orElse(null);
        if (card == null || !card.getCustomerId().equals(chat.getCustomerId())) {
            throw new IllegalArgumentException("Payment not found for this customer");
        }
        HeldPayment held = heldPaymentRepository.findByTransactionId(payment.getId())
                .orElseThrow(() -> new IllegalArgumentException("This payment is not a held payment"));
        if (held.getStatus() != HeldPaymentStatus.NEEDS_REVIEW) {
            throw new IllegalArgumentException(
                    "A refund can be requested only after the waiting time, when the payment was not returned");
        }

        CardRequest saved;
        try {
            saved = requestRepository.saveAndFlush(CardRequest.forRefund(
                    card.getId(), chat.getCustomerId(), chat.getId(), cleanReason, agent.getId(), held.getId()));
        } catch (DataIntegrityViolationException e) {
            throw new IllegalArgumentException("There is already an open refund request for this payment");
        }

        history.record(saved.getId(), null, RequestStatus.PENDING, agent.getId(),
                "Created from chat " + chatNumber + ", sent to Cards team");
        auditService.logAs(agent, AuditAction.REQUEST_CREATED,
                "Request " + saved.getRequestNo() + " (REFUND) for payment " + payment.getTxReference()
                        + " sent to " + RequestTeam.CARDS_TEAM + ", chat " + chatNumber,
                AuditContext.of(chat.getCustomerId(), card.getId(), saved.getId(), chat.getId()));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<RequestView> forCustomer(String chatNumber) {
        ChatSession chat = chatRepository.findByChatNumber(chatNumber).orElse(null);
        if (chat == null || chat.getCustomerId() == null) {
            return List.of();
        }



        List<CardRequest> requests = requestRepository.findByCustomerIdOrderByCreatedAtDesc(chat.getCustomerId());

        Set<UUID> staffIds = new HashSet<>();
        requests.forEach(r -> staffIds.add(r.getCreatedBy()));
        Map<UUID, String> names = new HashMap<>();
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

    /** Requests of one team for a tab: open, waiting, executed, rejected or all. */
    @Transactional(readOnly = true)
    public List<TeamRequestRow> forTeam(RequestTeam team, String staffEmail, String filter) {
        StaffAccount me = staffRepository.findByEmail(staffEmail).orElseThrow();
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM HH:mm");

        List<CardRequest> shown = new ArrayList<>(requestRepository.findByOwnerTeamOrderByCreatedAtDesc(team).stream()
                .filter(r -> teamMatches(r.getStatus(), filter))
                .toList());
        if (filter.equals("open")) {
            Collections.reverse(shown);
        }

        Set<UUID> creatorIds = new HashSet<>();
        shown.forEach(r -> creatorIds.add(r.getCreatedBy()));
        Map<UUID, String> creators = new HashMap<>();
        staffRepository.findAllById(creatorIds).forEach(s -> creators.put(s.getId(), s.getFullName()));

        return shown.stream()
                .map(r -> {
                    Card asked = cardRepository.findById(r.getCardId()).orElse(null);
                    Card card = currentCard(asked);
                    return new TeamRequestRow(
                            r.getRequestNo(),
                            r.getRequestType().name(),
                            customerRepository.findById(r.getCustomerId()).map(Customer::getFullName).orElse("Unknown"),
                            card == null ? "•••• ----" : CardNumberMask.forTeam(team, card.getFirst6(), card.getLast4()),
                            card == null ? "UNKNOWN" : card.getStatus().name(),
                            card == asked ? "" : CardNumberMask.forTeam(team, asked.getFirst6(), asked.getLast4()),
                            r.getReason(),
                            creators.getOrDefault(r.getCreatedBy(), "Agent"),
                            r.getCreatedAt() == null ? "" : r.getCreatedAt().format(format),
                            r.getStatus().name(),
                            r.getDecisionReason() == null ? "" : r.getDecisionReason(),
                            me.getId().equals(r.getDecidedBy()));
                })
                .toList();
    }

    /** The card in use now: follows the replacements of a card to the newest one. For display only. */
    private Card currentCard(Card card) {
        Card current = card;
        while (current != null && current.getReplacedById() != null) {
            Card next = cardRepository.findById(current.getReplacedById()).orElse(null);
            if (next == null) {
                break;
            }
            current = next;
        }
        return current;
    }

    /** How many requests each tab of the team page holds. */
    @Transactional(readOnly = true)
    public Map<String, Long> teamCounts(RequestTeam team) {
        List<CardRequest> all = requestRepository.findByOwnerTeamOrderByCreatedAtDesc(team);
        Map<String, Long> counts = new HashMap<>();
        for (String filter : List.of("open", "waiting", "executed", "rejected", "all")) {
            counts.put(filter, all.stream().filter(r -> teamMatches(r.getStatus(), filter)).count());
        }
        return counts;
    }

    private boolean teamMatches(RequestStatus status, String filter) {
        return switch (filter) {
            case "waiting" -> status == RequestStatus.WAITING_FOR_BALANCE;
            case "executed" -> status == RequestStatus.EXECUTED;
            case "rejected" -> status == RequestStatus.REJECTED;
            case "all" -> true;
            default -> status == RequestStatus.PENDING || status == RequestStatus.IN_REVIEW;
        };
    }
    @Transactional
    public RequestDetail detail(String requestNo, RequestTeam team, String staffEmail) {
        StaffAccount me = staffRepository.findByEmail(staffEmail).orElseThrow();
        CardRequest request = requestFor(requestNo, team);
        Card card = cardRepository.findById(request.getCardId()).orElseThrow();
        Customer customer = customerRepository.findById(request.getCustomerId()).orElseThrow();
        Wallet wallet = walletRepository.findById(card.getWalletId()).orElseThrow();
        java.util.Map<java.util.UUID, java.math.BigDecimal> balances = WalletBalanceTrail.balancesAfter(
                wallet.getBalance(), transactionRepository.findByWalletNewestFirst(wallet.getId()));

        String creator = staffRepository.findById(request.getCreatedBy())
                .map(StaffAccount::getFullName).orElse("Agent");

        String lastUsed = transactionRepository.findTop10ByCardIdOrderByOccurredAtDesc(card.getId()).stream()
                .findFirst()
                .map(t -> t.getOccurredAt().format(DateTimeFormatter.ofPattern("dd MMM HH:mm"))
                        + (t.getMerchant() == null ? "" : " · " + t.getMerchant()))
                .orElse("No transactions");

        BigDecimal fee = feeFor(request.getReasonCategory());
        boolean showFee = request.getRequestType() == RequestType.CLOSE_REPLACE;
        boolean enough = wallet.getBalance().compareTo(fee) >= 0;
        String feeText = fee.signum() == 0 ? "Free (" + request.getReasonCategory().getLabel().toLowerCase() + " card)"
                : fee.toPlainString() + " BHD";

        String newCardMasked = "";
        String newCardExpiry = "";
        String feeCharged = "";
        if (card.getReplacedById() != null) {
            Card replacement = cardRepository.findById(card.getReplacedById()).orElse(null);
            if (replacement != null) {
                newCardMasked = CardNumberMask.forTeam(team, replacement.getFirst6(), replacement.getLast4());
                newCardExpiry = replacement.getExpiryDate().format(DateTimeFormatter.ofPattern("MM/yy"));
                feeCharged = transactionRepository.findTop10ByCardIdOrderByOccurredAtDesc(replacement.getId()).stream()
                        .filter(t -> t.getTxType() == TxType.FEE)
                        .findFirst()
                        .map(t -> t.getAmount().toPlainString() + " BHD")
                        .orElse("Free");
            }
        }

        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM HH:mm");
        auditService.logAs(me, AuditAction.REQUEST_VIEWED,
                "Viewed request " + requestNo + " (card " + card.getCardRef() + ")"
                        + (team == RequestTeam.FRAUD_MANAGER ? ", identity and contact details shown" : ""),
                about(request));

        return new RequestDetail(
                request.getRequestNo(),
                request.getRequestType().name(),
                typeLabel(request.getRequestType()),
                request.getStatus().name(),
                request.getReason(),
                request.getReasonCategory() == null ? "" : request.getReasonCategory().getLabel(),
                creator,
                request.getCreatedAt() == null ? "" : request.getCreatedAt().format(format),
                request.getDecisionReason() == null ? "" : request.getDecisionReason(),
                customer.getFullName(),
                customer.getCustomerRef(),
                // The Fraud manager investigates and may need to contact the customer, so he sees the CPR and the
                // mobile in full. The mobile is shown in full to the teams that handle requests; the CPR stays masked for the Cards team. Every view is audited.
                team == RequestTeam.FRAUD_MANAGER ? customer.getCpr() : "•••••" + customer.getCpr().substring(5),
                "+973 " + customer.getMobile(),
                CardNumberMask.forTeam(team, card.getFirst6(), card.getLast4()),
                card.getCardType() == CardType.PHYSICAL ? "Physical" : "Virtual",
                card.getStatus().name(),
                card.getExpiryDate().format(DateTimeFormatter.ofPattern("MM/yy")),
                expired(card),
                lastUsed,
                wallet.getBalance().toPlainString() + " BHD",
                feeText,
                showFee,
                enough,
                newCardMasked,
                newCardExpiry,
                feeCharged,
                heldPaymentText(request),
                transactionRepository.findByWalletNewestFirst(wallet.getId()).stream().limit(100)
                        .map(t -> new CustomerView.TxLine(
                                t.getTxReference(),
                                t.getTxType().name(),
                                t.getAmount(),
                                t.getStatus().name(),
                                t.getMerchant() != null ? t.getMerchant()
                                        : (t.getTerminalId() != null ? t.getTerminalId() : "-"),
                                t.getOccurredAt().format(format), "", false, balances.get(t.getId())))
                        .toList(),
                history.timeline(request),
                afterExecution(request.getRequestType(), card.getLast4(), fee, request.getStatus(), expired(card)),
                me.getId().equals(request.getDecidedBy()));
    }

    /** The payment a refund request is about, for the Cards team page. Empty for other request types. */
    private String heldPaymentText(CardRequest request) {
        if (request.getHeldPaymentId() == null) {
            return "";
        }
        return heldPaymentRepository.findById(request.getHeldPaymentId())
                .flatMap(held -> transactionRepository.findById(held.getTransactionId()))
                .map(t -> t.getTxReference() + " · " + t.getAmount().toPlainString() + " BHD"
                        + (t.getMerchant() == null ? "" : " · " + t.getMerchant()))
                .orElse("");
    }

    /** The request page of the support agent who created it: progress, notes and the result. */
    @Transactional(readOnly = true)
    public AgentRequestDetail forAgent(String requestNo, String agentEmail) {
        StaffAccount agent = staffRepository.findByEmail(agentEmail).orElseThrow();
        CardRequest request = requestRepository.findByRequestNo(requestNo).orElse(null);
        if (request == null || !agent.getId().equals(request.getCreatedBy())) {
            throw new IllegalArgumentException("Request not found");
        }
        Card card = cardRepository.findById(request.getCardId()).orElseThrow();
        Customer customer = customerRepository.findById(request.getCustomerId()).orElseThrow();
        Wallet wallet = walletRepository.findById(card.getWalletId()).orElseThrow();

        String newCard = "";
        String newExpiry = "";
        String feeCharged = "";
        if (card.getReplacedById() != null) {
            Card replacement = cardRepository.findById(card.getReplacedById()).orElse(null);
            if (replacement != null) {
                newCard = "•••• " + replacement.getLast4();
                newExpiry = replacement.getExpiryDate().format(DateTimeFormatter.ofPattern("MM/yy"));
                feeCharged = transactionRepository.findTop10ByCardIdOrderByOccurredAtDesc(replacement.getId()).stream()
                        .filter(t -> t.getTxType() == TxType.FEE)
                        .findFirst()
                        .map(t -> t.getAmount().toPlainString() + " BHD")
                        .orElse("No fee");
            }
        }

        BigDecimal fee = feeFor(request.getReasonCategory());
        String team = request.getOwnerTeam() == RequestTeam.FRAUD_MANAGER ? "Fraud team" : "Cards team";
        String nextStep = request.getRequestType() == RequestType.REFUND
                ? refundNextStep(request.getStatus(), team)
                : switch (request.getStatus()) {
            case PENDING -> "Waiting for the " + team + " to open the request.";
            case IN_REVIEW -> "The " + team + " is reviewing the request.";
            case WAITING_FOR_BALANCE -> "The old card is closed. Tell the customer to top up the wallet to at least "
                    + fee.toPlainString() + " BHD (now " + wallet.getBalance().toPlainString()
                    + " BHD); the Cards team then issues the new card.";
            case EXECUTED -> !newCard.isEmpty()
                    ? "Done. The old card is closed and the new card is issued. Tell the customer."
                    // The text follows what this request decided, not the card's status today:
                    // the card may have changed later for another reason.
                    // Requests saved before the decision texts existed fall back to the type of the request.
                    : (CustomerRequestTexts.DECIDED_UNBLOCK.equals(request.getDecisionReason())
                    || (!CustomerRequestTexts.DECIDED_CLOSE_ONLY.equals(request.getDecisionReason())
                    && request.getRequestType() == RequestType.UNBLOCK)
                    ? "Done. Tell the customer the card is active again."
                    : "Done. The card is closed and no new card was issued. Tell the customer.");
            case REJECTED -> CustomerRequestTexts.DECIDED_SUPERSEDED.equals(request.getDecisionReason())
                    ? "Closed by the system: a newer request for the same card replaced it. Nothing more to do on this one."
                    : "Rejected by the " + team + ". Explain the reason to the customer.";
        };

        return new AgentRequestDetail(
                request.getRequestNo(),
                request.getRequestType().name(),
                typeLabel(request.getRequestType()),
                request.getStatus().name(),
                team,
                customer.getFullName(),
                customer.getCustomerRef(),
                "•••• " + card.getLast4(),
                card.getStatus().name(),
                request.getReason(),
                request.getReasonCategory() == null ? "" : request.getReasonCategory().getLabel(),
                request.getDecisionReason() == null ? "" : request.getDecisionReason(),
                newCard,
                newExpiry,
                feeCharged,
                wallet.getBalance().toPlainString() + " BHD",
                nextStep,
                history.timeline(request));
    }

    private String refundNextStep(RequestStatus status, String team) {
        return switch (status) {
            case PENDING -> "Waiting for the " + team + " to open the request.";
            case IN_REVIEW -> "The " + team + " is reviewing the request.";
            case WAITING_FOR_BALANCE -> "The request is waiting for the " + team + ".";
            case EXECUTED -> "Done. The amount is back in the customer's wallet. Tell the customer.";
            case REJECTED -> "Rejected by the " + team + ". Explain the reason to the customer.";
        };
    }

    private String typeLabel(RequestType type) {
        return switch (type) {
            case UNBLOCK -> "Unblock card";
            case CLOSE_REPLACE -> "Close and replace card";
            case REFUND -> "Refund held payment";
        };
    }

    /** A card past its expiry date is refused by the ATM and the merchant, whatever its status is. */
    private static boolean expired(Card card) {
        return card.getExpiryDate() != null && card.getExpiryDate().isBefore(LocalDate.now());
    }

    private List<String> afterExecution(RequestType type, String last4, BigDecimal fee, RequestStatus status,
                                        boolean cardExpired) {
        if (status == RequestStatus.EXECUTED || status == RequestStatus.REJECTED) {
            return List.of();
        }
        return switch (type) {
            case UNBLOCK -> cardExpired
                    ? List.of("Card •••• " + last4 + " has expired, so it cannot be unblocked.",
                    "Choose Close and replace to issue a new card, or reject the request.")
                    : List.of("Card •••• " + last4 + " becomes active again.",
                    "The customer can use it straight away.");
            case CLOSE_REPLACE -> status == RequestStatus.WAITING_FOR_BALANCE
                    ? List.of("Card •••• " + last4 + " is already closed.",
                    "When the wallet covers the fee, issue the replacement here.",
                    "A new card number is issued once and the fee is taken once.")
                    : List.of("Card •••• " + last4 + " is closed permanently.",
                    "A new card number is issued once, a second click does nothing.",
                    fee.signum() == 0 ? "No fee for this card."
                            : "The fee " + fee.toPlainString() + " BHD is taken from the wallet once.",
                    "If the wallet cannot pay the fee, the card is closed and the replacement waits.");
            case REFUND -> List.of("The held amount is returned to the wallet once.");
        };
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
            // The same employee who pressed Open twice (a double click or a second tab) already has the request:
            // the page simply opens, with no second history line and no second audit record.
            return requestRepository.existsByIdAndStatusAndDecidedBy(
                    request.getId(), RequestStatus.IN_REVIEW, staff.getId());
        }
        history.record(request.getId(), RequestStatus.PENDING, RequestStatus.IN_REVIEW, staff.getId(),
                "Opened for review");
        
        auditService.logAs(staff, AuditAction.REQUEST_CLAIMED,
                "Opened request " + requestNo + " (" + request.getRequestType() + ")", about(request));
        return true;
    }

    /** Executes the request as the agent asked for it. */
    public String execute(String requestNo, RequestTeam team, String staffEmail) {
        return execute(requestNo, team, staffEmail, null, null);
    }

    /**
     * Executes the request with the decision of the employee: unblock the card, close it only, or close
     * and replace it. With no decision the request is executed as the agent asked. For a replacement the
     * employee may choose why the card is replaced, which decides the fee. Returns the message to show.
     */

    @Transactional
    public String execute(String requestNo, RequestTeam team, String staffEmail, String action, String category) {
        return execute(requestNo, team, staffEmail, action, category, null);
    }

    /**
     * The same, with the older form fields. The reason of a replacement is never taken from the employee: it comes
     * from the request, so {@code category} and {@code categoryNote} are ignored.
     */
    @Transactional
    public String execute(String requestNo, RequestTeam team, String staffEmail, String action, String category,
                          String categoryNote) {
        StaffAccount staff = staffRepository.findByEmail(staffEmail).orElseThrow();
        CardRequest request = requestFor(requestNo, team);
        refuseIfFinished(request);
        Card card = cardRepository.findById(request.getCardId()).orElseThrow();

        if (request.getRequestType() == RequestType.REFUND) {
            return executeRefund(request, staff);
        }
        return switch (decisionFor(request, card, action)) {
            case UNBLOCK -> executeUnblock(request, card, staff);
            case CLOSE_ONLY -> executeCloseOnly(request, card, staff);
            case CLOSE_REPLACE -> executeReplace(request, card, staff);
        };
    }

    /**
     * Refund of a held payment: the request is closed first, then the money goes back to the wallet once.
     * Both steps are one transaction, so if the refund is refused the request is not marked as executed.
     */
    private String executeRefund(CardRequest request, StaffAccount staff) {
        if (request.getHeldPaymentId() == null) {
            throw new IllegalArgumentException("This refund request has no payment");
        }
        decide(request, staff, RequestStatus.IN_REVIEW, RequestStatus.EXECUTED, "Refund executed");
        BigDecimal amount = heldPaymentService.refund(request.getHeldPaymentId());


        history.record(request.getId(), RequestStatus.IN_REVIEW, RequestStatus.EXECUTED, staff.getId(),
                amount.toPlainString() + " BHD returned to the wallet");
        auditService.logAs(staff, AuditAction.REQUEST_EXECUTED,
                "Executed " + request.getRequestNo() + ": " + amount.toPlainString() + " BHD refunded to the wallet",
                about(request));
        return "Request " + request.getRequestNo() + " was executed. " + amount.toPlainString()
                + " BHD was returned to the customer's wallet.";
    }

    private RequestDecision decisionFor(CardRequest request, Card card, String action) {
        if (request.getRequestType() == RequestType.REFUND) {
            throw new IllegalArgumentException("This request type is handled with held payments");
        }
        // A request that waits for the wallet can only continue as a replacement.
        if (request.getStatus() == RequestStatus.WAITING_FOR_BALANCE) {
            return RequestDecision.CLOSE_REPLACE;
        }
        // A close-and-replace request is only closed and replaced. An unblock request can be unblocked, or the employee
        // can replace the card instead (the card expired, or it should not be used any more). Close only does not exist.
        Set<RequestDecision> allowed;
        if (request.getRequestType() == RequestType.UNBLOCK) {
            allowed = EnumSet.of(RequestDecision.UNBLOCK, RequestDecision.CLOSE_REPLACE);
        } else {
            allowed = EnumSet.of(RequestDecision.CLOSE_REPLACE);
        }
        if (action == null || action.isBlank()) {
            return request.getRequestType() == RequestType.UNBLOCK
                    ? RequestDecision.UNBLOCK : RequestDecision.CLOSE_REPLACE;
        }
        RequestDecision chosen;
        try {
            chosen = RequestDecision.valueOf(action);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Choose a decision");
        }
        if (!allowed.contains(chosen)) {
            throw new IllegalArgumentException("This choice does not match the request: the agent asked for "
                    + request.getRequestType().name().toLowerCase().replace('_', ' '));
        }
        return chosen;
    }

    /** Close only: the card is closed for good and no new card is issued. */
    private String executeCloseOnly(CardRequest request, Card card, StaffAccount staff) {
        if (card.getStatus() == CardStatus.CLOSED || card.getStatus() == CardStatus.REPLACED) {
            throw new IllegalArgumentException("The card is already closed or replaced");
        }
        String from = card.getStatus().name();
        decide(request, staff, RequestStatus.IN_REVIEW, RequestStatus.EXECUTED, CustomerRequestTexts.DECIDED_CLOSE_ONLY);
        closeCard(card);
        history.record(request.getId(), RequestStatus.IN_REVIEW, RequestStatus.EXECUTED, staff.getId(),
                "Card closed for good, no replacement (it was " + from + ")");
        auditService.logAs(staff, AuditAction.REQUEST_EXECUTED,
                "Executed " + request.getRequestNo() + ": card " + card.getCardRef() + " " + from + " to CLOSED, no replacement",
                about(request));
        return "Request " + request.getRequestNo() + " was executed. The card is closed and no new card was issued.";
    }

    private String executeUnblock(CardRequest request, Card card, StaffAccount staff) {
        if (card.getStatus() != CardStatus.BLOCKED_PIN && card.getStatus() != CardStatus.BLOCKED_FRAUD
                && card.getStatus() != CardStatus.FROZEN) {
            throw new IllegalArgumentException("The card is no longer blocked or frozen");
        }
        // An expired card would become ACTIVE and still be refused everywhere, so the customer would be told
        // something untrue. The only way forward for it is a new card.
        if (expired(card)) {
            throw new IllegalArgumentException("This card expired on "
                    + card.getExpiryDate().format(DateTimeFormatter.ofPattern("dd MMM yyyy"))
                    + ", so it cannot be unblocked. Choose Close and replace to issue a new card");
        }
        String from = card.getStatus().name();

        int decided = requestRepository.decide(request.getId(), staff.getId(),
                RequestStatus.IN_REVIEW, RequestStatus.EXECUTED, CustomerRequestTexts.DECIDED_UNBLOCK, LocalDateTime.now());
        if (decided == 0) {
            throw new IllegalArgumentException("You must open this request first");
        }
        if (cardRepository.reactivate(card.getId(), from, LocalDateTime.now()) == 0) {
            throw new IllegalArgumentException("The card status changed meanwhile. Refresh and try again");
        }
        history.record(request.getId(), RequestStatus.IN_REVIEW, RequestStatus.EXECUTED, staff.getId(),
                "Card unblocked (it was " + from + ")");
        auditService.logAs(staff, AuditAction.REQUEST_EXECUTED,
                "Executed " + request.getRequestNo() + ": card " + card.getCardRef() + " " + from + " to ACTIVE",
                about(request));
        return "Request " + request.getRequestNo() + " was executed. The card is active again.";
    }

    /**
     * Close and replace. The old card is closed first, then the new card is issued once and the fee is taken
     * from the wallet once. If the wallet cannot pay the fee, the card stays closed and the request waits.
     * Everything is one transaction, and each step is guarded in the database, so a second click does nothing.
     */
    private String executeReplace(CardRequest request, Card card, StaffAccount staff) {
        RequestStatus from = request.getStatus();
        // An unblock request has no reason: replacing the card instead is the employee's decision, and the
        // fee follows the card. A fraud-blocked card is replaced free, any other card pays the normal fee.
        boolean fromUnblock = request.getRequestType() == RequestType.UNBLOCK;
        // The reason of the replacement decides the fee, and it comes from the request (the mentor's suggestion):
        // the Cards employee cannot change it, so nobody can lower the fee by hand. A wrong reason is a reason to
        // reject the request, and the agent sends it again with the right one.
        ReplaceReason reason = request.getReasonCategory();
        if (reason == null && !fromUnblock) {
            throw new IllegalArgumentException("This request has no reason for the replacement. Reject it, and the agent can send it again with the reason");
        }
        if (from != RequestStatus.IN_REVIEW && from != RequestStatus.WAITING_FOR_BALANCE) {
            throw new IllegalArgumentException("You must open this request first");
        }
        if (from == RequestStatus.IN_REVIEW && card.getStatus() == CardStatus.REPLACED) {
            throw new IllegalArgumentException("This card was already replaced");
        }
        // The "freeze first" rule is checked when the request is made, but the card can change while it waits (an
        // unblock request on the same card may have been executed first). An active card is never closed here.
        if (from == RequestStatus.IN_REVIEW && card.getStatus() == CardStatus.ACTIVE) {
            throw new IllegalArgumentException("This card is active again, so it cannot be replaced now. "
                    + "Reject this request: the agent freezes the card and sends the request again");
        }
        if (from == RequestStatus.WAITING_FOR_BALANCE && card.getStatus() != CardStatus.CLOSED) {
            throw new IllegalArgumentException("This card is no longer waiting for a replacement");
        }

        Wallet wallet = walletRepository.findById(card.getWalletId()).orElseThrow();
        BigDecimal fee = fromUnblock
                ? feeFor(card.getStatus() == CardStatus.BLOCKED_FRAUD ? ReplaceReason.FRAUD : null)
                : feeFor(reason);
        boolean enough = wallet.getBalance().compareTo(fee) >= 0;

        if (!enough && from == RequestStatus.WAITING_FOR_BALANCE) {
            throw new IllegalArgumentException("The wallet balance is still below the fee (" + fee.toPlainString() + " BHD)");
        }

        if (!enough) {
            decide(request, staff, RequestStatus.IN_REVIEW, RequestStatus.WAITING_FOR_BALANCE, "Waiting for balance");
            closeIfOpen(card);
            history.record(request.getId(), RequestStatus.IN_REVIEW, RequestStatus.WAITING_FOR_BALANCE, staff.getId(),
                    "Card closed. The replacement waits until the wallet has " + fee.toPlainString() + " BHD");
            auditService.logAs(staff, AuditAction.REQUEST_WAITING_BALANCE,
                    "Request " + request.getRequestNo() + ": card " + card.getCardRef()
                            + " closed, replacement waits for the fee " + fee.toPlainString() + " BHD",
                    about(request));
            return "Card closed. The replacement waits until the wallet has " + fee.toPlainString() + " BHD.";
        }

        decide(request, staff, from, RequestStatus.EXECUTED, CustomerRequestTexts.DECIDED_REPLACE);
        if (from == RequestStatus.IN_REVIEW) {
            closeIfOpen(card);
        }
        if (fee.signum() > 0 && walletRepository.charge(wallet.getId(), fee) == 0) {
            throw new IllegalArgumentException("The wallet balance changed meanwhile. Refresh and try again");
        }

        String last4 = cardNumberGenerator.nextLast4(card.getFirst6());
        LocalDate expiry = YearMonth.now().plusYears(3).atEndOfMonth();
        Card replacement = cardRepository.saveAndFlush(new Card(card.getCustomerId(), card.getWalletId(),
                card.getFirst6(), last4, card.getCardType(), card.getDailyAtmLimit(), card.getDailyTotalLimit(), expiry));
        if (cardRepository.markReplaced(card.getId(), replacement.getId()) == 0) {
            throw new IllegalArgumentException("The card status changed meanwhile. Refresh and try again");
        }
        if (fee.signum() > 0) {
            transactionRepository.save(new CardTransaction(replacement.getId(), TxType.FEE, fee,
                    "Replacement card fee", LocalDateTime.now()));
        }

        history.record(request.getId(), from, RequestStatus.EXECUTED, staff.getId(),
                "Old card closed and new card issued" + (fee.signum() > 0
                        ? ", fee " + fee.toPlainString() + " BHD taken from the wallet" : ", no fee"));
        auditService.logAs(staff, AuditAction.REQUEST_EXECUTED,
                "Executed " + request.getRequestNo() + ": card " + card.getCardRef() + " replaced by "
                        + replacement.getCardRef() + ", fee " + fee.toPlainString() + " BHD",
                about(request));
        return "Request " + request.getRequestNo() + " was executed. The old card is closed and a new card was issued.";
    }

    private void decide(CardRequest request, StaffAccount staff, RequestStatus from, RequestStatus to, String note) {
        if (from == RequestStatus.WAITING_FOR_BALANCE) {
            decideForTeam(request, staff, to, note);
            return;
        }
        int decided = requestRepository.decide(request.getId(), staff.getId(), from, to, note, LocalDateTime.now());
        if (decided == 0) {
            throw new IllegalArgumentException("You must open this request first");
        }
    }

    /** A request waiting for the balance belongs to the team, so it never stays stuck behind one absent employee. */
    private void decideForTeam(CardRequest request, StaffAccount staff, RequestStatus to, String note) {
        int decided = requestRepository.decideForTeam(request.getId(), staff.getId(),
                RequestStatus.WAITING_FOR_BALANCE, to, note, LocalDateTime.now());
        if (decided == 0) {
            throw new IllegalArgumentException("This request was already completed. Refresh the page");
        }
    }

    /** A replacement can be asked for a card that was closed earlier, and that card is left as it is. */
    private void closeIfOpen(Card card) {
        if (card.getStatus() != CardStatus.CLOSED) {
            closeCard(card);
        }
    }

    private void closeCard(Card card) {
        if (cardRepository.changeStatus(card.getId(), card.getStatus().name(), CardStatus.CLOSED.name()) == 0) {
            throw new IllegalArgumentException("The card status changed meanwhile. Refresh and try again");
        }
    }

    /** The fee of a replacement: zero for a stolen or fraud card, the admin setting otherwise. */
    private BigDecimal feeFor(ReplaceReason reason) {
        if (reason != null && reason.isFeeFree()) {
            return BigDecimal.ZERO;
        }
        return settingsService.decimalValue("replacement_fee_bhd", new BigDecimal("5.500"));
    }

    @Transactional
    public void reject(String requestNo, RequestTeam team, String staffEmail, String reason) {
        String cleanReason = reason == null ? "" : reason.replace("\r\n", "\n").trim();
        if (cleanReason.length() < 5 || cleanReason.length() > 500) {
            throw new IllegalArgumentException("Please write the reason (5 to 500 characters)");
        }
        StaffAccount staff = staffRepository.findByEmail(staffEmail).orElseThrow();
        CardRequest request = requestFor(requestNo, team);
        refuseIfFinished(request);

        // A waiting request can be rejected by the team too: the customer never topped up, the card stays closed.
        RequestStatus from = request.getStatus() == RequestStatus.WAITING_FOR_BALANCE
                ? RequestStatus.WAITING_FOR_BALANCE : RequestStatus.IN_REVIEW;
        decide(request, staff, from, RequestStatus.REJECTED, cleanReason);
        history.record(request.getId(), from, RequestStatus.REJECTED, staff.getId(), cleanReason);
        auditService.logAs(staff, AuditAction.REQUEST_REJECTED, "Rejected " + requestNo, about(request));
    }

    /**
     * An emergency step: a request a colleague opened and left goes back to the team. It is allowed only after the
     * waiting time (release_after_minutes, 60 by default) since it was opened, needs a written reason, and is
     * written to the history and to the audit log with both names.
     */
    @Transactional
    public void release(String requestNo, RequestTeam team, String staffEmail, String reason) {
        String cleanReason = reason == null ? "" : reason.replace("\r\n", "\n").trim();
        if (cleanReason.length() < 5 || cleanReason.length() > 500) {
            throw new IllegalArgumentException("Please write why you release it (5 to 500 characters)");
        }
        StaffAccount staff = staffRepository.findByEmail(staffEmail).orElseThrow();
        CardRequest request = requestFor(requestNo, team);
        refuseIfFinished(request);
        if (request.getStatus() != RequestStatus.IN_REVIEW || request.getDecidedBy() == null) {
            throw new IllegalArgumentException("Only a request that a colleague opened can be released");
        }
        UUID owner = request.getDecidedBy();
        if (owner.equals(staff.getId())) {
            throw new IllegalArgumentException("This request is already yours");
        }
        int minutes = settingsService.intValue("release_after_minutes", 60);
        LocalDateTime openedAt = history.lastOpenedAt(request.getId());
        if (openedAt != null && openedAt.plusMinutes(minutes).isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("A colleague opened this request less than " + minutes
                    + (minutes == 1 ? " minute" : " minutes") + " ago. It can be released after that");
        }
        if (requestRepository.release(request.getId(), team, owner, RequestStatus.IN_REVIEW, RequestStatus.PENDING) == 0) {
            throw new IllegalArgumentException("This request changed meanwhile. Refresh the page");
        }
        String ownerName = staffRepository.findById(owner).map(StaffAccount::getFullName).orElse("a colleague");
        history.record(request.getId(), RequestStatus.IN_REVIEW, RequestStatus.PENDING, staff.getId(),
                "Released from " + ownerName + ": " + cleanReason);
        auditService.logAs(staff, AuditAction.REQUEST_RELEASED,
                "Released " + requestNo + " from " + ownerName + ": " + cleanReason, about(request));
    }

    /** The customer, card, request and chat a request is about, for the audit log. */
    private AuditContext about(CardRequest request) {
        return AuditContext.of(request.getCustomerId(), request.getCardId(), request.getId(), request.getChatId());
    }

    /** A finished request says so, instead of asking the employee to open it again. */
    private void refuseIfFinished(CardRequest request) {
        if (request.getStatus() == RequestStatus.EXECUTED || request.getStatus() == RequestStatus.REJECTED) {
            throw new IllegalArgumentException("This request was already completed. Refresh the page");
        }
    }

    /** The request of this team by its number, or empty when it does not exist or belongs to another team. */
    @Transactional(readOnly = true)
    public java.util.Optional<CardRequest> findForTeam(String requestNo, RequestTeam team) {
        return requestRepository.findByRequestNo(requestNo).filter(r -> r.getOwnerTeam() == team);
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
                "Froze card " + card.getCardRef() + " (" + reasonCode + "), chat " + chatNumber,
                AuditContext.of(chat.getCustomerId(), card.getId(), null, chat.getId()));
    }


    /**
     * One open request per card, whatever its type. A new replacement makes an open unblock request pointless (the
     * customer now wants a new card), so that request is closed by the system and the history says why. An unblock
     * is refused while a replacement is open. Refunds belong to a held payment, not to the card, so they stay.
     * A request waiting for the balance is not touched: its card is already closed.
     */
    private void supersedeConflictingRequests(Card card, RequestType type, StaffAccount agent) {
        if (type == RequestType.REFUND) {
            return;
        }
        List<RequestStatus> open = List.of(RequestStatus.PENDING, RequestStatus.IN_REVIEW);
        for (CardRequest other : requestRepository.findByCardIdAndStatusIn(card.getId(), open)) {
            if (other.getRequestType() == RequestType.REFUND || other.getRequestType() == type) {
                continue;
            }
            if (type == RequestType.UNBLOCK) {
                throw new IllegalArgumentException("A replacement request is already open for this card, "
                        + "so an unblock request is not needed");
            }
            RequestStatus was = other.getStatus();
            int done = requestRepository.supersede(other.getId(), open, RequestStatus.REJECTED,
                    CustomerRequestTexts.DECIDED_SUPERSEDED, LocalDateTime.now());
            if (done == 1) {
                history.record(other.getId(), was, RequestStatus.REJECTED, agent.getId(),
                        "Closed by the system: the agent sent a replacement request for the same card");
                auditService.logAs(agent, AuditAction.REQUEST_REJECTED,
                        "Request " + other.getRequestNo() + " (" + other.getRequestType()
                                + ") was replaced by a newer request for card " + card.getCardRef(),
                        AuditContext.of(other.getCustomerId(), card.getId(), other.getId(), other.getChatId()));
            }
        }
    }

    private void checkCardState(RequestType type, CardStatus status) {
        switch (type) {
            case UNBLOCK -> {
                if (status != CardStatus.BLOCKED_PIN && status != CardStatus.BLOCKED_FRAUD
                        && status != CardStatus.FROZEN) {
                    throw new IllegalArgumentException("Only a blocked or frozen card can have an unblock request");
                }
            }
            case CLOSE_REPLACE -> {
                // A closed card can still get a new one later. Only a card already replaced cannot.
                if (status == CardStatus.REPLACED) {
                    throw new IllegalArgumentException("This card was already replaced");
                }
                // A card that is still active must be frozen first, so it cannot be used while the request waits.
                if (status == CardStatus.ACTIVE) {
                    throw new IllegalArgumentException("Freeze the card first, then request a replacement");
                }
            }
            case REFUND -> throw new IllegalArgumentException("Refund requests are added with held payments");
        }
    }

    private RequestTeam routeTo(CardStatus status, ReplaceReason replaceReason) {
        // A card blocked for fraud is handled by the Fraud team, whether it is unblocked or replaced.
        // A replacement for fraud is free of charge, so the Fraud team confirms it whatever the card status is.
        if (status == CardStatus.BLOCKED_FRAUD || replaceReason == ReplaceReason.FRAUD) {
            return RequestTeam.FRAUD_MANAGER;
        }
        return RequestTeam.CARDS_TEAM;
    }
}