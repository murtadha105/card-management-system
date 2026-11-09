package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.AuditLogRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.ActorRole;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.AuditLog;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final StaffAccountRepository staffRepository;

    public AuditService(AuditLogRepository auditLogRepository, StaffAccountRepository staffRepository) {
        this.auditLogRepository = auditLogRepository;
        this.staffRepository = staffRepository;
    }

    public void log(UUID staffId, ActorRole role, AuditAction action, String details) {
        log(staffId, role, action, details, AuditContext.NONE);
    }

    public void log(UUID staffId, ActorRole role, AuditAction action, String details, AuditContext context) {
        String ip = null;
        String device = null;

        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            ip = request.getRemoteAddr();
            device = request.getHeader("User-Agent");
            if (device != null && device.length() > 100) {
                device = device.substring(0, 100);
            }
            
        }
        if (details != null && details.length() > 500) {
            details = details.substring(0, 500);
        }

        auditLogRepository.save(new AuditLog(staffId, role, action, details, device, ip,
                context.customerId(), context.cardId(), context.requestId(), context.chatId()));
    }

    public void logAs(StaffAccount actor, AuditAction action, String details) {
        logAs(actor, action, details, AuditContext.NONE);
    }

    public void logAs(StaffAccount actor, AuditAction action, String details, AuditContext context) {
        log(actor.getId(), ActorRole.valueOf(actor.getRole().name()), action, details, context);
    }

    public void logCurrentUser(AuditAction action, String details) {
        logCurrentUser(action, details, AuditContext.NONE);
    }

    public void logCurrentUser(AuditAction action, String details, AuditContext context) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            throw new IllegalStateException("No signed-in user to record this action");
        }
        StaffAccount staff = staffRepository.findByEmail(authentication.getName()).orElseThrow();
        logAs(staff, action, details, context);
    }
    @Transactional(readOnly = true)
    public List<AuditLogView> recent() {
        return toViews(auditLogRepository.findTop100ByOrderByIdDesc());
    }

    @Transactional(readOnly = true)
    public List<AuditLogView> forStaff(UUID staffId) {
        return toViews(auditLogRepository.findTop100ByStaffIdOrderByIdDesc(staffId));
    }

    @Transactional(readOnly = true)
    public List<AuditLogView> forSystem() {
        return toViews(auditLogRepository.findTop100ByStaffIdIsNullOrderByIdDesc());
    }

    @Transactional(readOnly = true)
    public Optional<String> staffName(UUID staffId) {
        return staffRepository.findById(staffId).map(StaffAccount::getFullName);
    }

    @Transactional(readOnly = true)
    public List<StaffAuditRow> staffOverview() {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss");
        return staffRepository.findAll().stream()
                .sorted(Comparator.comparing(StaffAccount::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(s -> new StaffAuditRow(
                        s.getId(),
                        s.getFullName(),
                        s.getEmail(),
                        s.getRole().name(),
                        auditLogRepository.findFirstByStaffIdOrderByIdDesc(s.getId())
                                .map(e -> e.getCreatedAt() == null ? "" : e.getCreatedAt().format(format))
                                .orElse("No activity yet")))
                .toList();
    }

    private List<AuditLogView> toViews(List<AuditLog> entries) {
        Set<UUID> staffIds = entries.stream()
                .map(AuditLog::getStaffId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> names = new HashMap<>();
        staffRepository.findAllById(staffIds).forEach(s -> names.put(s.getId(), s.getFullName()));

        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss");
        return entries.stream()
                .map(e -> new AuditLogView(
                        e.getCreatedAt() == null ? "" : e.getCreatedAt().format(format),
                        e.getStaffId() == null ? "System" : names.getOrDefault(e.getStaffId(), "Unknown"),
                        e.getStaffRole().name(),
                        e.getAction(),
                        e.getDetails(),
                        e.getIpAddress(),
                        e.getDevice()))
                .toList();
    }
}
