package bh.beyonmoney.cardsystem.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class RatingsExcelExportTest {

    private static RatingsReport report(List<RatingsReport.Row> rows) {
        return new RatingsReport("Wed 4 Nov to Tue 10 Nov 2026", 7, 42,
                List.of(new RatingsReport.Kpi("Average rating", "4.3 / 5", "+0.2 vs previous 7 days", "blue"),
                        new RatingsReport.Kpi("Satisfied customers", "81%", "34 of 42 gave 4–5 stars", "green"),
                        new RatingsReport.Kpi("Ratings received", "42", "70% of 60 ended chats", "blue"),
                        new RatingsReport.Kpi("Low ratings · 1–2 stars", "5", "12% of responses · 2 topics", "amber")),
                null,
                List.of(new RatingsReport.Bar(5, 22, 52), new RatingsReport.Bar(4, 12, 29),
                        new RatingsReport.Bar(3, 3, 7), new RatingsReport.Bar(2, 3, 7), new RatingsReport.Bar(1, 2, 5)),
                rows, "Focus area · Refund held payment",
                "4 of 5 low ratings came from this topic. Average rating 3.6, down 0.4; review how these chats are handled.");
    }

    @Test
    void buildsThreeSheetsWithRealNumbersAndCharts() throws Exception {
        List<RatingsReport.Row> rows = List.of(
                new RatingsReport.Row("Refund held payment", "", "3.6", "11", "—", "55%", 4, "−0.4", "down", "Needs review", true, false),
                new RatingsReport.Row("Unblock PIN", "", "4.4", "9", "—", "78%", 1, "+0.1", "up", "Needs review", true, true),
                new RatingsReport.Row("=1+1", "", "4.8", "22", "—", "95%", 0, "—", "flat", "Successful", false, false));

        byte[] file = RatingsExcelExport.workbook("Service ratings", "Service", "Service: All   ·   Rating: All", report(rows));
        Files.write(Path.of("target", "ratings-sample.xlsx"), file);

        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            assertEquals(3, book.getNumberOfSheets());
            XSSFSheet details = book.getSheet("Details");
            assertEquals("Service", details.getRow(0).getCell(0).getStringCellValue());
            // Figures are numbers, so they can be sorted and summed in Excel.
            assertEquals(CellType.NUMERIC, details.getRow(1).getCell(1).getCellType());
            assertEquals(3.6, details.getRow(1).getCell(1).getNumericCellValue(), 0.0001);
            assertEquals(0.55, details.getRow(1).getCell(4).getNumericCellValue(), 0.0001);
            assertEquals(-0.4, details.getRow(1).getCell(6).getNumericCellValue(), 0.0001);
            // A name that looks like a formula stays plain text.
            assertEquals(CellType.STRING, details.getRow(3).getCell(0).getCellType());
            assertEquals("=1+1", details.getRow(3).getCell(0).getStringCellValue());
            assertEquals(2, book.getSheet("Charts").createDrawingPatriarch().getCharts().size());
            assertNotNull(book.getSheet("Summary"));
        }
    }

    @Test
    void anEmptyReportStillOpensAndHasNoCharts() throws Exception {
        byte[] file = RatingsExcelExport.workbook("Employee ratings", "Employee", "Employee: All   ·   Rating: All",
                report(List.of()));
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            assertEquals(2, book.getNumberOfSheets());
            assertNull(book.getSheet("Charts"));
        }
    }
}
