package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.AuditLogRepository;
import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.ActorRole;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.AuditLog;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.Customer;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The read-only audit search of the Operations Manager: by date, staff member, action, and a customer
 * reference or a card reference. Nothing here changes data.
 */
@Service
public class AuditSearchService {

    public static final int LIMIT = 200;
    /** The staff filter value that means "the system": the actions nobody did by hand. */
    public static final UUID SYSTEM = new UUID(0L, 0L);
    private static final Pattern CARD_REF = Pattern.compile("(?i)CRD-[0-9A-Z]+");
    private static final Pattern CUSTOMER_REF = Pattern.compile("\\d{12}");

    private final AuditLogRepository auditLog;
    private final StaffAccountRepository staff;
    private final CustomerRepository customers;
    private final CardRepository cards;

    public AuditSearchService(AuditLogRepository auditLog,
                              StaffAccountRepository staff,
                              CustomerRepository customers,
                              CardRepository cards) {
        this.auditLog = auditLog;
        this.staff = staff;
        this.customers = customers;
        this.cards = cards;
    }

    @Transactional(readOnly = true)
    public List<AuditSearchResult.StaffOption> staffOptions() {
        List<AuditSearchResult.StaffOption> options = new ArrayList<>(staff.findAll().stream()
                .sorted(Comparator.comparing(StaffAccount::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(s -> new AuditSearchResult.StaffOption(s.getId(), s.getFullName()))
                .toList());
        options.add(new AuditSearchResult.StaffOption(SYSTEM, "System (automatic actions)"));
        return options;
    }

    /**
     * Searches the log. A filter that cannot be used (a wrong date order, an unknown reference) gives an
     * empty list and a notice, so the manager never reads a result that ignores what was asked.
     */
    @Transactional(readOnly = true)
    public AuditSearchResult search(LocalDate from, LocalDate to, UUID staffId, String action, String who) {
        if (from.isAfter(to)) {
            return new AuditSearchResult(List.of(), "The From date is after the To date.", false);
        }

        boolean allActions = action == null || action.isBlank();
        if (!allActions && Arrays.stream(AuditAction.values()).noneMatch(a -> a.name().equals(action))) {
            return new AuditSearchResult(List.of(), "Unknown action.", false);
        }

        String cleanWho = who == null ? "" : who.trim();
        UUID customerId = null;
        UUID cardId = null;
        if (!cleanWho.isEmpty()) {
            if (CARD_REF.matcher(cleanWho).matches()) {
                cardId = cards.findByCardRef(cleanWho.toUpperCase(Locale.ROOT)).map(Card::getId).orElse(null);
                if (cardId == null) {
                    return new AuditSearchResult(List.of(), "No card has this reference.", false);
                }
            } else if (CUSTOMER_REF.matcher(cleanWho).matches()) {
                customerId = customers.findByCustomerRef(cleanWho).map(Customer::getId).orElse(null);
                if (customerId == null) {
                    return new AuditSearchResult(List.of(), "No customer has this reference.", false);
                }
            } else {
                return new AuditSearchResult(List.of(),
                        "Type a customer reference (12 digits) or a card reference (CRD-...).", false);
            }
        }

        // The staff filter is a member of staff, nobody (all), or the system itself (the automatic actions).
        boolean systemOnly = SYSTEM.equals(staffId);
        boolean allStaff = staffId == null || systemOnly;

        // One more row than the limit is read, to know whether the list was cut.
        List<AuditLog> found = auditLog.search(from.atStartOfDay(), to.plusDays(1).atStartOfDay(),
                allStaff, allStaff ? SYSTEM : staffId,
                allActions, allActions ? "" : action,
                customerId == null, customerId == null ? SYSTEM : customerId,
                cardId == null, cardId == null ? SYSTEM : cardId,
                systemOnly,
                PageRequest.of(0, LIMIT + 1));
        boolean cut = found.size() > LIMIT;
        return new AuditSearchResult(rows(cut ? found.subList(0, LIMIT) : found), "", cut);
    }

    private List<AuditSearchResult.Row> rows(List<AuditLog> entries) {
        Map<UUID, String> names = new HashMap<>();
        Map<UUID, String> customerRefs = new HashMap<>();
        Map<UUID, String> cardLast4 = new HashMap<>();
        DateTimeFormatter time = DateTimeFormatter.ofPattern("HH:mm:ss");
        DateTimeFormatter date = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

        List<AuditSearchResult.Row> rows = new ArrayList<>();
        for (AuditLog e : entries) {
            String actor = e.getStaffId() == null ? "System"
                    : names.computeIfAbsent(e.getStaffId(),
                            id -> staff.findById(id).map(StaffAccount::getFullName).orElse("Unknown"));
            String customer = e.getCustomerId() == null ? "—"
                    : customerRefs.computeIfAbsent(e.getCustomerId(),
                            id -> customers.findById(id).map(Customer::getCustomerRef).orElse("—"));
            String card = e.getCardId() == null ? "—"
                    : cardLast4.computeIfAbsent(e.getCardId(),
                            id -> cards.findById(id).map(c -> "•••• " + c.getLast4()).orElse("—"));
            rows.add(new AuditSearchResult.Row(
                    e.getCreatedAt() == null ? "" : e.getCreatedAt().format(time),
                    e.getCreatedAt() == null ? "" : e.getCreatedAt().format(date),
                    actor, roleLabel(e.getStaffRole()), e.getAction(), customer, card,
                    e.getDetails() == null ? "" : e.getDetails(),
                    deviceLabel(e.getDevice()),
                    e.getIpAddress() == null ? "—" : e.getIpAddress()));
        }
        return rows;
    }

    /**
     * A short name for the browser text saved with the line, such as "Chrome on Windows". The full text is long
     * and unreadable. When the browser cannot be recognised (the saved text is cut at 100 characters) the
     * first characters are shown.
     */
    static String deviceLabel(String text) {
        if (text == null || text.isBlank()) {
            return "—";
        }
        String browser = text.contains("Edg/") ? "Edge" : text.contains("OPR/") ? "Opera"
                : text.contains("Chrome/") ? "Chrome" : text.contains("Firefox/") ? "Firefox"
                : text.contains("Safari/") ? "Safari" : null;
        String system = text.contains("Windows") ? "Windows" : text.contains("Android") ? "Android"
                : text.contains("iPhone") || text.contains("iPad") ? "iOS" : text.contains("Mac OS") ? "macOS"
                : text.contains("Linux") ? "Linux" : null;
        if (browser == null && system == null) {
            return text.length() > 28 ? text.substring(0, 28) + "…" : text;
        }
        return (browser == null ? "Browser" : browser) + (system == null ? "" : " on " + system);
    }

    /** SUPPORT_AGENT becomes "Support agent". */
    static String roleLabel(ActorRole role) {
        if (role == null) {
            return "";
        }
        String text = role.name().replace('_', ' ').toLowerCase(Locale.ENGLISH);
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
