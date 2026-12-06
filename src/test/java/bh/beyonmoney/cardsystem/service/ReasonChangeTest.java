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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The reason of a replacement comes from the request (the mentor's suggestion) and decides the fee. The Cards
 * employee cannot change it: whatever reason arrives with the decision is ignored, so nobody can lower the fee by hand.
 */
class ReasonChangeTest {

    private CardRequestRepository requests;
    private WalletRepository wallets;
    private AuditService audit;
    private RequestService service;
    private CardRequest request;

    @BeforeEach
    void build() {
        requests = mock(CardRequestRepository.class);
        wallets = mock(WalletRepository.class);
        audit = mock(AuditService.class);
        CardRepository cards = mock(CardRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        SettingsService settings = mock(SettingsService.class);
        when(settings.decimalValue(eq("replacement_fee_bhd"), any())).thenReturn(new BigDecimal("5.500"));
        CardNumberGenerator numbers = mock(CardNumberGenerator.class);
        when(numbers.nextLast4(any())).thenReturn("2002");
        service = new RequestService(requests, mock(ChatSessionRepository.class), cards, staff, audit,
                mock(CustomerRepository.class), wallets, mock(CardTransactionRepository.class), settings, numbers,
                mock(RequestHistoryService.class), mock(HeldPaymentRepository.class), mock(HeldPaymentService.class));

        StaffAccount khalid = mock(StaffAccount.class);
        when(khalid.getId()).thenReturn(uid(1));
        when(staff.findByEmail("khalid@x")).thenReturn(Optional.of(khalid));

        Card card = new Card(uid(10), uid(11), "412345", "1001", CardType.PHYSICAL, new BigDecimal("500"),
                LocalDate.now().plusYears(1));
        // A card is replaced only after it was frozen or blocked (a new Card starts as ACTIVE).
        org.springframework.test.util.ReflectionTestUtils.setField(card, "status", CardStatus.FROZEN);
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
    @DisplayName("A different reason sent with the decision is ignored: the fee still follows the agent's reason")
    void anotherReasonIsIgnored() {
        service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", "FRAUD",
                "The customer reported an attempt to use the card");

        verify(requests, never()).setCategory(any(), any());
        verify(audit, never()).logAs(any(), eq(AuditAction.REQUEST_REASON_CHANGED), anyString(), any());
        verify(wallets, times(1)).charge(any(), eq(new BigDecimal("5.500")));   // lost: the fee is charged once
    }

    @Test
    @DisplayName("Sending the same reason, or none, gives the same result: the agent's reason is used")
    void sameOrNoReasonUsesTheAgentsReason() {
        service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", "LOST", null);

        verify(requests, never()).setCategory(any(), any());
        verify(wallets, times(1)).charge(any(), eq(new BigDecimal("5.500")));
    }

    @Test
    @DisplayName("A request with a fraud reason from the agent is replaced free")
    void fraudReasonFromTheAgentIsFree() {
        when(request.getReasonCategory()).thenReturn(ReplaceReason.FRAUD);

        service.execute("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "CLOSE_REPLACE", null, null);

        verify(wallets, never()).charge(any(), any());
    }
}
