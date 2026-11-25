package com.limilk.seatreservation.repository;

import com.limilk.seatreservation.entity.RepairTicket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RepairTicketRepository extends JpaRepository<RepairTicket, Long> {

    List<RepairTicket> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<RepairTicket> findAllByOrderByCreatedAtDesc();

    long countByStatus(String status);

    boolean existsBySeatIdAndStatusIn(Long seatId, Collection<String> statuses);
}
