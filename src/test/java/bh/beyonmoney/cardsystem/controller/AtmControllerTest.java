package bh.beyonmoney.cardsystem.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bh.beyonmoney.cardsystem.service.AtmResult;
import bh.beyonmoney.cardsystem.service.AtmService;
import bh.beyonmoney.cardsystem.service.BlockRuleService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

/** The ATM page after a withdrawal: the transaction is finished, so the balance is shown and the page starts again */
class AtmControllerTest {
    private static final List<org.junit.jupiter.api.function.Executable> RESULTS = new ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    @Test
    void everythingHolds() {
        AtmService atm = mock(AtmService.class);
        AtmController ctl = new AtmController(atm, mock(BlockRuleService.class));

        // approved: the balance is shown, the card is ejected and the page goes back to "Select card"
        MockHttpSession s1 = new MockHttpSession(); s1.setAttribute("atm.unlockedCard", "C-1");
        RedirectAttributesModelMap r1 = new RedirectAttributesModelMap();
        when(atm.withdraw(eq("C-1"), any())).thenReturn(new AtmResult(true, false, "Approved 100 BHD.", new BigDecimal("850.500")));
        String view = ctl.withdraw("C-1", "100", s1, r1);
        String msg = String.valueOf(r1.getFlashAttributes().get("result"));
        check("an approved withdrawal redirects to the ATM page", view.equals("redirect:/atm"));
        check("the message keeps the approval and shows the balance", msg.contains("Approved 100 BHD") && msg.contains("850.500 BHD"));
        check("the message says the card is ejected", msg.contains("Take your card"));
        check("the card is no longer unlocked", s1.getAttribute("atm.unlockedCard") == null);
        check("the page starts again: no card is selected", !r1.getFlashAttributes().containsKey("selectedCard"));

        // declined: the card stays selected and unlocked so the customer can try another amount
        MockHttpSession s2 = new MockHttpSession(); s2.setAttribute("atm.unlockedCard", "C-1");
        RedirectAttributesModelMap r2 = new RedirectAttributesModelMap();
        when(atm.withdraw(eq("C-1"), any())).thenReturn(new AtmResult(false, false, "Declined: not enough balance.", new BigDecimal("20.000")));
        ctl.withdraw("C-1", "500", s2, r2);
        check("a declined withdrawal keeps the card selected", "C-1".equals(r2.getFlashAttributes().get("selectedCard")));
        check("a declined withdrawal keeps the card unlocked", "C-1".equals(s2.getAttribute("atm.unlockedCard")));
        check("a declined withdrawal shows an error", "Declined: not enough balance.".equals(r2.getFlashAttributes().get("error")));
        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }

    /** The PIN step: a card that was blocked is ejected, and once the PIN is accepted it cannot be entered again. */
    @Test
    void pinStep() {
        List<org.junit.jupiter.api.function.Executable> results = new ArrayList<>();
        AtmService atm = mock(AtmService.class);
        BlockRuleService rules = mock(BlockRuleService.class);
        AtmController ctl = new AtmController(atm, rules);

        // a wrong PIN that does not block: the card stays inserted so the customer can try again
        when(rules.recordPinAttempt("C-1", false)).thenReturn(new bh.beyonmoney.cardsystem.service.PinCheckResult(true, 2, 3, false, "Incorrect PIN."));
        MockHttpSession s1 = new MockHttpSession();
        RedirectAttributesModelMap r1 = new RedirectAttributesModelMap();
        ctl.pin("C-1", false, s1, r1);
        results.add(() -> org.junit.jupiter.api.Assertions.assertEquals("C-1", r1.getFlashAttributes().get("selectedCard"), "a wrong PIN keeps the card selected"));

        // the wrong PIN that blocks the card: the card is ejected and the page starts from "Select card"
        when(rules.recordPinAttempt("C-2", false)).thenReturn(new bh.beyonmoney.cardsystem.service.PinCheckResult(true, 3, 3, true, "Card blocked."));
        MockHttpSession s2 = new MockHttpSession();
        RedirectAttributesModelMap r2 = new RedirectAttributesModelMap();
        ctl.pin("C-2", false, s2, r2);
        results.add(() -> org.junit.jupiter.api.Assertions.assertFalse(r2.getFlashAttributes().containsKey("selectedCard"), "a blocked card is ejected"));
        results.add(() -> org.junit.jupiter.api.Assertions.assertEquals("Card blocked.", r2.getFlashAttributes().get("blockedMessage"), "the blocked message is still shown"));

        // a PIN that was already accepted cannot be entered again, right or wrong, until the card is ejected
        MockHttpSession s3 = new MockHttpSession(); s3.setAttribute("atm.unlockedCard", "C-3");
        RedirectAttributesModelMap r3 = new RedirectAttributesModelMap();
        ctl.pin("C-3", false, s3, r3);
        results.add(() -> org.junit.jupiter.api.Assertions.assertEquals("C-3", s3.getAttribute("atm.unlockedCard"), "the card stays unlocked"));
        results.add(() -> org.junit.jupiter.api.Assertions.assertNotNull(r3.getFlashAttributes().get("error"), "the customer is told the PIN was accepted"));
        results.add(() -> org.mockito.Mockito.verify(rules, org.mockito.Mockito.never()).recordPinAttempt(eq("C-3"), org.mockito.ArgumentMatchers.anyBoolean()));

        org.junit.jupiter.api.Assertions.assertAll(results);
    }
}
