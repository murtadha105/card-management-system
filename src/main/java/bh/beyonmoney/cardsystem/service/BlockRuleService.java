package bh.beyonmoney.cardsystem.service;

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
 * R2: too many ATM withdrawals in a short time block the card and send it to the Fraud manager.
 * R3: two or more withdrawals close to the daily ATM limit block the card and send it to the Fraud manager.
 * The PIN itself never reaches this class, only the result of the check (right or wrong).
 */
@Service
public class BlockRuleService {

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

    /** Wrong PIN attempts of this card inside the R1 window (shown by the simulator). */
    @Transactional(readOnly = true)
    public int wrongPinsInWindow(String cardRef) {
        Card card = cardRepository.findByCardRef(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        RuleSetting rule = ruleSettingRepository.findByRuleCode(RuleCode.R1).orElseThrow();
        LocalDateTime windowStart = LocalDateTime.now().minusMinutes(rule.getWindowMinutes());
        return (int) pinAttemptRepository.countByCardIdAndCorrectFalseAndAttemptedAtAfter(card.getId(), windowStart);
    }

    /** Demo only: unblock the card and forget its PIN attempts so the demo can start again. */
    @Transactional
    public void resetForDemo(String cardRef) {
        Card card = cardRepository.findByCardRef(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        if (card.getStatus() == CardStatus.BLOCKED_PIN || card.getStatus() == CardStatus.BLOCKED_FRAUD) {
            cardRepository.changeStatus(card.getId(), card.getStatus().name(), CardStatus.ACTIVE.name());
        }
        pinAttemptRepository.deleteByCardId(card.getId());
        auditService.logCurrentUser(AuditAction.SIMULATOR_RESET,
                "Reset card " + card.getCardRef() + " for the demo");
    }

    /** R1: called when the ATM (or the simulator) reports the result of a PIN attempt. */
    @Transactional
    public PinCheckResult recordPinAttempt(String cardRef, boolean correct) {
        Card card = cardRepository.findByCardRef(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        RuleSetting rule = ruleSettingRepository.findByRuleCode(RuleCode.R1).orElseThrow();

        // A card that is not active cannot be used anyway, so the attempt is not counted.
        if (card.getStatus() != CardStatus.ACTIVE) {
            return new PinCheckResult(false, 0, rule.getAttemptLimit(), false,
                    "The card is " + card.getStatus() + ", the attempt was declined.");
        }

        LocalDateTime now = LocalDateTime.now();
        pinAttemptRepository.save(new PinAttempt(card.getId(), correct, now));

        LocalDateTime windowStart = now.minusMinutes(rule.getWindowMinutes());
        int wrong = (int) pinAttemptRepository
                .countByCardIdAndCorrectFalseAndAttemptedAtAfter(card.getId(), windowStart);

        if (correct) {
            return new PinCheckResult(true, wrong, rule.getAttemptLimit(), false, "PIN accepted.");
        }
        if (!rule.isActive() || wrong < rule.getAttemptLimit()) {
            return new PinCheckResult(true, wrong, rule.getAttemptLimit(), false,
                    "Wrong PIN, attempt " + wrong + " of " + rule.getAttemptLimit() + ".");
        }

        boolean blocked = block(card, RuleCode.R1, BlockReason.WRONG_PIN, CardStatus.BLOCKED_PIN,
                RequestTeam.CARDS_TEAM, null, wrong, null, rule.getWindowMinutes(),
                wrong + " wrong PIN attempts");
        if (!blocked) {
            return new PinCheckResult(true, wrong, rule.getAttemptLimit(), false, "The card was blocked already.");
        }
        return new PinCheckResult(true, wrong, rule.getAttemptLimit(), true,
                "Rule R1: the card is blocked after " + wrong + " wrong attempts. The Cards team handles it.");
    }

    /**
     * R2 and R3: called after a withdrawal was approved and saved. Returns the message of the rule that
     * blocked the card, or null when the card stays active.
     */
    @Transactional
    public String checkWithdrawalRules(Card card, CardTransaction withdrawal) {
        LocalDateTime now = LocalDateTime.now();

        RuleSetting r2 = ruleSettingRepository.findByRuleCode(RuleCode.R2).orElseThrow();
        if (r2.isActive()) {
            List<CardTransaction> recent = withdrawalsSince(card, now.minusMinutes(r2.getWindowMinutes()));
            if (recent.size() >= r2.getAttemptLimit()) {
                boolean blocked = block(card, RuleCode.R2, BlockReason.UNUSUAL_WITHDRAWAL_PATTERN,
                        CardStatus.BLOCKED_FRAUD, RequestTeam.FRAUD_MANAGER, withdrawal.getId(),
                        recent.size(), total(recent), r2.getWindowMinutes(),
                        recent.size() + " ATM withdrawals");
                return blocked ? "Rule R2: " + recent.size() + " withdrawals in "
                        + r2.getWindowMinutes() + " minutes. The card is blocked and the Fraud team handles it." : null;
            }
        }

        RuleSetting r3 = ruleSettingRepository.findByRuleCode(RuleCode.R3).orElseThrow();
        if (r3.isActive() && r3.getAmountPercent() != null) {
            BigDecimal threshold = card.getDailyAtmLimit()
                    .multiply(r3.getAmountPercent()).divide(new BigDecimal("100"));
            List<CardTransaction> large = withdrawalsSince(card, now.minusMinutes(r3.getWindowMinutes())).stream()
                    .filter(t -> t.getAmount().compareTo(threshold) >= 0)
                    .toList();
            if (large.size() >= r3.getAttemptLimit()) {
                boolean blocked = block(card, RuleCode.R3, BlockReason.UNUSUAL_WITHDRAWAL_PATTERN,
                        CardStatus.BLOCKED_FRAUD, RequestTeam.FRAUD_MANAGER, withdrawal.getId(),
                        large.size(), total(large), r3.getWindowMinutes(),
                        large.size() + " withdrawals of at least " + r3.getAmountPercent().stripTrailingZeros().toPlainString()
                                + "% of the daily limit");
                return blocked ? "Rule R3: " + large.size() + " withdrawals close to the daily limit in "
                        + r3.getWindowMinutes() + " minutes. The card is blocked and the Fraud team handles it." : null;
            }
        }
        return null;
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
                          Long triggerTxId, int count, BigDecimal totalAmount, int windowMinutes, String what) {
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
