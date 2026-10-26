package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.AuditLog;
import org.springframework.data.repository.Repository;
import java.util.List;
import java.util.Optional;

public interface AuditLogRepository extends Repository<AuditLog, Long> {
    AuditLog save(AuditLog auditLog);
    List<AuditLog> findTop100ByOrderByIdDesc();
    List<AuditLog> findTop100ByStaffIdOrderByIdDesc(Long staffId);
    List<AuditLog> findTop100ByStaffIdIsNullOrderByIdDesc();
    Optional<AuditLog> findFirstByStaffIdOrderByIdDesc(Long staffId);
}
