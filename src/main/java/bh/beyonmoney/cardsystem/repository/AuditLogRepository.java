package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.AuditLog;
import org.springframework.data.repository.Repository;
import java.util.List;

public interface AuditLogRepository extends Repository<AuditLog, Long> {
    AuditLog save(AuditLog auditLog);
    List<AuditLog> findTop100ByOrderByIdDesc();
}
