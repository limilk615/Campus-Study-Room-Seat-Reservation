package com.limilk.seatreservation.repository;

import com.limilk.seatreservation.entity.Room;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findByEnabledTrueOrderByFloorAscIdAsc();
}
