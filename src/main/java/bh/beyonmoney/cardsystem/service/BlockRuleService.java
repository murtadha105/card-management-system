package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.BlockEventRepository;
import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.PinAttemptRepository;
import bh.beyonmoney.cardsystem.repository.RuleSettingRepository;
import bh.beyonmoney.cardsystem.staff.ActorRole;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.BlockEvent;
import bh.beyonmoney.cardsystem.staff.BlockReason;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.PinAttempt;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import bh.beyonmoney.cardsystem.staff.RuleCode;
import bh.beyonmoney.cardsystem.staff.RuleSetting;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * The automatic block rules. The limits come from rule_setting, so the System Admin can change them.
 * R1: too many wrong PIN attempts in a time window block the card and send it to the Cards team.
 * R2: one withdrawal more than allowed in a short time is refused, blocks the card and sends it to the Fraud manager.
 * The amount never blocks a card: going over a limit declines the withdrawal only (see AtmService).
 * The PIN itself never reaches this class, only the result of the check (right or wrong).
 */
@Service
public class BlockRuleService {

    private static final String CARD_BLOCKED = "Your card has been blocked. Please contact customer support.";
    private static final String CARD_NOT_USABLE = "This card cannot be used. Please contact customer support.";

    private final CardRepository cardRepository;
    private final PinAttemptRepository pinAttemptRepository;
    private final CardTransactionRepository transactionRepository;
    private final BlockEventRepository blockEventRepository;
    private final RuleSettingRepository ruleSettingRepository;
    private final AuditService auditService;

    public BlockRuleService(CardRepository cardRepository,
                            PinAttemptRepository pinAttemptRepository,
                            CardTransactionRepository transactionRepository,
                            BlockEventRepository blockEventRepository,
                            RuleSettingRepository ruleSettingRepository,
                            AuditService auditService) {
        this.cardRepository = cardRepository;
        this.pinAttemptRepository = pinAttemptRepository;
        this.transactionRepository = transactionRepository;
        this.blockEventRepository = blockEventRepository;
        this.ruleSettingRepository = ruleSettingRepository;
        this.auditService = auditService;
    }

