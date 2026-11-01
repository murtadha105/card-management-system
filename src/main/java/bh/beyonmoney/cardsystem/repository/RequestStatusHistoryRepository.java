package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.RequestStatusHistory;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface RequestStatusHistoryRepository extends Repository<RequestStatusHistory, Long> {

    RequestStatusHistory save(RequestStatusHistory entry);

    List<RequestStatusHistory> findByRequestIdOrderByChangedAtAscIdAsc(Long requestId);
}
