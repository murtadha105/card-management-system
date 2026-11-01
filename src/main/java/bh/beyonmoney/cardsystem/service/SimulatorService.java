package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.BlockEventRepository;
import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.RuleSettingRepository;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.Customer;
import bh.beyonmoney.cardsystem.staff.RuleCode;
import bh.beyonmoney.cardsystem.staff.RuleSetting;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/** Data for the demo simulator page. The rules themselves live in BlockRuleService. */
@Service
public class SimulatorService {

    private final CardRepository cardRepository;
    private final CustomerRepository customerRepository;
    private final BlockEventRepository blockEventRepository;
    private final RuleSettingRepository ruleSettingRepository;
    private final BlockRuleService blockRuleService;

    public SimulatorService(CardRepository cardRepository,
                            CustomerRepository customerRepository,
                            BlockEventRepository blockEventRepository,
                            RuleSettingRepository ruleSettingRepository,
                            BlockRuleService blockRuleService) {
        this.cardRepository = cardRepository;
        this.customerRepository = customerRepository;
        this.blockEventRepository = blockEventRepository;
        this.ruleSettingRepository = ruleSettingRepository;
        this.blockRuleService = blockRuleService;
    }

    @Transactional(readOnly = true)
    public List<SimulatorState.Option> options() {
        return cardRepository.findAll().stream()
                .sorted(Comparator.comparing(Card::getLast4))
                .map(c -> new SimulatorState.Option(c.getCardRef(), label(c), c.getStatus().name()))
                .toList();
    }

    @Transactional(readOnly = true)
    public SimulatorState state(String cardRef) {
        Card card = cardRepository.findByCardRef(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        RuleSetting rule = ruleSettingRepository.findByRuleCode(RuleCode.R1).orElseThrow();
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM HH:mm");
        List<String> blocks = blockEventRepository.findByCardIdOrderByBlockedAtDesc(card.getId()).stream()
                .limit(5)
                .map(b -> (b.getBlockedAt() == null ? "" : b.getBlockedAt().format(format) + " · ")
                        + b.getRuleCode() + " · " + b.getAttemptCount() + " attempts in "
                        + b.getWindowMinutes() + " min · sent to " + b.getRoutedTo())
                .toList();
        return new SimulatorState(card.getCardRef(), label(card), card.getStatus().name(),
                blockRuleService.wrongPinsInWindow(cardRef), rule.getAttemptLimit(), rule.getWindowMinutes(),
                rule.isActive(), blocks);
    }

    private String label(Card card) {
        String name = customerRepository.findById(card.getCustomerId()).map(Customer::getFullName).orElse("Unknown");
        return name + " · •••• " + card.getLast4();
    }
}
