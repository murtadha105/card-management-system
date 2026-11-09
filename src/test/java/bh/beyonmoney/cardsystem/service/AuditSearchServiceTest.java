package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Operations audit search: filters, accounts and system rows */
class AuditSearchServiceTest {
    private static final java.util.List<org.junit.jupiter.api.function.Executable> RESULTS = new java.util.ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    static AuditLogRepository audit; static StaffAccountRepository staff; static CustomerRepository customers; static CardRepository cards;

    static AuditSearchService build() {
        audit = mock(AuditLogRepository.class); staff = mock(StaffAccountRepository.class); customers = mock(CustomerRepository.class); cards = mock(CardRepository.class);
        StaffAccount hussain = mock(StaffAccount.class); when(hussain.getFullName()).thenReturn("Hussain Ali"); when(hussain.getId()).thenReturn(uid(5));
        when(staff.findById(uid(5))).thenReturn(Optional.of(hussain)); when(staff.findAll()).thenReturn(List.of(hussain));
        Customer c = mock(Customer.class); when(c.getId()).thenReturn(uid(33)); when(c.getCustomerRef()).thenReturn("730184926051");
        when(customers.findByCustomerRef("730184926051")).thenReturn(Optional.of(c)); when(customers.findById(uid(33))).thenReturn(Optional.of(c));
        Card card = mock(Card.class); when(card.getId()).thenReturn(uid(44)); when(card.getLast4()).thenReturn("4821");
        when(cards.findByCardRef("CRD-123")).thenReturn(Optional.of(card)); when(cards.findById(uid(44))).thenReturn(Optional.of(card));
        return new AuditSearchService(audit, staff, customers, cards);
    }

