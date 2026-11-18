package bh.beyonmoney.cardsystem.service;

import java.util.List;

/**
 * Everything one ratings page shows: four numbers, a trend line, the solved / not solved split, a table and a focus
 * note. It holds only aggregated figures and employee names: no customer, card or comment.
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

    /** One side of the split: how many answers (and which share) said "solved" or "not solved". */
    public record Bar(String label, boolean solved, int count, int percent) { }

    /**
     * One line of the table: a service or an employee. solvedPercent is the share of thumbs up; notSolved counts the
     * thumbs down; contact counts the thumbs down whose customer agreed to be contacted.
     */
    public record Row(String name, String detail, int solvedPercent, String responses, String chats, int notSolved,
                      int contact, String change, String changeTone, String status, boolean needsReview,
                      boolean lowSample) { }

    /** The trend line already placed on a drawing of viewWidth x viewHeight. Empty series have no points. */
    public record Trend(int viewWidth, int viewHeight, String currentLine, String previousLine,
                        List<Dot> dots, List<Tick> yTicks, List<Tick> xTicks, int targetY, boolean showTarget) { }

    public record Dot(int x, int y, String title) { }

    /** A label on an axis, at a position (y for the left axis, x for the bottom axis). */
    public record Tick(String label, int position) { }
}
