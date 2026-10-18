
package bh.beyonmoney.cardsystem.staff;

import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.time.LocalDateTime;

public enum Role {

    //roles
    SUPPORT_AGENT,
    CARDS_TEAM,
    FRAUD_MANAGER,
    OPERATIONS_MANAGER,
    SYSTEM_ADMIN

}
