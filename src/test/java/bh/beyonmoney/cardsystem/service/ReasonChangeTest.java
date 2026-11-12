package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * When the Cards employee changes the reason the agent gave (for example Lost to Stolen, which removes the fee),
 * a written note is required and the change is written to the request history and the audit log.
 */
class ReasonChangeTest {

    private CardRequestRepository requests;
    private WalletRepository wallets;
    private RequestHistoryService history;
    private AuditService audit;
    private RequestService service;
    private CardRequest request;

    @BeforeEach
    void build() {
        requests = mock(CardRequestRepository.class);
        wallets = mock(WalletRepository.class);
        history = mock(RequestHistoryService.class);
        audit = mock(AuditService.class);
        CardRepository cards = mock(CardRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        SettingsService settings = mock(SettingsService.class);
        when(settings.decimalValue(eq("replacement_fee_bhd"), any())).thenReturn(new BigDecimal("5.500"));
        CardNumberGenerator numbers = mock(CardNumberGenerator.class);
        when(numbers.nextLast4(any())).thenReturn("2002");
        service = new RequestService(requests, mock(ChatSessionRepository.class), cards, staff, audit,
                mock(CustomerRepository.class), wallets, mock(CardTransactionRepository.class), settings, numbers,
                history, mock(HeldPaymentRepository.class), mock(HeldPaymentService.class));

        StaffAccount khalid = mock(StaffAccount.class);
        when(khalid.getId()).thenReturn(uid(1));
        when(staff.findByEmail("khalid@x")).thenReturn(Optional.of(khalid));

        Card card = new Card(uid(10), uid(11), "412345", "1001", CardType.PHYSICAL, new BigDecimal("500"),
                LocalDate.now().plusYears(1));
        when(cards.findById(uid(10))).thenReturn(Optional.of(card));
        when(cards.changeStatus(any(), anyString(), anyString())).thenReturn(1);
        when(cards.saveAndFlush(any())).thenReturn(
                new Card(uid(10), uid(11), "412345", "2002", CardType.PHYSICAL, new BigDecimal("500"), LocalDate.now()));
        when(cards.markReplaced(any(), any())).thenReturn(1);

        Wallet wallet = mock(Wallet.class);
        when(wallet.getId()).thenReturn(uid(11));
        when(wallet.getBalance()).thenReturn(new BigDecimal("100.000"));
        when(wallets.findById(uid(11))).thenReturn(Optional.of(wallet));
        when(wallets.charge(any(), any())).thenReturn(1);

        // The agent asked for a replacement because the card was LOST.
        request = mock(CardRequest.class);
        when(request.getId()).thenReturn(uid(7));
        when(request.getRequestNo()).thenReturn("REQ-1");
        when(request.getOwnerTeam()).thenReturn(RequestTeam.CARDS_TEAM);
        when(request.getStatus()).thenReturn(RequestStatus.IN_REVIEW);
        when(request.getRequestType()).thenReturn(RequestType.CLOSE_REPLACE);
        when(request.getCardId()).thenReturn(uid(10));
        when(request.getReasonCategory()).thenReturn(ReplaceReason.LOST);
        when(requests.findByRequestNo("REQ-1")).thenReturn(Optional.of(request));
        when(requests.decide(any(), any(), any(), any(), any(), any())).thenReturn(1);
    }

    @Test
    @DisplayName("Changing Lost to Stolen without a note is refused and nothing is changed")
    void changeWithoutNoteIsRefused() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () ->
                service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", "STOLEN", null));

        assertTrue(e.getMessage().contains("Write a short note"), e.getMessage());
        verify(requests, never()).setCategory(any(), any());
        verify(history, never()).record(any(), any(), any(), any(), any());
        verify(wallets, never()).charge(any(), any());
    }

    @Test
    @DisplayName("A note that is too short does not count")
    void tooShortNoteIsRefused() {
        assertThrows(IllegalArgumentException.class, () ->
                service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", "STOLEN", "ok"));
        verify(requests, never()).setCategory(any(), any());
    }

    @Test
    @DisplayName("With a note, the change and the fee before and after are in the history and the audit log")
    void changeWithNoteIsRecorded() {
        service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", "STOLEN",
                "The customer confirmed by phone that it was stolen");

        verify(requests).setCategory(uid(7), ReplaceReason.STOLEN);
        verify(history).record(eq(uid(7)), eq(RequestStatus.IN_REVIEW), eq(RequestStatus.IN_REVIEW), eq(uid(1)),
                contains("Reason changed from Lost to Stolen (fee 5.500 to 0 BHD)"));
        verify(audit).logAs(any(), eq(AuditAction.REQUEST_REASON_CHANGED),
                contains("confirmed by phone"), any());
        verify(wallets, never()).charge(any(), any());   // stolen: no fee
    }

    @Test
    @DisplayName("Keeping the agent's reason needs no note and writes no change")
    void sameReasonNeedsNoNote() {
        service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", "LOST", null);

        verify(audit, never()).logAs(any(), eq(AuditAction.REQUEST_REASON_CHANGED), anyString(), any());
        verify(requests, never()).setCategory(any(), any());
        verify(wallets, times(1)).charge(any(), eq(new BigDecimal("5.500")));   // lost: the fee is charged once
    }

    @Test
    @DisplayName("Choosing nothing uses the agent's reason with no note")
    void noChoiceUsesTheAgentsReason() {
        service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", null, null);

        verify(audit, never()).logAs(any(), eq(AuditAction.REQUEST_REASON_CHANGED), anyString(), any());
    }
}
