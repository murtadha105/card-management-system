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
                List.of(new RatingsReport.Kpi("Solved rate", "81%", "+2 pp vs previous 7 days", "blue"),
                        new RatingsReport.Kpi("Not solved · thumbs down", "8", "19% of responses · 2 topics", "amber"),
                        new RatingsReport.Kpi("Ratings received", "42", "70% of 60 ended chats", "blue"),
                        new RatingsReport.Kpi("Can be contacted", "5", "customers who said not solved and agreed to be contacted", "green")),
                null,
                List.of(new RatingsReport.Bar("Solved", true, 34, 81), new RatingsReport.Bar("Not solved", false, 8, 19)),
                rows, "Focus area · Refund held payment",
                "5 of 8 not-solved answers came from this topic. Solved rate fell to 55% (−4 pp); read the reasons below.");
    }

    @Test
    void buildsThreeSheetsWithRealNumbersAndCharts() throws Exception {
        List<RatingsReport.Row> rows = List.of(
                new RatingsReport.Row("Refund held payment", "", 55, "11", "—", 5, 2, "−4 pp", "down", "Needs review", true, false),
                new RatingsReport.Row("Unblock PIN", "", 78, "9", "—", 2, 1, "+3 pp", "up", "Needs review", true, true),
                new RatingsReport.Row("=1+1", "", 95, "22", "—", 1, 0, "—", "flat", "Successful", false, false));

        byte[] file = RatingsExcelExport.workbook("Service ratings", "Service", "Service: All   ·   Answer: All", report(rows));
        Files.write(Path.of("target", "ratings-sample.xlsx"), file);

        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            assertEquals(3, book.getNumberOfSheets());
            XSSFSheet details = book.getSheet("Details");
            assertEquals("Service", details.getRow(0).getCell(0).getStringCellValue());
            // Figures are numbers, so they can be sorted and summed in Excel.
            assertEquals(CellType.NUMERIC, details.getRow(1).getCell(1).getCellType());
            assertEquals(0.55, details.getRow(1).getCell(1).getNumericCellValue(), 0.0001);   // solved share
            assertEquals(5, details.getRow(1).getCell(4).getNumericCellValue(), 0.0001);      // not solved
            assertEquals(2, details.getRow(1).getCell(5).getNumericCellValue(), 0.0001);      // can be contacted
            assertEquals(-4, details.getRow(1).getCell(6).getNumericCellValue(), 0.0001);     // change in points
            // A name that looks like a formula stays plain text.
            assertEquals(CellType.STRING, details.getRow(3).getCell(0).getCellType());
            assertEquals("=1+1", details.getRow(3).getCell(0).getStringCellValue());
            assertEquals(2, book.getSheet("Charts").createDrawingPatriarch().getCharts().size());
            assertNotNull(book.getSheet("Summary"));
        }
    }

    @Test
    void anEmptyReportStillOpensAndHasNoCharts() throws Exception {
        byte[] file = RatingsExcelExport.workbook("Employee ratings", "Employee", "Employee: All   ·   Answer: All",
                report(List.of()));
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            assertEquals(2, book.getNumberOfSheets());
            assertNull(book.getSheet("Charts"));
        }
    }
}
