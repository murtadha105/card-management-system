package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import java.util.List;

/** What the audit search page shows: the rows, a notice when a filter could not be used, and whether the list was cut. */
public record AuditSearchResult(List<Row> rows, String notice, boolean cut) {

    /** One audit line. The customer is a reference and the card shows its last 4 digits only. */
    public record Row(String time, String date, String actor, String role, String action,
                      String customer, String card, String details, String device, String ip) { }

    public record StaffOption(UUID id, String name) { }
}
