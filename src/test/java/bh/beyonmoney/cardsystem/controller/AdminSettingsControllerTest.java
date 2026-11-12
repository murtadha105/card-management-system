package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.SettingsService;
import bh.beyonmoney.cardsystem.staff.RuleCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A wrong value in the admin settings form shows a clear message on the page, not an error page. */
class AdminSettingsControllerTest {

    private SettingsService settings;
    private AdminSettingsController controller;
    private Authentication admin;
    private RedirectAttributesModelMap redirect;

    @BeforeEach
    void build() {
        settings = mock(SettingsService.class);
        controller = new AdminSettingsController(settings);
        admin = mock(Authentication.class);
        when(admin.getName()).thenReturn("admin@x");
        redirect = new RedirectAttributesModelMap();
    }

    @Test
    @DisplayName("Letters in the attempt limit give a message that names the field, and nothing is saved")
    void lettersInTheAttemptLimit() {
        String page = controller.saveRule("R1", "true", "abc", "60", admin, redirect);

        assertEquals("redirect:/admin/settings", page);
        assertTrue(redirect.getFlashAttributes().get("error").toString().startsWith("Attempt limit must be a whole number"));
        verify(settings, never()).updateRule(any(), anyBoolean(), anyInt(), anyInt(), anyString());
    }

    @Test
    @DisplayName("A missing time window gives a message, an unknown rule gives a message")
    void missingValueAndUnknownRule() {
        controller.saveRule("R1", "true", "3", null, admin, redirect);
        assertTrue(redirect.getFlashAttributes().get("error").toString().startsWith("Time window must be a whole number"));

        RedirectAttributesModelMap other = new RedirectAttributesModelMap();
        controller.saveRule("R99", "true", "3", "60", admin, other);
        assertEquals("Unknown rule", other.getFlashAttributes().get("error"));
        verify(settings, never()).updateRule(any(), anyBoolean(), anyInt(), anyInt(), anyString());
    }

    @Test
    @DisplayName("Good values are saved, and a checkbox that is not ticked means inactive")
    void goodValuesAreSaved() {
        controller.saveRule("R1", "false", " 3 ", "60", admin, redirect);

        verify(settings).updateRule(eq(RuleCode.R1), eq(false), eq(3), eq(60), eq("admin@x"));
        assertEquals("Rule R1 updated", redirect.getFlashAttributes().get("success"));
        assertFalse(redirect.getFlashAttributes().containsKey("error"));
    }
}
