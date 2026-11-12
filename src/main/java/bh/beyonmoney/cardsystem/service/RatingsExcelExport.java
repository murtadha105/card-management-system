package bh.beyonmoney.cardsystem.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xddf.usermodel.PresetColor;
import org.apache.poi.xddf.usermodel.XDDFColor;
import org.apache.poi.xddf.usermodel.XDDFShapeProperties;
import org.apache.poi.xddf.usermodel.XDDFSolidFillProperties;
import org.apache.poi.xddf.usermodel.chart.AxisCrosses;
import org.apache.poi.xddf.usermodel.chart.AxisPosition;
import org.apache.poi.xddf.usermodel.chart.BarDirection;
import org.apache.poi.xddf.usermodel.chart.ChartTypes;
import org.apache.poi.xddf.usermodel.chart.XDDFBarChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFCategoryAxis;
import org.apache.poi.xddf.usermodel.chart.XDDFChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFDataSourcesFactory;
import org.apache.poi.xddf.usermodel.chart.XDDFNumericalDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFValueAxis;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * A ratings report as an Excel workbook: a summary sheet, the table as real numbers, and two charts.
 * Aggregated figures only, like the page: no customer data and no comments.
 * Every text is written as a text cell, so a name that starts with "=" can never run as a formula.
 */
public final class RatingsExcelExport {

    private static final String BLUE = "0047BB";
    private static final String BLUE_SOFT = "EAF1FD";
    private static final String INK = "0F1B33";
    private static final String MUTED = "5B6780";
    private static final String BORDER = "E3E8F0";
    private static final String GREEN = "157F3B";
    private static final String GREEN_SOFT = "E7F6EC";
    private static final String AMBER = "9A5B00";
    private static final String AMBER_SOFT = "FFF4DC";
    private static final String RED = "B42318";
    private static final String RED_SOFT = "FDECEA";

    private RatingsExcelExport() { }

    /**
     * @param title     the heading of the report, for example "Service ratings"
     * @param itemLabel what one line of the table is: "Service" or "Employee"
     * @param filters   the filters chosen on the page, in words
     */
    public static byte[] workbook(String title, String itemLabel, String filters, RatingsReport report) {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles s = new Styles(book);
            XSSFSheet summary = book.createSheet("Summary");
            XSSFSheet details = book.createSheet("Details");
            int starsFirstRow = summary(summary, s, title, filters, report);
            boolean withDetail = report.rows().stream().anyMatch(r -> r.detail() != null && !r.detail().isBlank());
            int averageColumn = details(details, s, itemLabel, withDetail, report.rows());
            if (!report.rows().isEmpty()) {
                XSSFSheet charts = book.createSheet("Charts");
                charts(charts, s, summary, details, itemLabel, starsFirstRow, averageColumn, report);
            }
            book.setActiveSheet(0);
            book.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ sheet 1: summary

    /** Returns the index of the first row of the star table (the chart reads it). */
    private static int summary(XSSFSheet sheet, Styles s, String title, String filters, RatingsReport report) {
        sheet.setDisplayGridlines(false);
        sheet.setColumnWidth(0, 30 * 256);
        sheet.setColumnWidth(1, 18 * 256);
        sheet.setColumnWidth(2, 58 * 256);

        int r = 0;
        XSSFRow head = sheet.createRow(r);
        head.setHeightInPoints(34);
        text(head, 0, "Beyon Money · " + title, s.title);
        text(head, 1, "", s.title);
        text(head, 2, "", s.title);
        sheet.addMergedRegion(new CellRangeAddress(r, r, 0, 2));
        r += 2;

        r = pair(sheet, s, r, "Period", report.rangeLabel() + "  (" + report.days() + " days)");
        r = pair(sheet, s, r, "Filters", filters);
        r = pair(sheet, s, r, "Ratings in this report", String.valueOf(report.responses()));
        r = pair(sheet, s, r, "Exported",
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ENGLISH)));
        r++;

