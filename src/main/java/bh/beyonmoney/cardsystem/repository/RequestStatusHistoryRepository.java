package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.RequestStatusHistory;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface RequestStatusHistoryRepository extends Repository<RequestStatusHistory, Long> {

    RequestStatusHistory save(RequestStatusHistory entry);

    List<RequestStatusHistory> findByRequestIdOrderByChangedAtAscIdAsc(Long requestId);

    /** The moments the given requests entered a status, for the response time on the Operations dashboard. */
    List<RequestStatusHistory> findByRequestIdInAndNewStatus(java.util.Collection<Long> requestIds,
                                                             bh.beyonmoney.cardsystem.staff.RequestStatus newStatus);
}
