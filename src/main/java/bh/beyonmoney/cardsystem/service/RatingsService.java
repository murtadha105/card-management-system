package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.AuditLogRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.ChatRatingRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.ChatRating;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import bh.beyonmoney.cardsystem.staff.Role;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * The ratings pages of the Operations Manager: how many customers say their problem was solved, by service and by
 * employee, and why it was not when they say so. A rating belongs to a chat; the chat tells which employee handled it
 * and which service it was about.
 */
@Service
public class RatingsService {

    /** A solved rate (percent of thumbs up) at or above this is "Successful", below it "Needs review". */
    public static final int TARGET = 80;
    /** Fewer ratings than this make a rate only a direction, not a verdict. */
    public static final int LOW_SAMPLE = 10;

    private final ChatRatingRepository ratings;
    private final ChatSessionRepository chats;
    private final CardRequestRepository requests;
    private final AuditLogRepository auditLog;
    private final StaffAccountRepository staff;

    public RatingsService(ChatRatingRepository ratings,
                          ChatSessionRepository chats,
                          CardRequestRepository requests,
                          AuditLogRepository auditLog,
                          StaffAccountRepository staff) {
        this.ratings = ratings;
        this.chats = chats;
        this.requests = requests;
        this.auditLog = auditLog;
        this.staff = staff;
    }

    /** A rating with what the chat tells about it. */
    private record Rated(boolean solved, boolean contactOk, boolean contacted, LocalDateTime contactedAt, LocalDate day,
                         UUID agentId, String service, LocalDateTime ratedAt, String chatNumber, String comment,
                         String customerName, String customerPhone, boolean knownCustomer, LocalDateTime chatStarted) {
        /** Said not solved, agreed to be contacted, and nobody has contacted the customer yet. */
        boolean toContact() { return !solved && contactOk && !contacted; }
    }

    /** One customer comment for the Operations Manager: card numbers are masked, the chat can be opened. */
    public record CommentRow(String when, boolean solved, boolean contactOk, boolean contacted, String contactedAt,
                             String service, String agent, String chatNumber, String comment,
                             String customerName, String customerPhone, String sortKey, boolean caller, String chatStarted) { }

    private static final int COMMENT_LIMIT = 200;
    private static final java.time.format.DateTimeFormatter COMMENT_TIME =
            java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", java.util.Locale.ENGLISH);

    // ------------------------------------------------------------------ options for the filters

    public List<String> serviceNames() {
        return List.of("Refund held payment", "Unblock card", "Unblock PIN", "Close and replace",
                "Emergency freeze", "General inquiry");
    }

