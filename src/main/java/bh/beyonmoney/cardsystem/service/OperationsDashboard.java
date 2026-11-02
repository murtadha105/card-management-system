package bh.beyonmoney.cardsystem.service;

import java.util.List;

/**
 * Everything the Operations dashboard shows. Only counts, durations and totals: no customer name,
 * no card number and no request number leave this object.
 */
public record OperationsDashboard(
        String periodCode,
        String periodLabel,
        int opened,
        String openedChange,
        int resolved,
        String resolutionRate,
        String avgResponseCards,
        int responseTargetHours,
        boolean responseOnTarget,
        int overdue,
        int overdueHours,
        String overdueSplit,
        List<DayBar> days,
        String chartLabel,
        boolean compactChart,
        int axisMax,
        int totalAuto,
        int totalHeld,
        int totalLost,
        List<RuleCount> blockedByRule,
        int refundsExecuted,
        String refundsTotal,
        List<Row> teams,
        List<Row> types) {

    /** One bar of the "cases per day" chart, split by problem type. */
    public record DayBar(String day, String weekday, String date, int autoBlocked, int heldPayment,
                         int lostStolen, int total, boolean today) { }

    public record RuleCount(String label, int count) { }

    /** One line of a table: the team, or the problem type. */
    public record Row(String name, String open, String resolved, String rejected,
                      String avgResponse, String avgResolution, String overdue, boolean overdueAny) { }
}
