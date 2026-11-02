package bh.beyonmoney.cardsystem.service;

import java.util.List;

/**
 * Everything one ratings page shows: four numbers, a trend line, the star distribution, a table and a focus note.
 * It holds only aggregated figures and employee names: no customer, card or comment.
 */
public record RatingsReport(
        String rangeLabel,
        int days,
        int responses,
        List<Kpi> kpis,
        Trend trend,
        List<Bar> distribution,
        List<Row> rows,
        String focusTitle,
        String focusText) {

    /** One of the four cards at the top. tone: blue, green, amber or red. */
    public record Kpi(String label, String value, String note, String tone) { }

    /** The star distribution: how many ratings (and which share) gave this many stars. */
    public record Bar(int stars, int count, int percent) { }

    /** One line of the table: a service or an employee. */
    public record Row(String name, String detail, String average, String responses, String chats, String csat,
                      int low, String change, String changeTone, String status, boolean needsReview, boolean lowSample) { }

    /** The trend line already placed on a drawing of viewWidth x viewHeight. Empty series have no points. */
    public record Trend(int viewWidth, int viewHeight, String currentLine, String previousLine,
                        List<Dot> dots, List<Tick> yTicks, List<Tick> xTicks, int targetY, boolean showTarget) { }

    public record Dot(int x, int y, String title) { }

    /** A label on an axis, at a position (y for the left axis, x for the bottom axis). */
    public record Tick(String label, int position) { }
}
