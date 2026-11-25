package com.limilk.seatreservation.repository;

import com.limilk.seatreservation.entity.Seat;
import com.limilk.seatreservation.entity.SeatStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    List<Seat> findByRoomIdOrderByRowNoAscColNoAsc(Long roomId);

    long countByRoomId(Long roomId);

    long countByRoomIdAndStatus(Long roomId, SeatStatus status);

    long countByStatus(SeatStatus status);
}
