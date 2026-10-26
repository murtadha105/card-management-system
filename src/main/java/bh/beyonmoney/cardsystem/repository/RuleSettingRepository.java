package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.RuleCode;
import bh.beyonmoney.cardsystem.staff.RuleSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RuleSettingRepository extends JpaRepository<RuleSetting, Long> {

    List<RuleSetting> findAllByOrderByRuleCodeAsc();

    Optional<RuleSetting> findByRuleCode(RuleCode ruleCode);
}