package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.BlockEventRepository;
import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.BlockEvent;
import bh.beyonmoney.cardsystem.staff.BlockReason;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.CardType;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.Customer;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** "Why was this card blocked?" for the support agent who is chatting with the verified customer. */
@Service
public class BlockedCardService {

    private final ChatSessionRepository chats;
    private final StaffAccountRepository staff;
    private final CardRepository cards;
    private final CustomerRepository customers;
    private final BlockEventRepository blockEvents;
    private final CardTransactionRepository transactions;
    private final AuditService auditService;

    public BlockedCardService(ChatSessionRepository chats,
                              StaffAccountRepository staff,
                              CardRepository cards,
                              CustomerRepository customers,
                              BlockEventRepository blockEvents,
                              CardTransactionRepository transactions,
                              AuditService auditService) {
        this.chats = chats;
        this.staff = staff;
        this.cards = cards;
        this.customers = customers;
        this.blockEvents = blockEvents;
        this.transactions = transactions;
        this.auditService = auditService;
    }

    @Transactional
    public BlockedCardView view(String chatNumber, String agentEmail, String cardRef) {
        StaffAccount agent = staff.findByEmail(agentEmail).orElseThrow();
        ChatSession chat = chats.findByChatNumber(chatNumber).orElse(null);
        if (chat == null || !chat.isRecordFound() || !agent.getId().equals(chat.getAgentId())) {
            throw new IllegalArgumentException("This chat is not available");
        }
        Card card = cards.findByCardRef(cardRef).orElse(null);
        if (card == null || !card.getCustomerId().equals(chat.getCustomerId())) {
            throw new IllegalArgumentException("Card not found for this customer");
        }
        if (card.getStatus() != CardStatus.BLOCKED_PIN && card.getStatus() != CardStatus.BLOCKED_FRAUD) {
            throw new IllegalArgumentException("This card is not blocked");
        }
        BlockEvent event = blockEvents.findByCardIdOrderByBlockedAtDesc(card.getId()).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No block was recorded for this card"));

        String holder = customers.findById(card.getCustomerId()).map(Customer::getFullName).orElse("Customer");
        boolean pin = event.getReasonCategory() == BlockReason.WRONG_PIN;
        DateTimeFormatter when = DateTimeFormatter.ofPattern("EEE d MMM yyyy · HH:mm:ss", Locale.ENGLISH);

        auditService.logAs(agent, AuditAction.CUSTOMER_LOOKUP,
                "Viewed why card " + card.getCardRef() + " is blocked, chat " + chatNumber,
                AuditContext.of(card.getCustomerId(), card.getId(), null, chat.getId()));

        return new BlockedCardView(
                chatNumber, card.getCardRef(), "•••• " + card.getLast4(),
                (card.getCardType() == CardType.PHYSICAL ? "Physical" : "Virtual") + " card · " + holder,
                card.getStatus() == CardStatus.BLOCKED_FRAUD ? "Blocked · Fraud" : "Blocked · PIN",
                card.getStatus() == CardStatus.BLOCKED_FRAUD,
                pin ? "Wrong PIN attempts" : "Unusual withdrawal pattern",
                "Not shown to Customer Support",
                whatHappened(card, event, pin),
                pin || event.getTotalAmount() == null ? "" : event.getTotalAmount().toPlainString() + " BHD",
                event.getBlockedAt() == null ? "" : event.getBlockedAt().format(when),
                event.getRoutedTo() == RequestTeam.FRAUD_MANAGER ? "Fraud Team Manager (suspected fraud)" : "Cards team (wrong PIN)");
    }

    /**
     * The facts only: how many attempts, and for withdrawals the real time they took. The limit that
     * triggered the block is not mentioned.
     */
    private String whatHappened(Card card, BlockEvent event, boolean pin) {
        if (pin) {
            return event.getAttemptCount() + " wrong PIN attempts";
        }
        String text = event.getAttemptCount() + " ATM withdrawals";
        if (event.getBlockedAt() != null) {
            List<CardTransaction> recent = transactions.findByCardIdAndTxTypeAndStatusAndOccurredAtAfter(
                    card.getId(), TxType.ATM_WITHDRAWAL, TxStatus.SUCCESSFUL,
                    event.getBlockedAt().minusMinutes(event.getWindowMinutes()));
            LocalDateTime first = recent.stream().map(CardTransaction::getOccurredAt).min(LocalDateTime::compareTo).orElse(null);
            LocalDateTime last = recent.stream().map(CardTransaction::getOccurredAt).max(LocalDateTime::compareTo).orElse(null);
            if (first != null && last != null) {
                long minutes = Math.max(1, Duration.between(first, last).toMinutes());
                text += " in " + minutes + (minutes == 1 ? " minute" : " minutes");
            }
        }
        return text;
    }
}