        r = section(sheet, s, r, "Key figures");
        XSSFRow kpiHead = sheet.createRow(r++);
        text(kpiHead, 0, "Figure", s.header);
        text(kpiHead, 1, "Value", s.header);
        text(kpiHead, 2, "Note", s.header);
        for (RatingsReport.Kpi kpi : report.kpis()) {
            XSSFRow row = sheet.createRow(r++);
            row.setHeightInPoints(22);
            text(row, 0, kpi.label(), s.cell);
            text(row, 1, kpi.value(), s.kpiValue(kpi.tone()));
            text(row, 2, kpi.note(), s.note);
        }
        r++;

        if (report.focusTitle() != null && !report.focusTitle().isBlank()) {
            r = section(sheet, s, r, report.focusTitle());
            XSSFRow row = sheet.createRow(r);
            row.setHeightInPoints(34);
            text(row, 0, report.focusText(), s.wrap);
            text(row, 1, "", s.wrap);
            text(row, 2, "", s.wrap);
            sheet.addMergedRegion(new CellRangeAddress(r, r, 0, 2));
            r += 2;
        }

        r = section(sheet, s, r, "Star distribution");
        XSSFRow starHead = sheet.createRow(r++);
        text(starHead, 0, "Stars", s.header);
        text(starHead, 1, "Ratings", s.header);
        text(starHead, 2, "Share of all ratings", s.header);
        int first = r;
        for (RatingsReport.Bar bar : report.distribution()) {
            XSSFRow row = sheet.createRow(r++);
            text(row, 0, bar.stars() + (bar.stars() == 1 ? " star" : " stars"), s.cell);
            number(row, 1, bar.count(), s.integer);
            number(row, 2, bar.percent() / 100.0, s.percentLeft);
        }
        r++;
        text(sheet.createRow(r), 0, "Aggregated figures only. The table is on the Details sheet, the charts on the Charts sheet.",
                s.footnote);
        // Values such as "42" or "81%" are shown as the page shows them; Excel should not flag them.
        sheet.addIgnoredErrors(new CellRangeAddress(0, r, 0, 2),
                org.apache.poi.ss.usermodel.IgnoredErrorType.NUMBER_STORED_AS_TEXT);
        return first;
    }

    private static int pair(XSSFSheet sheet, Styles s, int r, String label, String value) {
        XSSFRow row = sheet.createRow(r);
        text(row, 0, label, s.label);
        text(row, 1, value, s.value);
        sheet.addMergedRegion(new CellRangeAddress(r, r, 1, 2));
        return r + 1;
    }

    private static int section(XSSFSheet sheet, Styles s, int r, String name) {
        XSSFRow row = sheet.createRow(r);
        row.setHeightInPoints(22);
        text(row, 0, name, s.section);
        text(row, 1, "", s.section);
        text(row, 2, "", s.section);
        sheet.addMergedRegion(new CellRangeAddress(r, r, 0, 2));
        return r + 1;
    }

    // ------------------------------------------------------------------ sheet 2: the table

    /** Returns the column that holds the average (the chart reads it). */
    private static int details(XSSFSheet sheet, Styles s, String itemLabel, boolean withDetail,
                               List<RatingsReport.Row> rows) {
        String[] names = withDetail
                ? new String[]{itemLabel, "Role", "Average (of 5)", "Ratings", "Closed chats", "Satisfied (4–5 stars)",
                "Low ratings (1–2)", "Change vs previous period", "Status", "Sample"}
                : new String[]{itemLabel, "Average (of 5)", "Ratings", "Closed chats", "Satisfied (4–5 stars)",
                "Low ratings (1–2)", "Change vs previous period", "Status", "Sample"};
        int[] widths = withDetail ? new int[]{30, 18, 15, 11, 14, 21, 18, 25, 16, 14}
                : new int[]{30, 15, 11, 14, 21, 18, 25, 16, 14};

        XSSFRow head = sheet.createRow(0);
        head.setHeightInPoints(30);
        for (int c = 0; c < names.length; c++) {
            text(head, c, names[c], s.header);
            sheet.setColumnWidth(c, widths[c] * 256);
        }
        int averageColumn = withDetail ? 2 : 1;

        int r = 1;
        for (RatingsReport.Row row : rows) {
            XSSFRow line = sheet.createRow(r++);
            line.setHeightInPoints(20);
            int c = 0;
            text(line, c++, row.name(), s.name);
            if (withDetail) {
                text(line, c++, row.detail(), s.cell);
            }
            number(line, c++, parse(row.average()), row.needsReview() ? s.averageLow : s.average);
            numberOrDash(line, c++, row.responses(), s.integer, s.dash);
            numberOrDash(line, c++, row.chats(), s.integer, s.dash);
            Double csat = parseOrNull(row.csat().replace("%", ""));
            if (csat == null) { text(line, c++, "—", s.dash); } else { number(line, c++, csat / 100.0, s.percent); }
            number(line, c++, row.low(), row.low() > 0 ? s.lowCount : s.integer);
            Double change = parseOrNull(row.change().replace("+", "").replace("−", "-"));
            if (change == null) {
                text(line, c++, "—", s.dash);
            } else {
                number(line, c++, change, "down".equals(row.changeTone()) ? s.changeDown
                        : ("up".equals(row.changeTone()) ? s.changeUp : s.changeFlat));
            }
            if (row.lowSample()) {
                text(line, c++, "Not enough data", s.cell);
            } else {
                text(line, c++, row.status(), row.needsReview() ? s.statusBad : s.statusGood);
            }
            text(line, c, row.lowSample() ? "Low sample" : "", s.sample);
        }
        if (rows.isEmpty()) {
            text(sheet.createRow(1), 0, "No ratings in this period.", s.note);
        } else {
            sheet.setAutoFilter(new CellRangeAddress(0, r - 1, 0, names.length - 1));
        }
        sheet.createFreezePane(1, 1);
        return averageColumn;
    }

    // ------------------------------------------------------------------ sheet 3: charts

    private static void charts(XSSFSheet sheet, Styles s, XSSFSheet summary, XSSFSheet details, String itemLabel,
                               int starsFirstRow, int averageColumn, RatingsReport report) {
        sheet.setDisplayGridlines(false);
        XSSFRow head = sheet.createRow(0);
        head.setHeightInPoints(30);
        for (int c = 0; c < 20; c++) {
            text(head, c, c == 0 ? "Charts · " + report.rangeLabel() : "", s.title);
        }
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 19));
        XSSFDrawing drawing = sheet.createDrawingPatriarch();
        int count = report.rows().size();

        // 1. Average rating of each service / employee, as horizontal bars so long names stay readable.
        int height = Math.max(16, 6 + count * 2);
        XSSFChart average = drawing.createChart(new XSSFClientAnchor(0, 0, 0, 0, 0, 2, 10, 2 + height));
        bar(average, "Average rating by " + itemLabel.toLowerCase(Locale.ENGLISH) + " (target "
                        + RatingsService.TARGET + " of 5)",
                XDDFDataSourcesFactory.fromStringCellRange(details, new CellRangeAddress(1, count, 0, 0)),
                XDDFDataSourcesFactory.fromNumericCellRange(details,
                        new CellRangeAddress(1, count, averageColumn, averageColumn)),
                "Average rating", BarDirection.BAR, 5.0, BLUE);

        // 2. How many ratings gave each number of stars.
        int stars = report.distribution().size();
        XSSFChart distribution = drawing.createChart(new XSSFClientAnchor(0, 0, 0, 0, 11, 2, 20, 18));
        bar(distribution, "Ratings by number of stars",
                XDDFDataSourcesFactory.fromStringCellRange(summary,
                        new CellRangeAddress(starsFirstRow, starsFirstRow + stars - 1, 0, 0)),
                XDDFDataSourcesFactory.fromNumericCellRange(summary,
                        new CellRangeAddress(starsFirstRow, starsFirstRow + stars - 1, 1, 1)),
                "Ratings", BarDirection.COL, null, "F59E0B");
    }

    private static void bar(XSSFChart chart, String title, XDDFDataSource<String> categories,
                            XDDFNumericalDataSource<Double> values, String seriesName, BarDirection direction,
                            Double maximum, String rgb) {
        chart.setTitleText(title);
        chart.setTitleOverlay(false);
        XDDFCategoryAxis categoryAxis = chart.createCategoryAxis(
                direction == BarDirection.BAR ? AxisPosition.LEFT : AxisPosition.BOTTOM);
        XDDFValueAxis valueAxis = chart.createValueAxis(
                direction == BarDirection.BAR ? AxisPosition.BOTTOM : AxisPosition.LEFT);
        valueAxis.setCrosses(AxisCrosses.AUTO_ZERO);
        // Each bar sits in the middle of its name, not on the tick mark.
        valueAxis.setCrossBetween(org.apache.poi.xddf.usermodel.chart.AxisCrossBetween.BETWEEN);
        valueAxis.setMinimum(0.0);
        if (maximum != null) {
            valueAxis.setMaximum(maximum);
        }
        XDDFBarChartData data = (XDDFBarChartData) chart.createData(ChartTypes.BAR, categoryAxis, valueAxis);
        data.setBarDirection(direction);
        data.setVaryColors(false);
        data.setGapWidth(60);
        XDDFChartData.Series series = data.addSeries(categories, values);
        series.setTitle(seriesName, null);
        XDDFShapeProperties fill = new XDDFShapeProperties();
        fill.setFillProperties(new XDDFSolidFillProperties(XDDFColor.from(hex(rgb))));
        series.setShapeProperties(fill);
        chart.plot(data);
        // The value is written at the end of each bar, so the chart can be read without the table.
        var labels = chart.getCTChart().getPlotArea().getBarChartArray(0).getSerArray(0).addNewDLbls();
        labels.addNewShowVal().setVal(true);
        labels.addNewShowLegendKey().setVal(false);
        labels.addNewShowCatName().setVal(false);
        labels.addNewShowSerName().setVal(false);
        labels.addNewShowPercent().setVal(false);
        labels.addNewShowBubbleSize().setVal(false);
        if (direction == BarDirection.BAR) {
            // Excel draws the first category at the bottom; turn the axis so the table order is kept.
            categoryAxis.setOrientation(org.apache.poi.xddf.usermodel.chart.AxisOrientation.MAX_MIN);
            valueAxis.setCrosses(AxisCrosses.MAX);
        }
    }

    private static byte[] hex(String rgb) {
        return new byte[]{(byte) Integer.parseInt(rgb.substring(0, 2), 16),
                (byte) Integer.parseInt(rgb.substring(2, 4), 16), (byte) Integer.parseInt(rgb.substring(4, 6), 16)};
    }

    // ------------------------------------------------------------------ cells

    /** Always a text cell, never a formula. */
    private static void text(XSSFRow row, int column, String value, XSSFCellStyle style) {
        XSSFCell cell = row.createCell(column);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private static void number(XSSFRow row, int column, double value, XSSFCellStyle style) {
        XSSFCell cell = row.createCell(column);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private static void numberOrDash(XSSFRow row, int column, String value, XSSFCellStyle style, XSSFCellStyle dash) {
        Double parsed = parseOrNull(value);
        if (parsed == null) {
            text(row, column, "—", dash);
        } else {
            number(row, column, parsed, style);
        }
    }

    private static double parse(String value) {
        Double parsed = parseOrNull(value);
        return parsed == null ? 0 : parsed;
    }

    private static Double parseOrNull(String value) {
        try {
            return value == null ? null : Double.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ styles

    private static final class Styles {
        private final XSSFWorkbook book;
        final XSSFCellStyle title, section, header, label, value, cell, name, note, wrap, footnote, dash, sample;
        final XSSFCellStyle integer, percent, percentLeft, average, averageLow, lowCount;
        final XSSFCellStyle changeUp, changeDown, changeFlat, statusGood, statusBad;
        private final XSSFCellStyle kpiBlue, kpiGreen, kpiAmber, kpiRed;

        Styles(XSSFWorkbook book) {
            this.book = book;
            title = style(font(15, true, "FFFFFF"), BLUE, HorizontalAlignment.LEFT, false, null);
            section = style(font(11, true, BLUE), BLUE_SOFT, HorizontalAlignment.LEFT, false, null);
            header = style(font(10, true, "FFFFFF"), BLUE, HorizontalAlignment.LEFT, true, null);
            header.setWrapText(true);
            label = style(font(10, false, MUTED), null, HorizontalAlignment.LEFT, false, null);
            value = style(font(10, true, INK), null, HorizontalAlignment.LEFT, false, null);
            cell = style(font(10, false, INK), null, HorizontalAlignment.LEFT, true, null);
            name = style(font(10, true, INK), null, HorizontalAlignment.LEFT, true, null);
            note = style(font(10, false, MUTED), null, HorizontalAlignment.LEFT, true, null);
            wrap = style(font(10, false, INK), null, HorizontalAlignment.LEFT, false, null);
            wrap.setWrapText(true);
            wrap.setVerticalAlignment(VerticalAlignment.TOP);
            footnote = style(font(9, false, MUTED), null, HorizontalAlignment.LEFT, false, null);
            dash = style(font(10, false, MUTED), null, HorizontalAlignment.RIGHT, true, null);
            sample = style(font(9, false, AMBER), null, HorizontalAlignment.LEFT, true, null);

            integer = style(font(10, false, INK), null, HorizontalAlignment.RIGHT, true, "0");
            percent = style(font(10, false, INK), null, HorizontalAlignment.RIGHT, true, "0%");
            percentLeft = style(font(10, false, INK), null, HorizontalAlignment.LEFT, true, "0%");
            average = style(font(10, true, INK), null, HorizontalAlignment.RIGHT, true, "0.0");
            averageLow = style(font(10, true, RED), RED_SOFT, HorizontalAlignment.RIGHT, true, "0.0");
            lowCount = style(font(10, true, AMBER), AMBER_SOFT, HorizontalAlignment.RIGHT, true, "0");
            changeUp = style(font(10, true, GREEN), null, HorizontalAlignment.RIGHT, true, "+0.0;-0.0;0.0");
            changeDown = style(font(10, true, RED), null, HorizontalAlignment.RIGHT, true, "+0.0;-0.0;0.0");
            changeFlat = style(font(10, false, MUTED), null, HorizontalAlignment.RIGHT, true, "+0.0;-0.0;0.0");
            statusGood = style(font(10, true, GREEN), GREEN_SOFT, HorizontalAlignment.CENTER, true, null);
            statusBad = style(font(10, true, RED), RED_SOFT, HorizontalAlignment.CENTER, true, null);

            kpiBlue = style(font(12, true, BLUE), null, HorizontalAlignment.LEFT, true, null);
            kpiGreen = style(font(12, true, GREEN), null, HorizontalAlignment.LEFT, true, null);
            kpiAmber = style(font(12, true, AMBER), null, HorizontalAlignment.LEFT, true, null);
            kpiRed = style(font(12, true, RED), null, HorizontalAlignment.LEFT, true, null);
        }

        XSSFCellStyle kpiValue(String tone) {
            return switch (tone == null ? "" : tone) {
                case "green" -> kpiGreen;
                case "amber" -> kpiAmber;
                case "red" -> kpiRed;
                default -> kpiBlue;
            };
        }

        private XSSFFont font(int size, boolean bold, String rgb) {
            XSSFFont font = book.createFont();
            font.setFontName("Calibri");
            font.setFontHeightInPoints((short) size);
            font.setBold(bold);
            font.setColor(new XSSFColor(hex(rgb), null));
            return font;
        }

        private XSSFCellStyle style(XSSFFont font, String fill, HorizontalAlignment align, boolean bordered,
                                    String format) {
            XSSFCellStyle style = book.createCellStyle();
            style.setFont(font);
            style.setAlignment(align);
            style.setVerticalAlignment(VerticalAlignment.CENTER);
            if (fill != null) {
                style.setFillForegroundColor(new XSSFColor(hex(fill), null));
                style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }
            if (bordered) {
                XSSFColor line = new XSSFColor(hex(BORDER), null);
                style.setBorderBottom(BorderStyle.THIN);
                style.setBottomBorderColor(line);
            }
            if (format != null) {
                style.setDataFormat(book.createDataFormat().getFormat(format));
            }
            return style;
        }
    }
}
