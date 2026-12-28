package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.BlockEventRepository;
import bh.beyonmoney.cardsystem.repository.AuditLogRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.HeldPaymentRepository;
import bh.beyonmoney.cardsystem.repository.RequestStatusHistoryRepository;
import bh.beyonmoney.cardsystem.repository.RuleSettingRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.BlockEvent;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestStatusHistory;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import bh.beyonmoney.cardsystem.staff.RequestType;
import bh.beyonmoney.cardsystem.staff.RuleCode;
import bh.beyonmoney.cardsystem.staff.RuleSetting;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.function.Predicate;

/**
 * The numbers of the Operations dashboard. It only reads and only counts: the Operations Manager sees how
 * the work goes, not who the customers are.
 */
@Service
public class OperationsService {

    private static final List<RequestStatus> OPEN = List.of(
            RequestStatus.PENDING, RequestStatus.IN_REVIEW, RequestStatus.WAITING_FOR_BALANCE);
    /** A request waiting for the customer's wallet is not late because of the team, so it is not "overdue". */
    private static final List<RequestStatus> WORKING = List.of(RequestStatus.PENDING, RequestStatus.IN_REVIEW);

    private final CardRequestRepository requests;
    private final RequestStatusHistoryRepository history;
    private final BlockEventRepository blockEvents;
    private final AuditLogRepository auditLog;
    private final RuleSettingRepository ruleSettings;
    private final HeldPaymentRepository heldPayments;
    private final CardTransactionRepository transactions;
    private final SettingsService settings;

