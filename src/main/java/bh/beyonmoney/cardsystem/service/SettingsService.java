package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.AppSettingRepository;
import bh.beyonmoney.cardsystem.repository.RuleSettingRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AppSetting;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.RuleCode;
import bh.beyonmoney.cardsystem.staff.RuleSetting;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class SettingsService {

    private static final Map<String, int[]> LIMITS = Map.of(
            "held_release_minutes", new int[]{1, 1440},
            "response_target_hours", new int[]{1, 72},
            "overdue_after_hours", new int[]{1, 168},
            "login_lock_attempts", new int[]{1, 10},
            "login_lock_minutes", new int[]{1, 1440},
            "invite_link_hours", new int[]{1, 168},
            "reset_link_minutes", new int[]{1, 1440},
            "max_upload_mb", new int[]{1, 50},
            "duplicate_payment_seconds", new int[]{5, 300});

    private final RuleSettingRepository rules;
    private final AppSettingRepository settings;
    private final StaffAccountRepository staff;
    private final AuditService auditService;

    public SettingsService(RuleSettingRepository rules,
                           AppSettingRepository settings,
                           StaffAccountRepository staff,
                           AuditService auditService) {
        this.rules = rules;
        this.settings = settings;
        this.staff = staff;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public int intValue(String key, int fallback) {
        return settings.findById(key)
                .map(s -> {
                    try {
                        return Integer.parseInt(s.getSettingValue());
                    } catch (NumberFormatException e) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }

    @Transactional(readOnly = true)
    public BigDecimal decimalValue(String key, BigDecimal fallback) {
        return settings.findById(key)
                .map(s -> {
                    try {
                        return new BigDecimal(s.getSettingValue());
                    } catch (NumberFormatException e) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }

    @Transactional(readOnly = true)
    public List<RuleSetting> rules() {
        return rules.findAllByOrderByRuleCodeAsc();
    }

    @Transactional(readOnly = true)
    public List<AppSetting> settings() {
        return settings.findAllByOrderBySettingKeyAsc();
    }

    @Transactional
    public void updateRule(RuleCode code, boolean active, int attemptLimit, int windowMinutes,
                           BigDecimal amountPercent, String adminEmail) {
        if (attemptLimit < 1 || attemptLimit > 100) {
            throw new IllegalArgumentException("Attempt limit must be between 1 and 100");
        }
        if (windowMinutes < 1 || windowMinutes > 1440) {
            throw new IllegalArgumentException("Time window must be between 1 and 1440 minutes");
        }
        if (code == RuleCode.R3) {
            if (amountPercent == null
                    || amountPercent.compareTo(BigDecimal.ONE) < 0
                    || amountPercent.compareTo(new BigDecimal("100")) > 0) {
                throw new IllegalArgumentException("Amount percent must be between 1 and 100");
            }
        } else {
            amountPercent = null;
        }

        RuleSetting rule = rules.findByRuleCode(code).orElseThrow();
        List<String> changes = new ArrayList<>();
        if (rule.isActive() != active) {
            changes.add("active " + rule.isActive() + " -> " + active);
        }
        if (rule.getAttemptLimit() != attemptLimit) {
            changes.add("limit " + rule.getAttemptLimit() + " -> " + attemptLimit);
        }
        if (rule.getWindowMinutes() != windowMinutes) {
            changes.add("window " + rule.getWindowMinutes() + " -> " + windowMinutes + " min");
        }
        if (code == RuleCode.R3
                && (rule.getAmountPercent() == null || rule.getAmountPercent().compareTo(amountPercent) != 0)) {
            changes.add("percent " + rule.getAmountPercent() + " -> " + amountPercent);
        }
        if (changes.isEmpty()) {
            throw new IllegalArgumentException("Nothing was changed");
        }

        Long adminId = staff.findByEmail(adminEmail).orElseThrow().getId();
        rule.setActive(active);
        rule.setAttemptLimit(attemptLimit);
        rule.setWindowMinutes(windowMinutes);
        rule.setAmountPercent(amountPercent);
        rule.setUpdatedBy(adminId);
        rules.save(rule);
        auditService.logCurrentUser(AuditAction.SETTING_CHANGED,
                "Rule " + code + ": " + String.join(", ", changes));
    }

    @Transactional
    public void updateSetting(String key, String value, String adminEmail) {
        AppSetting setting = settings.findById(key)
                .orElseThrow(() -> new IllegalArgumentException("Unknown setting"));
        String clean = value == null ? "" : value.trim();
        validate(key, clean);

        String old = setting.getSettingValue();
        if (old.equals(clean)) {
            throw new IllegalArgumentException("Nothing was changed");
        }

        Long adminId = staff.findByEmail(adminEmail).orElseThrow().getId();
        setting.setSettingValue(clean);
        setting.setUpdatedBy(adminId);
        settings.save(setting);
        auditService.logCurrentUser(AuditAction.SETTING_CHANGED,
                "Setting " + key + ": " + old + " -> " + clean);
    }

    private void validate(String key, String value) {
        if (key.equals("replacement_fee_bhd")) {
            try {
                BigDecimal fee = new BigDecimal(value);
                if (fee.signum() <= 0 || fee.compareTo(new BigDecimal("1000")) > 0 || fee.scale() > 3) {
                    throw new IllegalArgumentException("Fee must be between 0.001 and 1000 BHD (up to 3 decimals)");
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Fee must be a number");
            }
            return;
        }
        int[] limit = LIMITS.get(key);
        if (limit == null) {
            throw new IllegalArgumentException("This setting cannot be edited");
        }
        try {
            int number = Integer.parseInt(value);
            if (number < limit[0] || number > limit[1]) {
                throw new IllegalArgumentException(
                        "Value must be between " + limit[0] + " and " + limit[1]);
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Value must be a whole number");
        }
    }
}