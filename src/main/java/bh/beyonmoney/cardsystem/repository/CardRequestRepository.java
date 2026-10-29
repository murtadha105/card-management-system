package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

public interface CardRequestRepository extends Repository<CardRequest, Long> {

    CardRequest saveAndFlush(CardRequest request);

    Optional<CardRequest> findByRequestNo(String requestNo);

    List<CardRequest> findByChatIdOrderByCreatedAtDesc(Long chatId);

    List<CardRequest> findByOwnerTeamAndStatusOrderByCreatedAtAsc(RequestTeam ownerTeam, RequestStatus status);


    List<CardRequest> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    List<CardRequest> findByCreatedByOrderByCreatedAtDesc(Long createdBy);

}