    public OperationsService(CardRequestRepository requests,
                             RequestStatusHistoryRepository history,
                             BlockEventRepository blockEvents,
                             AuditLogRepository auditLog,
                             RuleSettingRepository ruleSettings,
                             HeldPaymentRepository heldPayments,
                             CardTransactionRepository transactions,
                             SettingsService settings) {
        this.requests = requests;
        this.history = history;
        this.blockEvents = blockEvents;
        this.auditLog = auditLog;
        this.ruleSettings = ruleSettings;
        this.heldPayments = heldPayments;
        this.transactions = transactions;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public OperationsDashboard dashboard(OperationsPeriod period) {
        return dashboard(period, LocalDateTime.now());
    }

    /** The clock is a parameter so the numbers can be checked for any moment. */
    @Transactional(readOnly = true)
    public OperationsDashboard dashboard(OperationsPeriod period, LocalDateTime now) {
        LocalDateTime from = period.start(now);
        LocalDateTime previousFrom = period.hasPrevious() ? from.minus(Duration.between(from, now)) : from;
        // The chart shows 7 days, or 30 days when the period is long, always ending today.
        int chartDays = period == OperationsPeriod.MONTH || period == OperationsPeriod.ALL ? 30 : 7;
        LocalDate chartStart = now.toLocalDate().minusDays(chartDays - 1);

        // One query for everything created lately (this period, the one before it and the chart days),
        // and one for the requests that are open now, whatever their age.
        LocalDateTime since = min(previousFrom, chartStart.atStartOfDay());
        Map<UUID, CardRequest> recent = new LinkedHashMap<>();
        requests.findByCreatedAtGreaterThanEqual(since).forEach(r -> recent.put(r.getId(), r));
        List<CardRequest> openNow = requests.findByStatusIn(OPEN);

        List<CardRequest> inPeriod = recent.values().stream().filter(r -> !r.getCreatedAt().isBefore(from)).toList();
        int overdueHours = settings.intValue("overdue_after_hours", 12);
        int targetHours = settings.intValue("response_target_hours", 4);
        LocalDateTime overdueBefore = now.minusHours(overdueHours);

        Map<UUID, LocalDateTime> firstReview = firstReviewTimes(inPeriod);

        // cards
        int opened = inPeriod.size();
        int resolved = (int) inPeriod.stream().filter(r -> r.getStatus() == RequestStatus.EXECUTED).count();
        String openedChange = "";
        if (period.hasPrevious()) {
            long before = recent.values().stream()
                    .filter(r -> !r.getCreatedAt().isBefore(previousFrom) && r.getCreatedAt().isBefore(from)).count();
            if (before > 0) {
                long percent = Math.round((opened - before) * 100.0 / before);
                openedChange = (percent >= 0 ? "+" : "") + percent + "% vs previous period";
            }
        }
        String resolutionRate = opened == 0 ? "No cases yet" : Math.round(resolved * 100.0 / opened) + "% resolution rate";

        OptionalDouble cardsResponse = averageMinutes(inPeriod, r -> r.getOwnerTeam() == RequestTeam.CARDS_TEAM,
                r -> firstReview.get(r.getId()));
        boolean onTarget = cardsResponse.isEmpty() || cardsResponse.getAsDouble() <= targetHours * 60.0;

        List<CardRequest> overdueNow = openNow.stream()
                .filter(r -> WORKING.contains(r.getStatus()) && r.getCreatedAt().isBefore(overdueBefore)).toList();
        long overdueCards = overdueNow.stream().filter(r -> r.getOwnerTeam() == RequestTeam.CARDS_TEAM).count();
        long overdueFraud = overdueNow.size() - overdueCards;

        // tables
        List<OperationsDashboard.Row> teams = new ArrayList<>();
        teams.add(row("Cards team", inPeriod, openNow, overdueBefore, firstReview, r -> r.getOwnerTeam() == RequestTeam.CARDS_TEAM));
        teams.add(row("Fraud Team Manager", inPeriod, openNow, overdueBefore, firstReview, r -> r.getOwnerTeam() == RequestTeam.FRAUD_MANAGER));
        long freezes = auditLog.countByActionAndCreatedAtGreaterThanEqual(AuditAction.CARD_FROZEN.name(), from);
        teams.add(new OperationsDashboard.Row("Support (emergency freezes)", "—", String.valueOf(freezes), "—",
                "under 1 min", "—", "0", false));

        List<OperationsDashboard.Row> types = new ArrayList<>();
        types.add(row("Auto-blocked card", inPeriod, openNow, overdueBefore, firstReview, r -> r.getRequestType() == RequestType.UNBLOCK));
        types.add(row("Held payment", inPeriod, openNow, overdueBefore, firstReview, r -> r.getRequestType() == RequestType.REFUND));
        types.add(row("Lost / stolen card", inPeriod, openNow, overdueBefore, firstReview, r -> r.getRequestType() == RequestType.CLOSE_REPLACE));

        // refunds
        List<CardRequest> refunds = inPeriod.stream()
                .filter(r -> r.getRequestType() == RequestType.REFUND && r.getStatus() == RequestStatus.EXECUTED).toList();
        BigDecimal refundTotal = BigDecimal.ZERO;
        for (CardRequest refund : refunds) {
            if (refund.getHeldPaymentId() == null) {
                continue;
            }
            refundTotal = refundTotal.add(heldPayments.findById(refund.getHeldPaymentId())
                    .flatMap(h -> transactions.findById(h.getTransactionId()))
                    .map(t -> t.getAmount()).orElse(BigDecimal.ZERO));
        }

        List<OperationsDashboard.DayBar> bars = days(recent.values(), chartStart, chartDays, now.toLocalDate());
        int busiestDay = bars.stream().mapToInt(OperationsDashboard.DayBar::total).max().orElse(0);

        return new OperationsDashboard(
                period.getCode(), period.getLabel(),
                opened, openedChange, resolved, resolutionRate,
                format(cardsResponse), targetHours, onTarget,
                overdueNow.size(), overdueHours, overdueCards + " Cards · " + overdueFraud + " Fraud",
                bars, "Last " + chartDays + " days", chartDays > 7, axisMax(busiestDay),
                bars.stream().mapToInt(OperationsDashboard.DayBar::autoBlocked).sum(),
                bars.stream().mapToInt(OperationsDashboard.DayBar::heldPayment).sum(),
                bars.stream().mapToInt(OperationsDashboard.DayBar::lostStolen).sum(),
                blockedByRule(from),
                refunds.size(), refundTotal.setScale(3).toPlainString() + " BHD",
                teams, types);
    }

    /**
     * The requests of the period and their progress as CSV (FR17). Only references, fixed words, times and
     * durations: no customer name, no card number and no free text.
     */
    @Transactional(readOnly = true)
    public String requestsCsv(OperationsPeriod period, LocalDateTime now) {
        List<CardRequest> list = requests.findByCreatedAtGreaterThanEqual(period.start(now)).stream()
                .sorted(Comparator.comparing(CardRequest::getCreatedAt)).toList();
        Map<UUID, LocalDateTime> firstReview = firstReviewTimes(list);
        DateTimeFormatter time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

        StringBuilder csv = new StringBuilder(
                "Request,Type,Team,Status,Created,Response (minutes),Resolution (minutes)\r\n");
        for (CardRequest r : list) {
            boolean closed = r.getStatus() == RequestStatus.EXECUTED || r.getStatus() == RequestStatus.REJECTED;
            csv.append(String.join(",",
                            r.getRequestNo(),
                            r.getRequestType().name(),
                            r.getOwnerTeam().name(),
                            r.getStatus().name(),
                            r.getCreatedAt().format(time),
                            minutesBetween(r.getCreatedAt(), firstReview.get(r.getId())),
                            minutesBetween(r.getCreatedAt(), closed ? r.getDecidedAt() : null)))
                    .append("\r\n");
        }
        return csv.toString();
    }

    /** Empty when the second moment has not happened yet. */
    private String minutesBetween(LocalDateTime from, LocalDateTime to) {
        return to == null ? "" : String.valueOf(Duration.between(from, to).toMinutes());
    }

    private OperationsDashboard.Row row(String name, List<CardRequest> inPeriod, List<CardRequest> openNow,
                                        LocalDateTime overdueBefore, Map<UUID, LocalDateTime> firstReview,
                                        Predicate<CardRequest> group) {
        List<CardRequest> mine = inPeriod.stream().filter(group).toList();
        long open = openNow.stream().filter(group).count();
        long resolved = mine.stream().filter(r -> r.getStatus() == RequestStatus.EXECUTED).count();
        long rejected = mine.stream().filter(r -> r.getStatus() == RequestStatus.REJECTED).count();
        long overdue = openNow.stream().filter(group)
                .filter(r -> WORKING.contains(r.getStatus()) && r.getCreatedAt().isBefore(overdueBefore)).count();

        OptionalDouble response = averageMinutes(mine, r -> true, r -> firstReview.get(r.getId()));
        OptionalDouble resolution = averageMinutes(mine,
                r -> r.getStatus() == RequestStatus.EXECUTED || r.getStatus() == RequestStatus.REJECTED,
                CardRequest::getDecidedAt);
        return new OperationsDashboard.Row(name, String.valueOf(open), String.valueOf(resolved), String.valueOf(rejected),
                format(response), format(resolution), String.valueOf(overdue), overdue > 0);
    }

    /** The first time each request was opened for review: the end of the waiting for a first response. */
    private Map<UUID, LocalDateTime> firstReviewTimes(Collection<CardRequest> list) {
        Map<UUID, LocalDateTime> first = new HashMap<>();
        if (list.isEmpty()) {
            return first;
        }
        List<UUID> ids = list.stream().map(CardRequest::getId).toList();
        for (RequestStatusHistory entry : history.findByRequestIdInAndNewStatus(ids, RequestStatus.IN_REVIEW)) {
            first.merge(entry.getRequestId(), entry.getChangedAt(), (a, b) -> a.isBefore(b) ? a : b);
        }
        return first;
    }

    /** Average minutes from the creation of the requests that pass the filter to the moment given for each one. */
    private OptionalDouble averageMinutes(List<CardRequest> list, Predicate<CardRequest> filter,
                                          java.util.function.Function<CardRequest, LocalDateTime> end) {
        return list.stream()
                .filter(filter)
                .filter(r -> end.apply(r) != null && r.getCreatedAt() != null)
                .mapToDouble(r -> Duration.between(r.getCreatedAt(), end.apply(r)).toSeconds() / 60.0)
                .average();
    }

    private String format(OptionalDouble minutes) {
        if (minutes.isEmpty()) {
            return "—";
        }
        long total = Math.round(minutes.getAsDouble());
        if (total < 1) {
            return "under 1 min";
        }
        return total >= 60 ? (total / 60) + " h " + (total % 60) + " m" : total + " m";
    }
//chart
    private List<OperationsDashboard.DayBar> days(Collection<CardRequest> all, LocalDate start, int count, LocalDate today) {
        DateTimeFormatter full = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
        List<OperationsDashboard.DayBar> bars = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            LocalDate day = start.plusDays(i);
            int auto = countOn(all, day, RequestType.UNBLOCK);
            int held = countOn(all, day, RequestType.REFUND);
            int lost = countOn(all, day, RequestType.CLOSE_REPLACE);
            DayOfWeek weekday = day.getDayOfWeek();
            bars.add(new OperationsDashboard.DayBar(String.valueOf(day.getDayOfMonth()),
                    weekday.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), day.format(full),
                    auto, held, lost, auto + held + lost, day.equals(today)));
        }
        return bars;
    }

    /**
     * The top of the chart: the busiest day rounded up to an even number, so the middle line is a whole number
     * and the tallest bar never touches the top (2, 4, 6, 8, 10, then 20, 30, 40 ...).
     */
    static int axisMax(int busiestDay) {
        if (busiestDay <= 2) {
            return 2;
        }
        if (busiestDay <= 10) {
            return busiestDay + busiestDay % 2;
        }
        int magnitude = (int) Math.pow(10, Math.floor(Math.log10(busiestDay)));
        return (busiestDay + magnitude - 1) / magnitude * magnitude;
    }

    private int countOn(Collection<CardRequest> all, LocalDate day, RequestType type) {
        return (int) all.stream()
                .filter(r -> r.getRequestType() == type && r.getCreatedAt().toLocalDate().equals(day)).count();
    }

    /** Cards blocked by each rule in the period. The labels show the limits the Operations Manager may see. */
    private List<OperationsDashboard.RuleCount> blockedByRule(LocalDateTime from) {
        List<BlockEvent> events = blockEvents.findByBlockedAtGreaterThanEqual(from);
        List<OperationsDashboard.RuleCount> counts = new ArrayList<>();
        for (RuleCode code : RuleCode.values()) {
            int count = (int) events.stream().filter(e -> e.getRuleCode() == code).count();
            // R3 is retired: it appears only for blocks recorded before that.
            if (code == RuleCode.R3 && count == 0) {
                continue;
            }
            counts.add(new OperationsDashboard.RuleCount(ruleLabel(code), count));
        }
        return counts;
    }

    private String ruleLabel(RuleCode code) {
        RuleSetting rule = ruleSettings.findByRuleCode(code).orElse(null);
        if (rule == null) {
            return code.name();
        }
        return switch (code) {
            case R1 -> "Wrong PIN (" + rule.getAttemptLimit() + " in " + rule.getWindowMinutes() + " min)";
            case R2 -> rule.getAttemptLimit() + " withdrawals in " + rule.getWindowMinutes() + " min (R2)";
            case R3 -> "Over " + (rule.getAmountPercent() == null ? "?" : rule.getAmountPercent().stripTrailingZeros().toPlainString())
                    + "% of daily limit in " + rule.getWindowMinutes() + " min (R3)";
        };
    }

    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }
}
