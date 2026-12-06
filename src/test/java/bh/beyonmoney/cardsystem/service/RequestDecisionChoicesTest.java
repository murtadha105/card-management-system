package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The employee can only do what the request asks for: an unblock request is unblocked, a close-and-replace request is
 * closed and replaced. The screen shows only that choice, and the service refuses any other choice that is sent anyway.
 * The one exception: an unblock request for a card that expired can only continue as a replacement.
 */
class RequestDecisionChoicesTest {

    private CardRepository cards;
    private RequestService service;
    private CardRequest request;
    private WalletRepository wallets;

    private void build(RequestType type, CardStatus cardStatus, LocalDate expiry) {
        CardRequestRepository requests = mock(CardRequestRepository.class);
        cards = mock(CardRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        wallets = mock(WalletRepository.class);
        SettingsService settings = mock(SettingsService.class);
        when(settings.decimalValue(anyString(), any())).thenReturn(new BigDecimal("5.500"));
        CardNumberGenerator numbers = mock(CardNumberGenerator.class);
        when(numbers.nextLast4(any())).thenReturn("2002");
        service = new RequestService(requests, mock(ChatSessionRepository.class), cards, staff,
                mock(AuditService.class), mock(CustomerRepository.class), wallets, mock(CardTransactionRepository.class),
                settings, numbers, mock(RequestHistoryService.class), mock(HeldPaymentRepository.class),
                mock(HeldPaymentService.class));

        StaffAccount khalid = mock(StaffAccount.class);
        when(khalid.getId()).thenReturn(uid(1));
        when(staff.findByEmail("khalid@x")).thenReturn(Optional.of(khalid));

        Card card = mock(Card.class);
        when(card.getId()).thenReturn(uid(10));
        when(card.getWalletId()).thenReturn(uid(11));
        when(card.getCustomerId()).thenReturn(uid(12));
        when(card.getStatus()).thenReturn(cardStatus);
        when(card.getExpiryDate()).thenReturn(expiry);
        when(card.getCardRef()).thenReturn("CRD-1");
        when(card.getFirst6()).thenReturn("412345");
        when(card.getCardType()).thenReturn(CardType.PHYSICAL);
        when(card.getDailyAtmLimit()).thenReturn(new BigDecimal("500"));
        when(cards.findById(uid(10))).thenReturn(Optional.of(card));
        when(cards.changeStatus(any(), anyString(), anyString())).thenReturn(1);
        when(cards.reactivate(any(), anyString(), any())).thenReturn(1);
        when(cards.markReplaced(any(), any())).thenReturn(1);
        when(cards.saveAndFlush(any())).thenReturn(
                new Card(uid(12), uid(11), "412345", "2002", CardType.PHYSICAL, new BigDecimal("500"), LocalDate.now()));

        Wallet wallet = mock(Wallet.class);
        when(wallet.getId()).thenReturn(uid(11));
        when(wallet.getBalance()).thenReturn(new BigDecimal("100.000"));
        when(wallets.findById(uid(11))).thenReturn(Optional.of(wallet));
        when(wallets.charge(any(), any())).thenReturn(1);

        request = mock(CardRequest.class);
        when(request.getId()).thenReturn(uid(7));
        when(request.getRequestNo()).thenReturn("REQ-1");
        when(request.getOwnerTeam()).thenReturn(RequestTeam.CARDS_TEAM);
        when(request.getStatus()).thenReturn(RequestStatus.IN_REVIEW);
        when(request.getRequestType()).thenReturn(type);
        when(request.getCardId()).thenReturn(uid(10));
        when(request.getReasonCategory()).thenReturn(type == RequestType.CLOSE_REPLACE ? ReplaceReason.LOST : null);
        when(requests.findByRequestNo("REQ-1")).thenReturn(Optional.of(request));
        when(requests.decide(any(), any(), any(), any(), any(), any())).thenReturn(1);
    }

    private String execute(String action) {
        return service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", action, "LOST", null);
    }

    private void assertRefusedAndNothingChanged(String action) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> execute(action));
        assertTrue(e.getMessage().contains("does not match"), e.getMessage());
        verify(cards, never()).reactivate(any(), anyString(), any());
        verify(cards, never()).changeStatus(any(), anyString(), anyString());
        verify(cards, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("A close-and-replace request on a PIN-blocked card cannot be decided as Unblock")
    void replaceRequestCannotBeUnblocked() {
        build(RequestType.CLOSE_REPLACE, CardStatus.BLOCKED_PIN, LocalDate.now().plusYears(1));

        assertRefusedAndNothingChanged("UNBLOCK");
    }

    @Test
    @DisplayName("A close-and-replace request cannot be decided as Close only")
    void replaceRequestCannotBeCloseOnly() {
        build(RequestType.CLOSE_REPLACE, CardStatus.BLOCKED_PIN, LocalDate.now().plusYears(1));

        assertRefusedAndNothingChanged("CLOSE_ONLY");
    }

    @Test
    @DisplayName("An unblock request can be decided as Close and replace while the card is valid")
    void unblockRequestCanBeReplacedWhileValid() {
        build(RequestType.UNBLOCK, CardStatus.BLOCKED_PIN, LocalDate.now().plusYears(1));

        execute("CLOSE_REPLACE");

        verify(cards).saveAndFlush(any());
    }

    @Test
    @DisplayName("An unblock request cannot be decided as Close only")
    void unblockRequestCannotBeCloseOnly() {
        build(RequestType.UNBLOCK, CardStatus.BLOCKED_PIN, LocalDate.now().plusYears(1));

        assertRefusedAndNothingChanged("CLOSE_ONLY");
    }

    @Test
    @DisplayName("An unblock request is unblocked, with or without the choice sent")
    void unblockRequestIsUnblocked() {
        build(RequestType.UNBLOCK, CardStatus.BLOCKED_PIN, LocalDate.now().plusYears(1));

        execute("UNBLOCK");

        verify(cards).reactivate(any(), anyString(), any());
    }

    @Test
    @DisplayName("A close-and-replace request is closed and replaced, with or without the choice sent")
    void replaceRequestIsReplaced() {
        build(RequestType.CLOSE_REPLACE, CardStatus.BLOCKED_PIN, LocalDate.now().plusYears(1));

        execute("CLOSE_REPLACE");

        verify(cards).saveAndFlush(any());
    }

    @Test
    @DisplayName("Replacing from an unblock request ignores any reason sent and charges the normal fee")
    void replaceFromUnblockChargesNormalFeeWhateverReasonIsSent() {
        build(RequestType.UNBLOCK, CardStatus.BLOCKED_PIN, LocalDate.now().plusYears(1));

        service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", "FRAUD", null);

        verify(wallets).charge(any(), org.mockito.ArgumentMatchers.eq(new BigDecimal("5.500")));
    }

    @Test
    @DisplayName("Replacing a fraud-blocked card from an unblock request is free")
    void replaceFromUnblockOnFraudBlockedCardIsFree() {
        build(RequestType.UNBLOCK, CardStatus.BLOCKED_FRAUD, LocalDate.now().plusYears(1));

        service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", "LOST", null);

        verify(wallets, never()).charge(any(), any());
        verify(cards).saveAndFlush(any());
    }

    @Test
    @DisplayName("A replace request with no reason cannot be executed, and the employee cannot supply one (even Fraud)")
    void replaceRequestWithoutReasonIsRefused() {
        build(RequestType.CLOSE_REPLACE, CardStatus.BLOCKED_PIN, LocalDate.now().plusYears(1));
        when(request.getReasonCategory()).thenReturn(null);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", "FRAUD", null));
        assertTrue(e.getMessage().contains("no reason"), e.getMessage());
        verify(cards, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("A replacement is refused when the card became active while the request waited (nothing changes)")
    void replaceOnAnActiveCardIsRefused() {
        build(RequestType.CLOSE_REPLACE, CardStatus.ACTIVE, LocalDate.now().plusYears(1));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> execute("CLOSE_REPLACE"));

        assertTrue(e.getMessage().contains("active again"), e.getMessage());
        verify(cards, never()).changeStatus(any(), anyString(), anyString());
        verify(cards, never()).saveAndFlush(any());
        verify(cards, never()).markReplaced(any(), any());
        verify(wallets, never()).charge(any(), any());
    }

    @Test
    @DisplayName("An unblock request for an expired card can continue as Close and replace")
    void expiredCardCanBeReplacedFromAnUnblockRequest() {
        build(RequestType.UNBLOCK, CardStatus.BLOCKED_PIN, LocalDate.now().minusMonths(1));

        execute("CLOSE_REPLACE");

        verify(cards).saveAndFlush(any());
    }
}
