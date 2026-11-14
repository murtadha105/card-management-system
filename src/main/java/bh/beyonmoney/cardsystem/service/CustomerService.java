package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.HeldPaymentRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.staff.HeldPayment;
import bh.beyonmoney.cardsystem.staff.HeldPaymentStatus;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.Customer;
import org.springframework.stereotype.Service;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import java.time.format.DateTimeFormatter;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.Wallet;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Comparator;
import java.util.Optional;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final WalletRepository walletRepository;
    private final CardRepository cardRepository;
    private final CardTransactionRepository transactionRepository;
    private final AuditService auditService;
    private final HeldPaymentRepository heldPaymentRepository;
    private final CardRequestRepository requestRepository;


    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final List<RequestStatus> OPEN_REQUESTS =
            List.of(RequestStatus.PENDING, RequestStatus.IN_REVIEW, RequestStatus.WAITING_FOR_BALANCE);

    public CustomerService(CustomerRepository customerRepository,
                           WalletRepository walletRepository,
                           CardRepository cardRepository,
                           CardTransactionRepository transactionRepository,
                           AuditService auditService,
                           HeldPaymentRepository heldPaymentRepository,
                           CardRequestRepository requestRepository) {
        this.heldPaymentRepository = heldPaymentRepository;
        this.requestRepository = requestRepository;
        this.customerRepository = customerRepository;
        this.walletRepository = walletRepository;
        this.cardRepository = cardRepository;
        this.transactionRepository = transactionRepository;
        this.auditService = auditService;
    }

    private CustomerView.TxLine toTxLine(CardTransaction t, java.math.BigDecimal balanceAfter) {
        String where = t.getMerchant() != null ? t.getMerchant() : t.getTerminalId();
        String note = "";
        boolean refundable = false;
        HeldPayment held = t.getStatus() == TxStatus.HOLD || t.getStatus() == TxStatus.NEEDS_REVIEW
                ? heldPaymentRepository.findByTransactionId(t.getId()).orElse(null)
                : null;
        if (held != null && held.getStatus() == HeldPaymentStatus.HOLD) {
            note = "Expected back by " + held.getReleaseDueAt().format(TIME) + ". A refund is locked until then.";
        } else if (held != null && held.getStatus() == HeldPaymentStatus.NEEDS_REVIEW) {
            boolean open = requestRepository.existsByHeldPaymentIdAndStatusIn(held.getId(), OPEN_REQUESTS);
            note = open ? "A refund request is open."
                    : "Reason: the merchant did not receive this payment and the processor did not return the money "
                    + "within the hold period. Tell the customer that a refund request is needed.";
            refundable = !open;
        }
        return new CustomerView.TxLine(
                t.getTxReference(),
                t.getTxType().name(),
                t.getAmount(),
                t.getStatus().name(),
                where,
                t.getOccurredAt().format(WHEN),
                note,
                refundable,
                balanceAfter);
    }
    private CustomerView.CardLine toCardLine(Card card, Wallet wallet) {
        // The agent sees the whole recent history of the card (the newest 100 operations).
        List<CardTransaction> latest = transactionRepository.findTop100ByCardIdOrderByOccurredAtDesc(card.getId());
        // The payments with a problem (held, or waiting for a refund) come first, however old they are.
        List<CardTransaction> problems = transactionRepository.findByCardIdAndStatusInOrderByOccurredAtDesc(
                card.getId(), List.of(TxStatus.HOLD, TxStatus.NEEDS_REVIEW));
        List<CardTransaction> shown = new java.util.ArrayList<>(problems);
        latest.stream()
                .filter(l -> problems.stream().noneMatch(p -> p.getId().equals(l.getId())))
                .forEach(shown::add);
        // The balance after each transaction is worked out from the balance of the whole wallet, all its cards together.
        java.util.Map<java.util.UUID, java.math.BigDecimal> balances = WalletBalanceTrail.balancesAfter(
                wallet.getBalance(), transactionRepository.findByWalletNewestFirst(wallet.getId()));
        List<CustomerView.TxLine> txs = shown.stream().map(t -> toTxLine(t, balances.get(t.getId()))).toList();

        return new CustomerView.CardLine(
                card.getCardRef(),
                "•••• " + card.getLast4(),
                card.getCardType().name(),
                String.format("%02d/%02d", card.getExpiryDate().getMonthValue(), card.getExpiryDate().getYear() % 100),
                card.getStatus().name(),
                wallet.getBalance(),
                wallet.getWalletRef(),
                txs);
    }

    @Transactional
    public Optional<CustomerView> view(String customerRef) {
        return customerRepository.findByCustomerRef(customerRef).map(customer -> {
            List<Wallet> wallets = walletRepository.findByCustomerId(customer.getId());

            List<CustomerView.CardLine> cards = cardRepository.findByCustomerId(customer.getId())
                    .stream()
                    .map(card -> toCardLine(card, wallets.stream()
                            .filter(w -> w.getId().equals(card.getWalletId()))
                            .findFirst()
                            .orElseThrow()))
                    .toList();

            auditService.logCurrentUser(AuditAction.CUSTOMER_LOOKUP,
                    "Viewed customer " + customer.getCustomerRef(),
                    AuditContext.of(customer.getId(), null, null, null));

            return new CustomerView(
                    customer.getCustomerRef(),
                    customer.getFullName(),
                    "•••••" + customer.getCpr().substring(5),
                    customer.getMobile(),
                    customer.getEmail(),
                    customer.getCreatedAt().format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                    cards);
        });
    }
    @Transactional(readOnly = true)
    public Optional<VerificationFacts> verificationFacts(String customerRef) {
        return customerRepository.findByCustomerRef(customerRef).map(customer -> {
            CardTransaction last = cardRepository.findByCustomerId(customer.getId()).stream()
                    .flatMap(card -> transactionRepository
                            .findTop10ByCardIdOrderByOccurredAtDesc(card.getId()).stream().limit(1))
                    .max(Comparator.comparing(CardTransaction::getOccurredAt))
                    .orElse(null);

            return new VerificationFacts(
                    customer.getCustomerRef(),
                    customer.getFullName(),
                    customer.getDateOfBirth().format(DateTimeFormatter.ofPattern("dd / MM / yyyy")),
                    customer.getAddress(),
                    customer.getEmail(),
                    last == null ? "No transactions" : describe(last),
                    customer.getMobile());
        });
    }

    private String describe(CardTransaction t) {
        String where = t.getMerchant() != null ? t.getMerchant() : t.getTerminalId();
        return where + " · " + t.getAmount() + " BHD · " + t.getOccurredAt().format(WHEN);
    }


    static String normalize(SearchType type, String term) {
        String digits = term == null ? "" : term.replaceAll("[\\s-]", "");

        if (type == SearchType.MOBILE && digits.startsWith("+973")) {
            digits = digits.substring(4);
        }

        int expected = (type == SearchType.CPR) ? 9 : 8;
        if (!digits.matches("\\d{" + expected + "}")) {
            throw new IllegalArgumentException(type == SearchType.CPR
                    ? "CPR must be exactly 9 digits"
                    : "Mobile number must be exactly 8 digits");
        }
        // All one digit (00000000, 11111111) is never a real mobile number.
        if (type == SearchType.MOBILE && digits.matches("(\\d)\\1{7}")) {
            throw new IllegalArgumentException("Please enter a valid mobile number");
        }
        return digits;
    }
}