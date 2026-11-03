package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.HeldPaymentRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.HeldPayment;
import bh.beyonmoney.cardsystem.staff.HeldPaymentStatus;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import bh.beyonmoney.cardsystem.staff.RequestType;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Refund by Cards for a held payment that was not returned: the agent asks once, and the Cards team executes it once.
 * The money can never move twice, and a refund request can never overlap with the automatic return.
 */
class RefundTest {

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = CardTransaction.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static CardTransaction payment() throws Exception {
        CardTransaction t = CardTransaction.heldPurchase(11L, new BigDecimal("85.750"), "Noon Online", LocalDateTime.now());
        set(t, "id", 500L);
        set(t, "txReference", "TXN-1");
        return t;
    }

    // ------------------------------------------------------------------ the money side (HeldPaymentService.refund)

    @Test
    @DisplayName("Refund: wallet credited once, a REFUND transaction linked, payment marked REFUNDED, amount returned")
    void refundMovesTheMoneyOnce() throws Exception {
        HeldPaymentRepository held = mock(HeldPaymentRepository.class);
        CardTransactionRepository tx = mock(CardTransactionRepository.class);
        CardRepository cards = mock(CardRepository.class);
        WalletRepository wallets = mock(WalletRepository.class);
        when(wallets.credit(anyLong(), any())).thenReturn(1);
        Card card = mock(Card.class);
        when(card.getWalletId()).thenReturn(22L);
        when(cards.findById(11L)).thenReturn(Optional.of(card));
        HeldPayment h = mock(HeldPayment.class);
        when(h.getId()).thenReturn(9L);
        when(h.getTransactionId()).thenReturn(500L);
        when(held.findById(9L)).thenReturn(Optional.of(h));
        when(tx.findById(500L)).thenReturn(Optional.of(payment()));
        when(tx.save(any())).thenAnswer(i -> {
            CardTransaction t = i.getArgument(0);
            set(t, "id", 777L);
            return t;
        });
        when(held.markRefunded(9L)).thenReturn(1);
        HeldPaymentService service = new HeldPaymentService(held, tx, cards, wallets, mock(SettingsService.class), mock(AuditService.class));

        BigDecimal amount = service.refund(9L);

        verify(wallets).credit(22L, new BigDecimal("85.750"));
        verify(held).linkRefund(9L, 777L);
        verify(tx).changeStatus(500L, "NEEDS_REVIEW", "REFUNDED");
        assertEquals(0, new BigDecimal("85.750").compareTo(amount));
    }

    @Test
    @DisplayName("Refund twice (0 rows updated): refused and no money moves")
    void refundTwiceIsRefused() throws Exception {
        HeldPaymentRepository held = mock(HeldPaymentRepository.class);
        WalletRepository wallets = mock(WalletRepository.class);
        HeldPayment h = mock(HeldPayment.class);
        when(h.getId()).thenReturn(9L);
        when(h.getTransactionId()).thenReturn(500L);
        when(held.findById(9L)).thenReturn(Optional.of(h));
        when(held.markRefunded(9L)).thenReturn(0);
        HeldPaymentService service = new HeldPaymentService(held, mock(CardTransactionRepository.class), mock(CardRepository.class),
                wallets, mock(SettingsService.class), mock(AuditService.class));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.refund(9L));

