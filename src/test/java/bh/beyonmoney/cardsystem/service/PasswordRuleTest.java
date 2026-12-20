package bh.beyonmoney.cardsystem.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The password rule of the set-password page (FR2): a weak password is refused before the link is used. */
class PasswordRuleTest {

    private static final String RULE =
            "Password needs 8+ characters with upper and lower case letters, a number and a symbol";

    /** Every collaborator is null: a refused password must not reach any of them. */
    private final StaffManagementService service = new StaffManagementService(null, null, null, null);

    @Test
    @DisplayName("A password that is short or lacks a kind of character is refused")
    void weakPasswordsAreRefused() {
        for (String weak : new String[]{"Ab1!xyz", "abcdef1!", "ABCDEF1!", "Abcdefg!", "Abcdefg1"}) {
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                    () -> service.setPassword("token", weak, weak), weak);
            assertEquals(RULE, refused.getMessage(), weak);
        }
    }
}
