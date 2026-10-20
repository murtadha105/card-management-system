
package bh.beyonmoney.cardsystem.staff;

import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.time.LocalDateTime;

public enum Role {
    SUPPORT_AGENT("Support Agent"),
    CARDS_TEAM("Cards Team"),
    FRAUD_MANAGER("Fraud Team Manager"),
    OPERATIONS_MANAGER("Operations Manager"),
    SYSTEM_ADMIN("System Admin");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