    static void returns(List<AuditLog> list) {
        when(audit.search(any(), any(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any())).thenReturn(list);
    }

    static AuditLog entry(UUID staffId, ActorRole role, String action, UUID customerId, UUID cardId) {
        AuditLog e = mock(AuditLog.class);
        when(e.getStaffId()).thenReturn(staffId); when(e.getStaffRole()).thenReturn(role); when(e.getAction()).thenReturn(action);
        when(e.getCustomerId()).thenReturn(customerId); when(e.getCardId()).thenReturn(cardId);
        when(e.getDetails()).thenReturn("Details"); when(e.getCreatedAt()).thenReturn(LocalDateTime.of(2026, 11, 2, 22, 14, 3));
        return e;
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Operations audit search: filters, accounts and system rows")
    void everythingHolds() throws Exception {
        RESULTS.clear();
        LocalDate from = LocalDate.of(2026, 10, 27), to = LocalDate.of(2026, 11, 2);
        AuditSearchService s = build();

        AuditSearchResult r = s.search(to, from, null, null, null);
        check("From after To: notice, no query", !r.notice().isEmpty() && r.rows().isEmpty());
        verify(audit, never()).search(any(), any(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any());

        r = s.search(from, to, null, "NOT_AN_ACTION", null);
        check("unknown action: notice, no query", r.notice().equals("Unknown action.") && r.rows().isEmpty());
        r = s.search(from, to, null, null, "hello");
        check("a text that is neither customer ref nor card ref: notice", r.notice().startsWith("Type a customer reference") && r.rows().isEmpty());
        r = s.search(from, to, null, null, "999999999999");
        check("unknown customer ref: notice, no rows", r.notice().equals("No customer has this reference."));
        r = s.search(from, to, null, null, "CRD-999");
        check("unknown card ref: notice, no rows", r.notice().equals("No card has this reference."));
        verify(audit, never()).search(any(), any(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any());
        check("none of the refused searches reached the database", true);

        AuditLog lookup = entry(uid(5), ActorRole.SUPPORT_AGENT, "CUSTOMER_LOOKUP", uid(33), uid(44));
        AuditLog blocked = entry(null, ActorRole.SYSTEM, "CARD_BLOCKED_AUTO", null, null);
        returns(List.of(lookup, blocked));
        r = s.search(from, to, null, null, "");
        ArgumentCaptor<LocalDateTime> f = ArgumentCaptor.forClass(LocalDateTime.class), t = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<Boolean> allStaff = ArgumentCaptor.forClass(Boolean.class), allActions = ArgumentCaptor.forClass(Boolean.class), allCustomers = ArgumentCaptor.forClass(Boolean.class), allCards = ArgumentCaptor.forClass(Boolean.class);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(audit).search(f.capture(), t.capture(), allStaff.capture(), any(), allActions.capture(), any(), allCustomers.capture(), any(), allCards.capture(), any(), anyBoolean(), page.capture());
        check("no filters: every 'all' switch on", allStaff.getValue() && allActions.getValue() && allCustomers.getValue() && allCards.getValue());
        check("dates: from 27 Oct 00:00 to the start of 3 Nov (the To day is included)", f.getValue().equals(LocalDateTime.of(2026, 10, 27, 0, 0)) && t.getValue().equals(LocalDateTime.of(2026, 11, 3, 0, 0)));
        check("asks for the limit plus one row, to know if the list was cut", page.getValue().getPageSize() == AuditSearchService.LIMIT + 1);

        AuditSearchResult.Row first = r.rows().get(0), second = r.rows().get(1);
        check("row 1: name, role label, action, customer ref and masked card, time and date",
                first.actor().equals("Hussain Ali") && first.role().equals("Support agent") && first.action().equals("CUSTOMER_LOOKUP")
                        && first.customer().equals("730184926051") && first.card().equals("•••• 4821") && first.time().equals("22:14:03") && first.date().equals("Mon 2 Nov"));
        check("row 2: no staff id means System, no customer or card shows a dash, device and IP default to a dash",
                second.actor().equals("System") && second.role().equals("System") && second.customer().equals("—") && second.card().equals("—") && second.device().equals("—") && second.ip().equals("—"));
        check("small result is not marked as cut", !r.cut());

        s = build();
        AuditLog login = entry(uid(5), ActorRole.SUPPORT_AGENT, "LOGIN_SUCCESS", null, null);
        returns(List.of(login));
        s.search(from, to, uid(5), "LOGIN_SUCCESS", "crd-123");
        ArgumentCaptor<UUID> staffId = ArgumentCaptor.forClass(UUID.class), cardId = ArgumentCaptor.forClass(UUID.class);
        ArgumentCaptor<String> action = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Boolean> aS = ArgumentCaptor.forClass(Boolean.class), aA = ArgumentCaptor.forClass(Boolean.class), aC = ArgumentCaptor.forClass(Boolean.class), aK = ArgumentCaptor.forClass(Boolean.class);
        verify(audit).search(any(), any(), aS.capture(), staffId.capture(), aA.capture(), action.capture(), aC.capture(), any(), aK.capture(), cardId.capture(), anyBoolean(), any());
        check("staff + action + card filters: switches off and values passed (the card ref is matched in upper case)",
                !aS.getValue() && uid(5).equals(staffId.getValue()) && !aA.getValue() && action.getValue().equals("LOGIN_SUCCESS") && aC.getValue() && !aK.getValue() && uid(44).equals(cardId.getValue()));

        s = build();
        AuditLog other = entry(uid(5), ActorRole.SUPPORT_AGENT, "X", null, null);
        returns(List.of(other));
        s.search(from, to, null, null, "730184926051");
        ArgumentCaptor<UUID> customerId = ArgumentCaptor.forClass(UUID.class); ArgumentCaptor<Boolean> aCu = ArgumentCaptor.forClass(Boolean.class), aCa = ArgumentCaptor.forClass(Boolean.class);
        verify(audit).search(any(), any(), anyBoolean(), any(), anyBoolean(), any(), aCu.capture(), customerId.capture(), aCa.capture(), any(), anyBoolean(), any());
        check("customer ref filter: customer switch off with its internal id, card switch on", !aCu.getValue() && uid(33).equals(customerId.getValue()) && aCa.getValue());

        s = build();
        List<AuditLog> many = new ArrayList<>();
        for (int i = 0; i < AuditSearchService.LIMIT + 1; i++) many.add(entry(uid(5), ActorRole.SUPPORT_AGENT, "X", null, null));
        returns(many);
        r = s.search(from, to, null, null, null);
        check("201 rows read: 200 shown and the list is marked as cut", r.rows().size() == AuditSearchService.LIMIT && r.cut());

        check("staff options come sorted by name and end with the System choice", s.staffOptions().size() == 2 && s.staffOptions().get(0).name().equals("Hussain Ali")
                && s.staffOptions().get(1).id() == AuditSearchService.SYSTEM && s.staffOptions().get(1).name().startsWith("System"));

        s = build();
        AuditLog automatic = entry(null, ActorRole.SYSTEM, "CARD_BLOCKED_AUTO", null, null);
        returns(List.of(automatic));
        s.search(from, to, AuditSearchService.SYSTEM, null, null);
        ArgumentCaptor<Boolean> sysAll = ArgumentCaptor.forClass(Boolean.class), sysOnly = ArgumentCaptor.forClass(Boolean.class);
        ArgumentCaptor<UUID> sysStaffId = ArgumentCaptor.forClass(UUID.class);
        verify(audit).search(any(), any(), sysAll.capture(), sysStaffId.capture(), anyBoolean(), any(), anyBoolean(), any(), anyBoolean(), any(), sysOnly.capture(), any());
        check("System filter: asks for the lines without a staff member, and not for one account", sysOnly.getValue() && sysAll.getValue() && uid(0).equals(sysStaffId.getValue()));

        check("device names: Chrome on Windows, Edge on Windows, Firefox on Linux, Safari on iOS",
                AuditSearchService.deviceLabel("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36").equals("Chrome on Windows")
                        && AuditSearchService.deviceLabel("Mozilla/5.0 (Windows NT 10.0) AppleWebKit/537.36 Chrome/124.0 Safari/537.36 Edg/124.0").equals("Edge on Windows")
                        && AuditSearchService.deviceLabel("Mozilla/5.0 (X11; Linux x86_64; rv:109.0) Gecko/20100101 Firefox/115.0").equals("Firefox on Linux")
                        && AuditSearchService.deviceLabel("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Version/17.0 Mobile Safari/604.1").equals("Safari on iOS"));
        check("device names: nothing saved gives a dash, an unknown text is cut", AuditSearchService.deviceLabel(null).equals("—") && AuditSearchService.deviceLabel("  ").equals("—")
                && AuditSearchService.deviceLabel("Mozilla/5.0 (KHTML, like Gecko) something very long indeed").endsWith("…"));

        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