        assertTrue(e.getMessage().contains("not waiting for a refund"));
        verify(wallets, never()).credit(anyLong(), any());
    }

    // ------------------------------------------------------------------ the request side (RequestService)

    private CardRequestRepository requests;
    private StaffAccountRepository staffRepo;
    private AuditService audit;
    private RequestHistoryService history;
    private HeldPaymentService heldService;
    private RequestService rs;
    private StaffAccount agent;
    private ChatSession chat;
    private Card card;
    private HeldPayment heldPayment;

    @BeforeEach
    void buildRequestService() throws Exception {
        requests = mock(CardRequestRepository.class);
        ChatSessionRepository chats = mock(ChatSessionRepository.class);
        CardRepository cards = mock(CardRepository.class);
        staffRepo = mock(StaffAccountRepository.class);
        audit = mock(AuditService.class);
        CardTransactionRepository tx = mock(CardTransactionRepository.class);
        history = mock(RequestHistoryService.class);
        HeldPaymentRepository held = mock(HeldPaymentRepository.class);
        heldService = mock(HeldPaymentService.class);
        rs = new RequestService(requests, chats, cards, staffRepo, audit, mock(CustomerRepository.class),
                mock(WalletRepository.class), tx, mock(SettingsService.class), mock(CardNumberGenerator.class), history, held, heldService);

        agent = mock(StaffAccount.class);
        when(agent.getId()).thenReturn(5L);
        when(staffRepo.findByEmail("agent@x")).thenReturn(Optional.of(agent));

        chat = mock(ChatSession.class);
        when(chat.getStatus()).thenReturn(ChatStatus.ACTIVE);
        when(chat.isRecordFound()).thenReturn(true);
        when(chat.getAgentId()).thenReturn(5L);
        when(chat.getCustomerId()).thenReturn(33L);
        when(chat.getId()).thenReturn(44L);
        when(chats.findByChatNumber("CHT-1")).thenReturn(Optional.of(chat));

        card = mock(Card.class);
        when(card.getId()).thenReturn(11L);
        when(card.getCustomerId()).thenReturn(33L);
        when(cards.findById(11L)).thenReturn(Optional.of(card));
        when(tx.findByTxReference("TXN-1")).thenReturn(Optional.of(payment()));

        heldPayment = mock(HeldPayment.class);
        when(heldPayment.getId()).thenReturn(9L);
        when(heldPayment.getStatus()).thenReturn(HeldPaymentStatus.NEEDS_REVIEW);
        when(held.findByTransactionId(500L)).thenReturn(Optional.of(heldPayment));
        when(requests.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    private String refusedWith(Runnable action) {
        return assertThrows(IllegalArgumentException.class, action::run).getMessage();
    }

    @Test
    @DisplayName("createRefund: a REFUND request to the Cards team, linked to the held payment, created by the agent")
    void createRefundBuildsTheRequest() {
        CardRequest created = rs.createRefund("CHT-1", "agent@x", "TXN-1", "Customer says the merchant never got it");

        assertEquals(RequestType.REFUND, created.getRequestType());
        assertEquals(RequestTeam.CARDS_TEAM, created.getOwnerTeam());
        assertEquals(Long.valueOf(9L), created.getHeldPaymentId());
        assertEquals(Long.valueOf(5L), created.getCreatedBy());
        assertEquals(Long.valueOf(11L), created.getCardId());
        assertEquals(Long.valueOf(33L), created.getCustomerId());
    }

    @Test
    @DisplayName("createRefund: the history and the audit log are written")
    void createRefundWritesHistoryAndAudit() {
        rs.createRefund("CHT-1", "agent@x", "TXN-1", "Customer says the merchant never got it");

        verify(history).record(any(), isNull(), eq(RequestStatus.PENDING), eq(5L), contains("CHT-1"));
        verify(audit).logAs(eq(agent), eq(AuditAction.REQUEST_CREATED), contains("REFUND"),
                argThat(ctx -> Long.valueOf(33L).equals(ctx.customerId()) && Long.valueOf(11L).equals(ctx.cardId())
                        && Long.valueOf(44L).equals(ctx.chatId())));
    }

    @Test
    @DisplayName("A payment still on HOLD is refused: a refund can never overlap with the automatic return")
    void paymentStillOnHoldIsRefused() {
        when(heldPayment.getStatus()).thenReturn(HeldPaymentStatus.HOLD);

        String message = refusedWith(() -> rs.createRefund("CHT-1", "agent@x", "TXN-1", "Customer says the merchant never got it"));

        assertTrue(message.contains("after the waiting time"));
    }

    @Test
    @DisplayName("A payment already RELEASED (returned automatically) is refused")
    void releasedPaymentIsRefused() {
        when(heldPayment.getStatus()).thenReturn(HeldPaymentStatus.RELEASED);

        assertThrows(IllegalArgumentException.class, () -> rs.createRefund("CHT-1", "agent@x", "TXN-1", "Customer says it never arrived"));
    }

    @Test
    @DisplayName("A reason that is too short is refused")
    void shortReasonIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> rs.createRefund("CHT-1", "agent@x", "TXN-1", "no"));
    }

    @Test
    @DisplayName("A payment of another customer is refused")
    void paymentOfAnotherCustomerIsRefused() {
        when(card.getCustomerId()).thenReturn(99L);

        assertThrows(IllegalArgumentException.class, () -> rs.createRefund("CHT-1", "agent@x", "TXN-1", "Customer says it never arrived"));
    }

    @Test
    @DisplayName("An unknown payment reference is refused")
    void unknownPaymentIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> rs.createRefund("CHT-1", "agent@x", "TXN-X", "Customer says it never arrived"));
    }

    @Test
    @DisplayName("The chat of another agent is refused")
    void chatOfAnotherAgentIsRefused() {
        when(chat.getAgentId()).thenReturn(6L);

        assertThrows(IllegalArgumentException.class, () -> rs.createRefund("CHT-1", "agent@x", "TXN-1", "Customer says it never arrived"));
    }

    @Test
    @DisplayName("A second open refund request for the same card is refused with a clear message")
    void secondOpenRefundRequestIsRefused() {
        when(requests.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));

        String message = refusedWith(() -> rs.createRefund("CHT-1", "agent@x", "TXN-1", "Customer says it never arrived"));

        assertTrue(message.contains("already an open refund request"));
    }

    // ------------------------------------------------------------------ the Cards team executes it

    private StaffAccount cardsEmployee() {
        StaffAccount cardsStaff = mock(StaffAccount.class);
        when(cardsStaff.getId()).thenReturn(8L);
        when(staffRepo.findByEmail("cards@x")).thenReturn(Optional.of(cardsStaff));
        return cardsStaff;
    }

    private CardRequest refundRequest() {
        CardRequest r = mock(CardRequest.class);
        when(r.getRequestType()).thenReturn(RequestType.REFUND);
        when(r.getOwnerTeam()).thenReturn(RequestTeam.CARDS_TEAM);
        when(r.getHeldPaymentId()).thenReturn(9L);
        when(r.getId()).thenReturn(1L);
        when(r.getRequestNo()).thenReturn("REQ-1");
        when(r.getCardId()).thenReturn(11L);
        when(requests.findByRequestNo("REQ-1")).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    @DisplayName("Execute refund: request closed, held payment refunded once, history and audit written")
    void executeRefundClosesTheRequest() {
        StaffAccount cardsStaff = cardsEmployee();
        refundRequest();
        when(requests.decide(eq(1L), eq(8L), eq(RequestStatus.IN_REVIEW), eq(RequestStatus.EXECUTED), anyString(), any())).thenReturn(1);
        when(heldService.refund(9L)).thenReturn(new BigDecimal("85.750"));

        String done = rs.execute("REQ-1", RequestTeam.CARDS_TEAM, "cards@x", null, null);

        verify(heldService).refund(9L);
        verify(history).record(eq(1L), eq(RequestStatus.IN_REVIEW), eq(RequestStatus.EXECUTED), eq(8L), contains("85.750"));
        verify(audit).logAs(eq(cardsStaff), eq(AuditAction.REQUEST_EXECUTED), contains("85.750"), any(AuditContext.class));
        assertTrue(done.contains("85.750"));
        assertTrue(done.contains("REQ-1"));
    }

    @Test
    @DisplayName("Execute when the request is not open for this employee (0 rows): refused and nothing is refunded")
    void executeWithoutOpeningFirstIsRefused() {
        cardsEmployee();
        refundRequest();
        when(requests.decide(eq(1L), eq(8L), any(), any(), anyString(), any())).thenReturn(0);
        reset(heldService);

        String message = refusedWith(() -> rs.execute("REQ-1", RequestTeam.CARDS_TEAM, "cards@x", null, null));

        verify(heldService, never()).refund(anyLong());
        assertTrue(message.contains("open this request first"));
    }

    @Test
    @DisplayName("If the refund itself is refused, the error reaches the employee (the transaction rolls the request back)")
    void refundRefusedByTheServiceReachesTheEmployee() {
        cardsEmployee();
        refundRequest();
        when(requests.decide(eq(1L), eq(8L), any(), any(), anyString(), any())).thenReturn(1);
        when(heldService.refund(9L)).thenThrow(new IllegalArgumentException("This payment is not waiting for a refund"));

        String message = refusedWith(() -> rs.execute("REQ-1", RequestTeam.CARDS_TEAM, "cards@x", null, null));

        assertTrue(message.contains("not waiting"));
    }
}
