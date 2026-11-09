package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import static bh.beyonmoney.cardsystem.TestIds.uid;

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
        CardTransaction t = CardTransaction.heldPurchase(uid(11), new BigDecimal("85.750"), "Noon Online", LocalDateTime.now());
        set(t, "id", uid(500));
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
        when(wallets.credit(any(), any())).thenReturn(1);
        Card card = mock(Card.class);
        when(card.getWalletId()).thenReturn(uid(22));
        when(cards.findById(uid(11))).thenReturn(Optional.of(card));
        HeldPayment h = mock(HeldPayment.class);
        when(h.getId()).thenReturn(uid(9));
        when(h.getTransactionId()).thenReturn(uid(500));
        when(held.findById(uid(9))).thenReturn(Optional.of(h));
        when(tx.findById(uid(500))).thenReturn(Optional.of(payment()));
        when(tx.save(any())).thenAnswer(i -> {
            CardTransaction t = i.getArgument(0);
            set(t, "id", uid(777));
            return t;
        });
        when(held.markRefunded(uid(9))).thenReturn(1);
        HeldPaymentService service = new HeldPaymentService(held, tx, cards, wallets, mock(SettingsService.class), mock(AuditService.class));

        BigDecimal amount = service.refund(uid(9));

        verify(wallets).credit(uid(22), new BigDecimal("85.750"));
        verify(held).linkRefund(uid(9), uid(777));
        verify(tx).changeStatus(uid(500), "NEEDS_REVIEW", "REFUNDED");
        assertEquals(0, new BigDecimal("85.750").compareTo(amount));
    }

    @Test
    @DisplayName("Refund twice (0 rows updated): refused and no money moves")
    void refundTwiceIsRefused() throws Exception {
        HeldPaymentRepository held = mock(HeldPaymentRepository.class);
        WalletRepository wallets = mock(WalletRepository.class);
        HeldPayment h = mock(HeldPayment.class);
        when(h.getId()).thenReturn(uid(9));
        when(h.getTransactionId()).thenReturn(uid(500));
        when(held.findById(uid(9))).thenReturn(Optional.of(h));
        when(held.markRefunded(uid(9))).thenReturn(0);
        HeldPaymentService service = new HeldPaymentService(held, mock(CardTransactionRepository.class), mock(CardRepository.class),
                wallets, mock(SettingsService.class), mock(AuditService.class));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.refund(uid(9)));

        assertTrue(e.getMessage().contains("not waiting for a refund"));
        verify(wallets, never()).credit(any(), any());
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
        when(agent.getId()).thenReturn(uid(5));
        when(staffRepo.findByEmail("agent@x")).thenReturn(Optional.of(agent));

        chat = mock(ChatSession.class);
        when(chat.getStatus()).thenReturn(ChatStatus.ACTIVE);
        when(chat.isRecordFound()).thenReturn(true);
        when(chat.getAgentId()).thenReturn(uid(5));
        when(chat.getCustomerId()).thenReturn(uid(33));
        when(chat.getId()).thenReturn(uid(44));
        when(chats.findByChatNumber("CHT-1")).thenReturn(Optional.of(chat));

        card = mock(Card.class);
        when(card.getId()).thenReturn(uid(11));
        when(card.getCustomerId()).thenReturn(uid(33));
        when(cards.findById(uid(11))).thenReturn(Optional.of(card));
        when(tx.findByTxReference("TXN-1")).thenReturn(Optional.of(payment()));

        heldPayment = mock(HeldPayment.class);
        when(heldPayment.getId()).thenReturn(uid(9));
        when(heldPayment.getStatus()).thenReturn(HeldPaymentStatus.NEEDS_REVIEW);
        when(held.findByTransactionId(uid(500))).thenReturn(Optional.of(heldPayment));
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
        assertEquals(uid(9), created.getHeldPaymentId());
        assertEquals(uid(5), created.getCreatedBy());
        assertEquals(uid(11), created.getCardId());
        assertEquals(uid(33), created.getCustomerId());
    }

    @Test
    @DisplayName("createRefund: the history and the audit log are written")
    void createRefundWritesHistoryAndAudit() {
        rs.createRefund("CHT-1", "agent@x", "TXN-1", "Customer says the merchant never got it");

        verify(history).record(any(), isNull(), eq(RequestStatus.PENDING), eq(uid(5)), contains("CHT-1"));
        verify(audit).logAs(eq(agent), eq(AuditAction.REQUEST_CREATED), contains("REFUND"),
                argThat(ctx -> uid(33).equals(ctx.customerId()) && uid(11).equals(ctx.cardId())
                        && uid(44).equals(ctx.chatId())));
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
        when(card.getCustomerId()).thenReturn(uid(99));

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
        when(chat.getAgentId()).thenReturn(uid(6));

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
        when(cardsStaff.getId()).thenReturn(uid(8));
        when(staffRepo.findByEmail("cards@x")).thenReturn(Optional.of(cardsStaff));
        return cardsStaff;
    }

    private CardRequest refundRequest() {
        CardRequest r = mock(CardRequest.class);
        when(r.getRequestType()).thenReturn(RequestType.REFUND);
        when(r.getOwnerTeam()).thenReturn(RequestTeam.CARDS_TEAM);
        when(r.getHeldPaymentId()).thenReturn(uid(9));
        when(r.getId()).thenReturn(uid(1));
        when(r.getRequestNo()).thenReturn("REQ-1");
        when(r.getCardId()).thenReturn(uid(11));
        when(requests.findByRequestNo("REQ-1")).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    @DisplayName("Execute refund: request closed, held payment refunded once, history and audit written")
    void executeRefundClosesTheRequest() {
        StaffAccount cardsStaff = cardsEmployee();
        refundRequest();
        when(requests.decide(eq(uid(1)), eq(uid(8)), eq(RequestStatus.IN_REVIEW), eq(RequestStatus.EXECUTED), anyString(), any())).thenReturn(1);
        when(heldService.refund(uid(9))).thenReturn(new BigDecimal("85.750"));

        String done = rs.execute("REQ-1", RequestTeam.CARDS_TEAM, "cards@x", null, null);

        verify(heldService).refund(uid(9));
        verify(history).record(eq(uid(1)), eq(RequestStatus.IN_REVIEW), eq(RequestStatus.EXECUTED), eq(uid(8)), contains("85.750"));
        verify(audit).logAs(eq(cardsStaff), eq(AuditAction.REQUEST_EXECUTED), contains("85.750"), any(AuditContext.class));
        assertTrue(done.contains("85.750"));
        assertTrue(done.contains("REQ-1"));
    }

    @Test
    @DisplayName("Execute when the request is not open for this employee (0 rows): refused and nothing is refunded")
    void executeWithoutOpeningFirstIsRefused() {
        cardsEmployee();
        refundRequest();
        when(requests.decide(eq(uid(1)), eq(uid(8)), any(), any(), anyString(), any())).thenReturn(0);
        reset(heldService);

        String message = refusedWith(() -> rs.execute("REQ-1", RequestTeam.CARDS_TEAM, "cards@x", null, null));

        verify(heldService, never()).refund(any());
        assertTrue(message.contains("open this request first"));
    }

    @Test
    @DisplayName("If the refund itself is refused, the error reaches the employee (the transaction rolls the request back)")
    void refundRefusedByTheServiceReachesTheEmployee() {
        cardsEmployee();
        refundRequest();
        when(requests.decide(eq(uid(1)), eq(uid(8)), any(), any(), anyString(), any())).thenReturn(1);
        when(heldService.refund(uid(9))).thenThrow(new IllegalArgumentException("This payment is not waiting for a refund"));

        String message = refusedWith(() -> rs.execute("REQ-1", RequestTeam.CARDS_TEAM, "cards@x", null, null));

        assertTrue(message.contains("not waiting"));
    }
}
