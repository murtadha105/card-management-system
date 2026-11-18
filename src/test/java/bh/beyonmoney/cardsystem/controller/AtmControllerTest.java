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
}
