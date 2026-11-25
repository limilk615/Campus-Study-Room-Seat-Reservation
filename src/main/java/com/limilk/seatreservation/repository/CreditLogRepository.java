package com.limilk.seatreservation.repository;

import com.limilk.seatreservation.entity.CreditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CreditLogRepository extends JpaRepository<CreditLog, Long> {

    List<CreditLog> findByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserIdAndType(Long userId, String type);

    boolean existsByReservationIdAndType(Long reservationId, String type);
}