    @Transactional(readOnly = true)
    public List<StaffAccount> employees() {
        return staff.findAll().stream()
                .filter(s -> s.getRole() == Role.SUPPORT_AGENT)
                .sorted(Comparator.comparing(StaffAccount::getFullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // ------------------------------------------------------------------ the two pages

    @Transactional(readOnly = true)
    public RatingsReport services(LocalDate from, LocalDate to, String service, String rating) {
        Predicate<Rated> filter = r -> matches(rating, r) && (blank(service) || service.equals(r.service()));
        Window w = new Window(from, to);
        List<Rated> current = load(w.from(), w.to()).stream().filter(filter).toList();
        List<Rated> previous = load(w.previousFrom(), w.from()).stream().filter(filter).toList();

        List<RatingsReport.Row> rows = new ArrayList<>();
        Map<String, List<Rated>> byService = current.stream()
                .collect(Collectors.groupingBy(Rated::service, LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<String, List<Rated>> e : byService.entrySet()) {
            List<Rated> before = previous.stream().filter(r -> r.service().equals(e.getKey())).toList();
            rows.add(row(e.getKey(), "", e.getValue(), before, 0));
        }
        rows.sort(Comparator.comparingInt(RatingsReport.Row::solvedPercent).thenComparing(RatingsReport.Row::name));

        int ended = endedChats(w, null);
        int notSolvedTotal = (int) current.stream().filter(r -> !r.solved()).count();
        long servicesWithNotSolved = rows.stream().filter(r -> r.notSolved() > 0).count();
        int contactable = (int) current.stream().filter(Rated::toContact).count();
        int alreadyContacted = (int) current.stream().filter(r -> r.contactOk() && r.contacted()).count();
        List<RatingsReport.Kpi> kpis = List.of(
                new RatingsReport.Kpi("Solved rate", pct(solvedRate(current)), change(current, previous, w.days()), "blue"),
                new RatingsReport.Kpi("Not solved · thumbs down", String.valueOf(notSolvedTotal),
                        percent(notSolvedTotal, current.size()) + "% of responses · " + servicesWithNotSolved + (servicesWithNotSolved == 1 ? " topic" : " topics"), "amber"),
                new RatingsReport.Kpi("Ratings received", String.valueOf(current.size()), share(current.size(), ended, "ended chats"), "blue"),
                new RatingsReport.Kpi("To contact", String.valueOf(contactable),
                        "not solved, agreed to be contacted · " + alreadyContacted + " already contacted", "green"));

        String focusTitle = "";
        String focusText = "";
        RatingsReport.Row worst = rows.stream().filter(RatingsReport.Row::needsReview).findFirst().orElse(null);
        if (worst != null) {
            focusTitle = "Focus area · " + worst.name();
            focusText = (notSolvedTotal > 0 ? worst.notSolved() + " of " + notSolvedTotal + " not-solved answers came from this topic. " : "")
                    + "Solved rate " + movement(worst) + "; read the reasons below and contact the customers who agreed.";
        } else if (!rows.isEmpty()) {
            focusTitle = "On target";
            focusText = "Every topic is at or above the " + TARGET + "% solved target.";
        }
        return report(w, current, previous, kpis, rows, focusTitle, focusText);
    }

    @Transactional(readOnly = true)
    public RatingsReport employees(LocalDate from, LocalDate to, UUID employeeId, String rating) {
        Predicate<Rated> filter = r -> matches(rating, r) && (employeeId == null || employeeId.equals(r.agentId()));
        Window w = new Window(from, to);
        List<Rated> current = load(w.from(), w.to()).stream().filter(filter).toList();
        List<Rated> previous = load(w.previousFrom(), w.from()).stream().filter(filter).toList();

        Map<UUID, StaffAccount> agents = employees().stream().collect(Collectors.toMap(StaffAccount::getId, a -> a));
        Map<UUID, Long> closedChats = chats.findByStatusAndEndedAtGreaterThanEqualAndEndedAtLessThan(
                        ChatStatus.ENDED, w.from(), w.to()).stream()
                .filter(c -> c.getAgentId() != null && c.getAcceptedAt() != null)
                .collect(Collectors.groupingBy(ChatSession::getAgentId, Collectors.counting()));

        List<RatingsReport.Row> rows = new ArrayList<>();
        Map<UUID, List<Rated>> byAgent = current.stream().filter(r -> r.agentId() != null)
                .collect(Collectors.groupingBy(Rated::agentId, LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<UUID, List<Rated>> e : byAgent.entrySet()) {
            StaffAccount agent = agents.get(e.getKey());
            if (agent == null) {
                continue;
            }
            List<Rated> before = previous.stream().filter(r -> e.getKey().equals(r.agentId())).toList();
            rows.add(row(agent.getFullName(), agent.getRole().getLabel(), e.getValue(), before,
                    closedChats.getOrDefault(e.getKey(), 0L)));
        }
        rows.sort(Comparator.comparingInt(RatingsReport.Row::solvedPercent).reversed()
                .thenComparing(RatingsReport.Row::name));

        int ended = endedChats(w, employeeId);
        long below = rows.stream().filter(RatingsReport.Row::needsReview).count();
        long lowSample = rows.stream().filter(RatingsReport.Row::lowSample).count();
        int notSolvedTotal = (int) current.stream().filter(r -> !r.solved()).count();
        List<RatingsReport.Kpi> kpis = List.of(
                new RatingsReport.Kpi("Solved rate", pct(solvedRate(current)), change(current, previous, w.days()), "blue"),
                new RatingsReport.Kpi("Not solved · thumbs down", String.valueOf(notSolvedTotal),
                        percent(notSolvedTotal, current.size()) + "% of responses", "amber"),
                new RatingsReport.Kpi("Employees rated", rows.size() + " / " + (employeeId == null ? agents.size() : 1),
                        current.size() + (current.size() == 1 ? " rating" : " ratings") + " across " + ended + " closed chats", "blue"),
                new RatingsReport.Kpi("Below solved target", String.valueOf(below),
                        "Target ≥ " + TARGET + "% · " + lowSample + " low sample", "green"));

        String focusTitle = "";
        String focusText = "";
        RatingsReport.Row lowest = rows.stream().filter(RatingsReport.Row::needsReview)
                .min(Comparator.comparingInt(RatingsReport.Row::solvedPercent)).orElse(null);
        if (lowest != null) {
            focusTitle = "Coaching focus · " + lowest.name();
            focusText = "Solved rate " + movement(lowest) + " across " + lowest.responses() + " responses."
                    + (lowest.lowSample() ? " Few responses: treat this rate as a direction, not a verdict." : "");
        } else if (!rows.isEmpty()) {
            focusTitle = "On target";
            focusText = "Every employee is at or above the " + TARGET + "% solved target.";
        }
        return report(w, current, previous, kpis, rows, focusTitle, focusText);
    }

    /**
     * What the customers wrote, newest first, with the same filters as the page. The numbers say where a problem
     * is; the comments say why. Only the Operations Manager sees them.
     */
    @Transactional(readOnly = true)
    public List<CommentRow> comments(LocalDate from, LocalDate to, String service, UUID employeeId, String rating) {
        Window w = new Window(from, to);
        Map<UUID, String> names = staff.findAll().stream()
                .collect(Collectors.toMap(StaffAccount::getId, StaffAccount::getFullName, (a, b) -> a));
        return load(w.from(), w.to()).stream()
                .filter(r -> matches(rating, r))
                .filter(r -> blank(service) || service.equals(r.service()))
                .filter(r -> employeeId == null || employeeId.equals(r.agentId()))
                .sorted(Comparator.comparing(Rated::ratedAt).reversed())
                .limit(COMMENT_LIMIT)
                .map(r -> new CommentRow(r.ratedAt().format(COMMENT_TIME), r.solved(), r.contactOk(), r.contacted(),
                        r.contactedAt() == null ? "" : r.contactedAt().format(COMMENT_TIME), r.service(),
                        r.agentId() == null ? "" : names.getOrDefault(r.agentId(), ""),
                        r.chatNumber(), r.comment() == null || r.comment().isBlank() ? ""
                        : AgentActivityService.maskCardNumbers(r.comment().trim()),
                        r.customerName() != null ? r.customerName() : "",
                        // The phone is shown only for a customer who agreed to be contacted.
                        r.contactOk() && r.customerPhone() != null ? r.customerPhone() : "",
                        r.ratedAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")),
                        !r.knownCustomer(), r.chatStarted() == null ? "" : r.chatStarted().format(COMMENT_TIME)))
                .toList();
    }

    /** The table of a report as CSV: aggregated figures only. */
    public String csv(RatingsReport report) {
        StringBuilder out = new StringBuilder("Name,Detail,Solved,Responses,Chats,Not solved,To contact,Change,Status\n");
        for (RatingsReport.Row r : report.rows()) {
            out.append(cell(r.name())).append(',').append(cell(r.detail())).append(',').append(r.solvedPercent()).append("%,")
                    .append(r.responses()).append(',').append(r.chats()).append(',').append(r.notSolved()).append(',')
                    .append(r.contact()).append(',').append(cell(r.change())).append(',').append(cell(r.status())).append('\n');
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ building blocks

    /** The chosen days and the days before them, of the same length, for the comparison. */
    private record Window(LocalDate fromDate, LocalDate toDate) {
        int days() { return (int) ChronoUnit.DAYS.between(fromDate, toDate) + 1; }
        LocalDateTime from() { return fromDate.atStartOfDay(); }
        LocalDateTime to() { return toDate.plusDays(1).atStartOfDay(); }
        LocalDateTime previousFrom() { return fromDate.minusDays(days()).atStartOfDay(); }
    }

    private List<Rated> load(LocalDateTime from, LocalDateTime to) {
        List<ChatRating> found = ratings.findByRatedAtGreaterThanEqualAndRatedAtLessThan(from, to);
        if (found.isEmpty()) {
            return List.of();
        }
        Set<UUID> chatIds = found.stream().map(ChatRating::getChatId).collect(Collectors.toSet());
        Map<UUID, ChatSession> chatById = chats.findByIdIn(chatIds).stream()
                .collect(Collectors.toMap(ChatSession::getId, c -> c));
        Map<UUID, String> serviceByChat = serviceByChat(chatIds);

        List<Rated> rated = new ArrayList<>();
        for (ChatRating r : found) {
            ChatSession chat = chatById.get(r.getChatId());
            if (chat == null || r.getRatedAt() == null) {
                continue;
            }
            rated.add(new Rated(r.isSolved(), r.isContactOk(), r.getContactedAt() != null, r.getContactedAt(),
                    r.getRatedAt().toLocalDate(), chat.getAgentId(),
                    serviceByChat.get(r.getChatId()), r.getRatedAt(), chat.getChatNumber(), r.getComment(),
                    chat.getTypedName(), chat.getTypedPhone(), chat.isRecordFound(), chat.getStartedAt()));
        }
        return rated;
    }

    /**
     * The topic of each chat: the type of the request made in it, an emergency freeze when the agent only
     * froze a card, and a general inquiry otherwise. The customer rates the chat with the agent, so the topic
     * says what the chat was about, not which department worked behind the scenes.
     */
    Map<UUID, String> serviceByChat(Set<UUID> chatIds) {
        Map<UUID, CardRequest> latest = new HashMap<>();
        for (CardRequest r : requests.findByChatIdIn(chatIds)) {
            latest.merge(r.getChatId(), r, (a, b) -> b.getCreatedAt() != null && a.getCreatedAt() != null
                    && b.getCreatedAt().isAfter(a.getCreatedAt()) ? b : a);
        }
        Set<UUID> frozen = new HashSet<>();
        auditLog.findByActionAndChatIdIn(AuditAction.CARD_FROZEN.name(), chatIds).forEach(a -> frozen.add(a.getChatId()));

        Map<UUID, String> result = new HashMap<>();
        for (UUID id : chatIds) {
            CardRequest request = latest.get(id);
            if (request != null) {
                result.put(id, switch (request.getRequestType()) {
                    case REFUND -> "Refund held payment";
                    case CLOSE_REPLACE -> "Close and replace";
                    case UNBLOCK -> request.getOwnerTeam() == RequestTeam.FRAUD_MANAGER ? "Unblock card" : "Unblock PIN";
                });
            } else if (frozen.contains(id)) {
                result.put(id, "Emergency freeze");
            } else {
                result.put(id, "General inquiry");
            }
        }
        return result;
    }

    private int endedChats(Window w, UUID employeeId) {
        return (int) chats.findByStatusAndEndedAtGreaterThanEqualAndEndedAtLessThan(ChatStatus.ENDED, w.from(), w.to()).stream()
                .filter(c -> c.getAgentId() != null && c.getAcceptedAt() != null && (employeeId == null || employeeId.equals(c.getAgentId()))).count();
    }

    private RatingsReport.Row row(String name, String detail, List<Rated> list, List<Rated> before, long chatCount) {
        double rate = solvedRate(list).orElse(0);
        long notSolved = list.stream().filter(r -> !r.solved()).count();
        long contact = list.stream().filter(Rated::toContact).count();
        OptionalDouble previousRate = solvedRate(before);
        String change = "—";
        String tone = "flat";
        // A change is shown only when both periods have enough answers; with a few answers it would only be noise.
        if (previousRate.isPresent() && list.size() >= LOW_SAMPLE && before.size() >= LOW_SAMPLE) {
            int d = (int) Math.round(rate) - (int) Math.round(previousRate.getAsDouble());
            change = signedPp(d);
            tone = d > 0 ? "up" : (d < 0 ? "down" : "flat");
        }
        boolean needsReview = Math.round(rate) < TARGET;
        return new RatingsReport.Row(name, detail, (int) Math.round(rate), String.valueOf(list.size()),
                chatCount == 0 ? "—" : String.valueOf(chatCount), (int) notSolved, (int) contact,
                change, tone, needsReview ? "Needs review" : "Successful", needsReview, list.size() < LOW_SAMPLE);
    }

    private RatingsReport report(Window w, List<Rated> current, List<Rated> previous, List<RatingsReport.Kpi> kpis,
                                 List<RatingsReport.Row> rows, String focusTitle, String focusText) {
        List<RatingsReport.Bar> bars = new ArrayList<>();
        int solved = (int) current.stream().filter(Rated::solved).count();
        bars.add(new RatingsReport.Bar("Solved", true, solved, percent(solved, current.size())));
        bars.add(new RatingsReport.Bar("Not solved", false, current.size() - solved, percent(current.size() - solved, current.size())));
        DateTimeFormatter day = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
        String label = w.fromDate().format(day) + " to " + w.toDate().format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH));
        return new RatingsReport(label, w.days(), current.size(), kpis, trend(w, current, previous), bars, rows,
                focusTitle, focusText);
    }

    /** Daily solved rate (percent) of this period and of the days before it, drawn on a 640 x 190 picture. */
    private RatingsReport.Trend trend(Window w, List<Rated> current, List<Rated> previous) {
        int width = 640, height = 190, left = 36, right = 14, top = 12, bottom = 26;
        int days = w.days();
        Map<LocalDate, Double> now = dailyRates(current);
        Map<LocalDate, Double> before = dailyRates(previous);

        double min = 100.0;
        for (double v : now.values()) { min = Math.min(min, v); }
        for (double v : before.values()) { min = Math.min(min, v); }
        double yMin = min >= 60 ? 60.0 : Math.max(0.0, Math.floor(min / 20) * 20);

        StringBuilder currentLine = new StringBuilder();
        StringBuilder previousLine = new StringBuilder();
        List<RatingsReport.Dot> dots = new ArrayList<>();
        List<RatingsReport.Tick> xTicks = new ArrayList<>();
        DateTimeFormatter dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
        int step = Math.max(1, (int) Math.ceil(days / 7.0));
        for (int i = 0; i < days; i++) {
            LocalDate date = w.fromDate().plusDays(i);
            int x = days == 1 ? (left + width - right) / 2 : left + (int) Math.round(i * (width - left - right) / (double) (days - 1));
            if (i % step == 0) {
                xTicks.add(new RatingsReport.Tick(date.format(dayMonth), x));
            }
            Double a = now.get(date);
            if (a != null) {
                int y = y(a, yMin, height, top, bottom);
                currentLine.append(x).append(',').append(y).append(' ');
                dots.add(new RatingsReport.Dot(x, y, date.format(dayMonth) + ": " + pct(a) + " solved"));
            }
            Double b = before.get(date.minusDays(days));
            if (b != null) {
                previousLine.append(x).append(',').append(y(b, yMin, height, top, bottom)).append(' ');
            }
        }
        List<RatingsReport.Tick> yTicks = new ArrayList<>();
        for (double v = yMin; v <= 100.0001; v += 20) {
            yTicks.add(new RatingsReport.Tick(pct(v), y(v, yMin, height, top, bottom)));
        }
        return new RatingsReport.Trend(width, height, currentLine.toString().trim(), previousLine.toString().trim(),
                dots, yTicks, xTicks, y(TARGET, yMin, height, top, bottom), TARGET >= yMin);
    }

    private int y(double value, double yMin, int height, int top, int bottom) {
        double plot = height - top - bottom;
        return top + (int) Math.round((100.0 - Math.max(yMin, Math.min(100.0, value))) / (100.0 - yMin) * plot);
    }

    private Map<LocalDate, Double> dailyRates(List<Rated> list) {
        return list.stream().collect(Collectors.groupingBy(Rated::day,
                Collectors.averagingDouble(r -> r.solved() ? 100.0 : 0.0)));
    }

    /** "+4 pp vs previous 7 days", or a note when there is nothing to compare with. */
    private String change(List<Rated> current, List<Rated> previous, int days) {
        OptionalDouble now = solvedRate(current);
        OptionalDouble before = solvedRate(previous);
        if (now.isEmpty() || before.isEmpty()) {
            return "No earlier ratings to compare";
        }
        if (current.size() < LOW_SAMPLE || previous.size() < LOW_SAMPLE) {
            return "Too few answers to compare (10 needed in each period)";
        }
        int d = (int) Math.round(now.getAsDouble()) - (int) Math.round(before.getAsDouble());
        return signedPp(d) + " vs previous " + days + (days == 1 ? " day" : " days");
    }

    /** "fell to 78% (-4 pp)", "rose to 86% (+4 pp)" or "is 82%" when nothing is known about the days before. */
    private String movement(RatingsReport.Row row) {
        return switch (row.changeTone()) {
            case "down" -> "fell to " + row.solvedPercent() + "% (" + row.change() + ")";
            case "up" -> "rose to " + row.solvedPercent() + "% (" + row.change() + ")";
            default -> "is " + row.solvedPercent() + "%";
        };
    }

    /** "no" (and the old "low" link) keep only the thumbs down, "yes" only the thumbs up. */
    private boolean matches(String rating, Rated r) {
        if ("no".equals(rating) || "low".equals(rating)) {
            return !r.solved();
        }
        if ("yes".equals(rating)) {
            return r.solved();
        }
        if ("contact".equals(rating)) {
            return r.toContact();
        }
        return true;
    }

    /** The share of thumbs up, 0 to 100. */
    private OptionalDouble solvedRate(List<Rated> list) {
        return list.stream().mapToDouble(r -> r.solved() ? 100.0 : 0.0).average();
    }

    private String share(int part, int whole, String of) {
        return whole == 0 ? "No " + of + " in this period" : percent(part, whole) + "% of " + whole + " " + of;
    }

    private int percent(int part, int whole) {
        return whole == 0 ? 0 : (int) Math.round(part * 100.0 / whole);
    }

    private static String pct(double value) {
        return Math.round(value) + "%";
    }

    private static String pct(OptionalDouble value) {
        return value.isEmpty() ? "—" : pct(value.getAsDouble());
    }

    private static String signedPp(int value) {
        return value > 0 ? "+" + value + " pp" : (value < 0 ? "−" + (-value) + " pp" : "0 pp");
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    private static String cell(String text) {
        String value = text == null ? "" : text;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