    /** R1: called when the ATM (or the simulator) reports the result of a PIN attempt. */
    @Transactional
    public PinCheckResult recordPinAttempt(String cardRef, boolean correct) {
        Card card = cardRepository.findByCardRef(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        RuleSetting rule = ruleSettingRepository.findByRuleCode(RuleCode.R1).orElseThrow();

        // A card that is not active cannot be used anyway, so the attempt is not counted.
        if (card.getStatus() != CardStatus.ACTIVE) {
            return new PinCheckResult(false, 0, rule.getAttemptLimit(), false, CARD_NOT_USABLE);
        }

        LocalDateTime now = LocalDateTime.now();
        pinAttemptRepository.save(new PinAttempt(card.getId(), correct, now));

        if (correct) {
            return new PinCheckResult(true, 0, rule.getAttemptLimit(), false, "PIN accepted.");
        }

        int wrong = (int) pinAttemptRepository.countByCardIdAndCorrectFalseAndAttemptedAtAfter(
                card.getId(), pinCountStart(card.getId(), now.minusMinutes(rule.getWindowMinutes())));

        // The customer sees no attempt count, so someone guessing the PIN does not know how many tries are left.
        if (!rule.isActive() || wrong < rule.getAttemptLimit()) {
            return new PinCheckResult(true, wrong, rule.getAttemptLimit(), false, "Incorrect PIN.");
        }

        boolean blocked = block(card, RuleCode.R1, BlockReason.WRONG_PIN, CardStatus.BLOCKED_PIN,
                RequestTeam.CARDS_TEAM, null, wrong, null, rule.getWindowMinutes(),
                wrong + " wrong PIN attempts");
            if (!blocked) {
                return new PinCheckResult(true, wrong, rule.getAttemptLimit(), false, CARD_NOT_USABLE);
            }
        return new PinCheckResult(true, wrong, rule.getAttemptLimit(), true, CARD_BLOCKED);
    }

    /**
     * Wrong PINs count only in a row: from the latest of the window start, the last correct PIN and the last
     * block. Attempts on a blocked card are never saved, so anything after the last block came after the unblock.
     */
    private LocalDateTime pinCountStart(UUID cardId, LocalDateTime windowStart) {
        LocalDateTime start = notBeforeLastBlock(cardId, windowStart);
        return pinAttemptRepository.findTopByCardIdAndCorrectTrueOrderByAttemptedAtDesc(cardId)
                .map(PinAttempt::getAttemptedAt)
                .filter(lastCorrect -> lastCorrect.isAfter(start))
                .orElse(start);
    }

    /** A rule counts nothing from before the card's last block, so an unblocked card starts again. */
    private LocalDateTime notBeforeLastBlock(UUID cardId, LocalDateTime start) {
        return blockEventRepository.findByCardIdOrderByBlockedAtDesc(cardId).stream()
                .findFirst()
                .map(BlockEvent::getBlockedAt)
                .filter(lastBlock -> lastBlock.isAfter(start))
                .orElse(start);
    }

    /**
     * R2: asked before the money moves, for a withdrawal that passed every other check. When the allowed number
     * of withdrawals was already made in the window, this attempt is refused and the card is blocked.
     * Returns the message for the customer, or null when the withdrawal can go ahead.
     */
    @Transactional
    public String blockIfWithdrawingTooOften(Card card, BigDecimal amount, String terminal) {
        RuleSetting r2 = ruleSettingRepository.findByRuleCode(RuleCode.R2).orElseThrow();
        if (!r2.isActive()) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now();
        List<CardTransaction> recent = withdrawalsSince(card,
                notBeforeLastBlock(card.getId(), now.minusMinutes(r2.getWindowMinutes())));
        if (recent.size() < r2.getAttemptLimit()) {
            return null;
        }
        CardTransaction attempt = transactionRepository.save(CardTransaction.declinedWithdrawal(
                card.getId(), amount, "ATM withdrawal", terminal, now));
        boolean blocked = block(card, RuleCode.R2, BlockReason.UNUSUAL_WITHDRAWAL_PATTERN,
                CardStatus.BLOCKED_FRAUD, RequestTeam.FRAUD_MANAGER, attempt.getId(),
                recent.size(), total(recent), r2.getWindowMinutes(),
                recent.size() + " ATM withdrawals");
        return blocked ? CARD_BLOCKED : CARD_NOT_USABLE;
    }

    private List<CardTransaction> withdrawalsSince(Card card, LocalDateTime since) {
        return transactionRepository.findByCardIdAndTxTypeAndStatusAndOccurredAtAfter(
                card.getId(), TxType.ATM_WITHDRAWAL, TxStatus.SUCCESSFUL, since);
    }

    private BigDecimal total(List<CardTransaction> transactions) {
        return transactions.stream().map(CardTransaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Blocks the card, records the block event and the audit line. The status change is atomic
     * (where status = ACTIVE), so if two events arrive at the same moment only one of them blocks the card
     * and writes the event. Returns false when the card was not active any more.
     */
    private boolean block(Card card, RuleCode rule, BlockReason reason, CardStatus newStatus, RequestTeam team,
                          UUID triggerTxId, int count, BigDecimal totalAmount, int windowMinutes, String what) {
        if (cardRepository.changeStatus(card.getId(), CardStatus.ACTIVE.name(), newStatus.name()) == 0) {
            return false;
        }
        blockEventRepository.save(new BlockEvent(card.getId(), rule, reason, team,
                triggerTxId, count, totalAmount, windowMinutes));
        auditService.log(null, ActorRole.SYSTEM, AuditAction.CARD_BLOCKED_AUTO,
                "Rule " + rule + ": card " + card.getCardRef() + " blocked after " + what + " within "
                        + windowMinutes + " minutes, routed to " + team,
                AuditContext.of(card.getCustomerId(), card.getId(), null, null));
        return true;
    }
}
