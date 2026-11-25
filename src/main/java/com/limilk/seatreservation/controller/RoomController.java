package com.limilk.seatreservation.controller;

import com.limilk.seatreservation.common.Result;
import com.limilk.seatreservation.dto.RoomVO;
import com.limilk.seatreservation.dto.SeatMapVO;
import com.limilk.seatreservation.entity.Room;
import com.limilk.seatreservation.repository.RoomRepository;
import com.limilk.seatreservation.repository.SeatRepository;
import com.limilk.seatreservation.service.SeatService;
import com.limilk.seatreservation.util.SessionUtil;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomRepository roomRepository;
    private final SeatRepository seatRepository;
    private final SeatService seatService;

    public RoomController(RoomRepository roomRepository,
                          SeatRepository seatRepository,
                          SeatService seatService) {
        this.roomRepository = roomRepository;
        this.seatRepository = seatRepository;
        this.seatService = seatService;
    }

    /** 阅览室列表 */
    @GetMapping
    public Result<List<RoomVO>> list() {
        List<Room> rooms = roomRepository.findByEnabledTrueOrderByFloorAscIdAsc();
        List<RoomVO> vos = rooms.stream()
                .map(room -> RoomVO.from(room, (int) seatRepository.countByRoomId(room.getId())))
                .toList();
        return Result.ok(vos);
    }

    /**
     * 座位图。
     * 参数都可省略：省略日期 = 今天，省略时段 = 今天最近一个整点时段起 1 小时。
     * 例：GET /api/rooms/1/seats?date=2026-11-25&start=14:00&end=16:00
     */
    @GetMapping("/{id}/seats")
    public Result<SeatMapVO> seatMap(@PathVariable Long id,
                                     @RequestParam(required = false) String date,
                                     @RequestParam(required = false) String start,
                                     @RequestParam(required = false) String end,
                                     HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        return Result.ok(seatService.buildSeatMap(id, date, start, end, userId));
    }
}
