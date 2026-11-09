package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Operations dashboard: figures, periods and chart */
class OperationsServiceTest {
    private static final java.util.List<org.junit.jupiter.api.function.Executable> RESULTS = new java.util.ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    static LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 12, 0);
    static List<CardRequest> all = new ArrayList<>();
    static List<RequestStatusHistory> reviews = new ArrayList<>();

    static CardRequest req(UUID id, RequestType type, RequestTeam team, RequestStatus status, LocalDateTime created,
                           LocalDateTime reviewed, LocalDateTime decided, UUID heldId) {
        CardRequest r = mock(CardRequest.class);
        when(r.getId()).thenReturn(id); when(r.getRequestType()).thenReturn(type); when(r.getOwnerTeam()).thenReturn(team);
        when(r.getStatus()).thenReturn(status); when(r.getCreatedAt()).thenReturn(created); when(r.getDecidedAt()).thenReturn(decided);
        when(r.getHeldPaymentId()).thenReturn(heldId);
        if (reviewed != null) {
            RequestStatusHistory h = mock(RequestStatusHistory.class);
            when(h.getRequestId()).thenReturn(id); when(h.getChangedAt()).thenReturn(reviewed);
            reviews.add(h);
        }
        all.add(r);
        return r;
    }

    static OperationsService build() {
        CardRequestRepository requests = mock(CardRequestRepository.class);
        when(requests.findByCreatedAtGreaterThanEqual(any())).thenAnswer(i -> all.stream().filter(r -> !r.getCreatedAt().isBefore(i.getArgument(0))).toList());
        when(requests.findByStatusIn(any())).thenAnswer(i -> { Collection<RequestStatus> s = i.getArgument(0); return all.stream().filter(r -> s.contains(r.getStatus())).toList(); });
        RequestStatusHistoryRepository history = mock(RequestStatusHistoryRepository.class);
        when(history.findByRequestIdInAndNewStatus(any(), eq(RequestStatus.IN_REVIEW))).thenAnswer(i -> {
            Collection<UUID> ids = i.getArgument(0); return reviews.stream().filter(h -> ids.contains(h.getRequestId())).toList(); });

        BlockEventRepository blocks = mock(BlockEventRepository.class);
        BlockEvent r1 = mock(BlockEvent.class); when(r1.getRuleCode()).thenReturn(RuleCode.R1);
        BlockEvent r1b = mock(BlockEvent.class); when(r1b.getRuleCode()).thenReturn(RuleCode.R1);
        BlockEvent r2 = mock(BlockEvent.class); when(r2.getRuleCode()).thenReturn(RuleCode.R2);
        when(blocks.findByBlockedAtGreaterThanEqual(any())).thenReturn(List.of(r1, r1b, r2));

        AuditLogRepository audit = mock(AuditLogRepository.class);
        when(audit.countByActionAndCreatedAtGreaterThanEqual(eq("CARD_FROZEN"), any())).thenReturn(14L);

        RuleSettingRepository rules = mock(RuleSettingRepository.class);
        RuleSetting s1 = mock(RuleSetting.class); when(s1.getAttemptLimit()).thenReturn(3); when(s1.getWindowMinutes()).thenReturn(60);
        RuleSetting s2 = mock(RuleSetting.class); when(s2.getAttemptLimit()).thenReturn(3); when(s2.getWindowMinutes()).thenReturn(5);
        RuleSetting s3 = mock(RuleSetting.class); when(s3.getAttemptLimit()).thenReturn(2); when(s3.getWindowMinutes()).thenReturn(30); when(s3.getAmountPercent()).thenReturn(new BigDecimal("80.00"));
        when(rules.findByRuleCode(RuleCode.R1)).thenReturn(Optional.of(s1)); when(rules.findByRuleCode(RuleCode.R2)).thenReturn(Optional.of(s2)); when(rules.findByRuleCode(RuleCode.R3)).thenReturn(Optional.of(s3));

        HeldPaymentRepository held = mock(HeldPaymentRepository.class);
        HeldPayment hp = mock(HeldPayment.class); when(hp.getTransactionId()).thenReturn(uid(500));
        when(held.findById(uid(9))).thenReturn(Optional.of(hp));
        CardTransactionRepository tx = mock(CardTransactionRepository.class);
        when(tx.findById(uid(500))).thenReturn(Optional.of(CardTransaction.heldPurchase(uid(11), new BigDecimal("85.750"), "Noon Online", NOW)));

        SettingsService settings = mock(SettingsService.class);
        when(settings.intValue("overdue_after_hours", 12)).thenReturn(12); when(settings.intValue("response_target_hours", 4)).thenReturn(4);
        return new OperationsService(requests, history, blocks, audit, rules, held, tx, settings);
    }

    static OperationsDashboard.Row row(List<OperationsDashboard.Row> rows, String name) { return rows.stream().filter(r -> r.name().equals(name)).findFirst().orElseThrow(); }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Operations dashboard: figures, periods and chart")
    void everythingHolds() throws Exception {
        RESULTS.clear();
        LocalDateTime t = NOW;
        req(uid(1), RequestType.UNBLOCK, RequestTeam.CARDS_TEAM, RequestStatus.EXECUTED, t.minusDays(1).withHour(10), t.minusDays(1).withHour(11), t.minusDays(1).withHour(13), null);
        req(uid(2), RequestType.CLOSE_REPLACE, RequestTeam.CARDS_TEAM, RequestStatus.PENDING, t.minusDays(1).withHour(20), null, null, null);
        req(uid(3), RequestType.UNBLOCK, RequestTeam.FRAUD_MANAGER, RequestStatus.IN_REVIEW, t.withHour(8), t.withHour(9), null, null);
        req(uid(4), RequestType.REFUND, RequestTeam.CARDS_TEAM, RequestStatus.EXECUTED, t.minusDays(3).withHour(10), t.minusDays(3).withHour(10).withMinute(30), t.minusDays(3).withHour(12), uid(9));
        req(uid(5), RequestType.CLOSE_REPLACE, RequestTeam.FRAUD_MANAGER, RequestStatus.REJECTED, t.minusDays(5).withHour(9), t.minusDays(5).withHour(9).withMinute(20), t.minusDays(5).withHour(10), null);
        req(uid(6), RequestType.UNBLOCK, RequestTeam.CARDS_TEAM, RequestStatus.EXECUTED, t.minusDays(11).withHour(10), null, t.minusDays(11).withHour(12), null);
        req(uid(7), RequestType.UNBLOCK, RequestTeam.CARDS_TEAM, RequestStatus.EXECUTED, t.minusDays(9).withHour(10), null, t.minusDays(9).withHour(12), null);
        req(uid(8), RequestType.CLOSE_REPLACE, RequestTeam.CARDS_TEAM, RequestStatus.WAITING_FOR_BALANCE, t.minusDays(13), null, null, null);

        OperationsService s = build();
        OperationsDashboard d = s.dashboard(OperationsPeriod.WEEK, NOW);
        check("cases opened = 5 requests created in the last 7 days", d.opened() == 5);
        check("compared with the previous 7 days (3 cases: 5 vs 3 = +67%)", d.openedChange().equals("+67% vs previous period"));
        check("resolved = 2 executed, rate 40%", d.resolved() == 2 && d.resolutionRate().equals("40% resolution rate"));
        check("Cards average response = (60 + 30) / 2 = 45 m, inside the 4 h target", d.avgResponseCards().equals("45 m") && d.responseOnTarget());
        check("overdue = 1 (the 16 h old pending Cards case); the one waiting for balance and the 4 h old one are not overdue",
                d.overdue() == 1 && d.overdueSplit().equals("1 Cards · 0 Fraud") && d.overdueHours() == 12);

        OperationsDashboard.Row cards = row(d.teams(), "Cards team");
        check("Cards row: open 2 (pending + waiting), resolved 2, rejected 0, overdue 1", cards.open().equals("2") && cards.resolved().equals("2") && cards.rejected().equals("0") && cards.overdue().equals("1") && cards.overdueAny());
        check("Cards row: response 45 m, resolution (180 + 120) / 2 = 2 h 30 m", cards.avgResponse().equals("45 m") && cards.avgResolution().equals("2 h 30 m"));
        OperationsDashboard.Row fraud = row(d.teams(), "Fraud Team Manager");
        check("Fraud row: open 1, resolved 0, rejected 1, response (60 + 20) / 2 = 40 m, resolution 1 h 0 m, no overdue",
                fraud.open().equals("1") && fraud.resolved().equals("0") && fraud.rejected().equals("1") && fraud.avgResponse().equals("40 m") && fraud.avgResolution().equals("1 h 0 m") && !fraud.overdueAny());
        OperationsDashboard.Row freeze = row(d.teams(), "Support (emergency freezes)");
        check("emergency freezes row: 14 from the audit log, under 1 min", freeze.resolved().equals("14") && freeze.avgResponse().equals("under 1 min"));

        check("problem types: Auto-blocked (UNBLOCK) open 1 resolved 1", row(d.types(), "Auto-blocked card").open().equals("1") && row(d.types(), "Auto-blocked card").resolved().equals("1"));
        check("problem types: Held payment (REFUND) resolved 1", row(d.types(), "Held payment").resolved().equals("1"));
        check("problem types: Lost / stolen (CLOSE_REPLACE) open 2, rejected 1", row(d.types(), "Lost / stolen card").open().equals("2") && row(d.types(), "Lost / stolen card").rejected().equals("1"));
        check("refunds executed: 1 for 85.750 BHD", d.refundsExecuted() == 1 && d.refundsTotal().equals("85.750 BHD"));

        check("blocked by rule uses the rule limits in the labels, counts R1 2, R2 1, and hides the retired R3 with no blocks",
                d.blockedByRule().size() == 2
                        && d.blockedByRule().get(0).label().equals("Wrong PIN (3 in 60 min)") && d.blockedByRule().get(0).count() == 2
                        && d.blockedByRule().get(1).label().equals("3 withdrawals in 5 min (R2)") && d.blockedByRule().get(1).count() == 1);

        check("chart has 7 days ending today", d.days().size() == 7 && d.days().get(6).day().equals("2") && d.days().get(0).day().equals("27"));
        OperationsDashboard.DayBar yesterday = d.days().get(5);
        check("chart: yesterday has 1 auto-blocked + 1 lost/stolen; the max is 2", yesterday.autoBlocked() == 1 && yesterday.lostStolen() == 1 && yesterday.total() == 2 && d.axisMax() == 2);
        check("chart: 30 Oct has the refund (held payment)", d.days().get(3).heldPayment() == 1);

        check("chart: legend totals (auto-blocked 2, held payment 1, lost/stolen 2) and the label", d.totalAuto() == 2 && d.totalHeld() == 1 && d.totalLost() == 2 && d.chartLabel().equals("Last 7 days") && !d.compactChart());
        check("chart: only today's bar is marked as today, and the date text is ready for the tooltip", d.days().get(6).today() && !d.days().get(5).today() && d.days().get(6).date().equals("Mon 2 Nov"));
        OperationsDashboard month = s.dashboard(OperationsPeriod.MONTH, NOW);
        check("30 days period: 30 bars, compact chart, label says 30 days", month.days().size() == 30 && month.compactChart() && month.chartLabel().equals("Last 30 days"));
        check("axis top: 0,1,2 -> 2; 3 -> 4; 7 -> 8; 10 -> 10; 11 -> 20; 38 -> 40; 142 -> 200",
                OperationsService.axisMax(0) == 2 && OperationsService.axisMax(1) == 2 && OperationsService.axisMax(2) == 2 && OperationsService.axisMax(3) == 4
                        && OperationsService.axisMax(7) == 8 && OperationsService.axisMax(10) == 10 && OperationsService.axisMax(11) == 20
                        && OperationsService.axisMax(38) == 40 && OperationsService.axisMax(142) == 200);

        OperationsDashboard today = s.dashboard(OperationsPeriod.TODAY, NOW);
        check("today: only the case opened this morning", today.opened() == 1 && today.resolved() == 0);
        OperationsDashboard everything = s.dashboard(OperationsPeriod.ALL, NOW);
        check("all time: 8 cases, no comparison with a previous period", everything.opened() == 8 && everything.openedChange().isEmpty());
        check("unknown period text means the last 7 days", OperationsPeriod.of("nonsense") == OperationsPeriod.WEEK && OperationsPeriod.of("month") == OperationsPeriod.MONTH);

        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
