package bh.beyonmoney.cardsystem.service;

import java.time.LocalDateTime;

/** The period shown on the Operations dashboard. */
public enum OperationsPeriod {
    TODAY("today", "Today"),
    WEEK("week", "Last 7 days"),
    MONTH("month", "Last 30 days"),
    ALL("all", "All time");

    private final String code;
    private final String label;

    OperationsPeriod(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() { return code; }
    public String getLabel() { return label; }

    /** Unknown or missing text means the last 7 days. */
    public static OperationsPeriod of(String code) {
        for (OperationsPeriod period : values()) {
            if (period.code.equals(code)) {
                return period;
            }
        }
        return WEEK;
    }

    public LocalDateTime start(LocalDateTime now) {
        return switch (this) {
            case TODAY -> now.toLocalDate().atStartOfDay();
            case WEEK -> now.minusDays(7);
            case MONTH -> now.minusDays(30);
            case ALL -> LocalDateTime.of(2000, 1, 1, 0, 0);
        };
    }

    /** True when there is an earlier period of the same length to compare with. */
    public boolean hasPrevious() {
        return this != ALL;
    }
}
