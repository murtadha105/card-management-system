package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.AccessRequest;
import bh.beyonmoney.cardsystem.staff.AccessRequestStatus;
import bh.beyonmoney.cardsystem.staff.AccessRequestType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AccessRequestRepository extends JpaRepository<AccessRequest, UUID> {

    boolean existsByStaffIdAndRequestTypeAndStatus(UUID staffId,
                                                   AccessRequestType requestType,
                                                   AccessRequestStatus status);

    List<AccessRequest> findByStatusOrderByRequestedAtAsc(AccessRequestStatus status);

    long countByStatus(AccessRequestStatus status);

    List<AccessRequest> findByStatusOrderByDecidedAtDesc (AccessRequestStatus status);
    

    List<AccessRequest> findByStatusAndRequestedAtGreaterThanEqual(AccessRequestStatus status, java.time.LocalDateTime since);
}
