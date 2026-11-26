package com.limilk.seatreservation.service;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.dto.SeatMapVO;
import com.limilk.seatreservation.dto.SeatVO;
import com.limilk.seatreservation.entity.Reservation;
import com.limilk.seatreservation.entity.ReservationStatus;
import com.limilk.seatreservation.entity.Room;
import com.limilk.seatreservation.entity.Seat;
import com.limilk.seatreservation.entity.SeatStatus;
import com.limilk.seatreservation.repository.ReservationRepository;
import com.limilk.seatreservation.repository.RoomRepository;
import com.limilk.seatreservation.repository.SeatRepository;
import com.limilk.seatreservation.util.TimeUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 座位图：把"座位静态信息"和"该时段的预约占用情况"合成一张地图。
 */
@Service
public class SeatService {

    /** 占用座位的有效状态：已预约、使用中、暂离中（暂离期间座位不释放） */
    private static final List<ReservationStatus> ACTIVE = List.of(ReservationStatus.BOOKED,
            ReservationStatus.CHECKED_IN, ReservationStatus.AWAY);

    /** 默认查询时长：1 小时 */
    private static final int DEFAULT_DURATION = 60;

    /** 最多可查看未来几天 */
    private static final int ADVANCE_DAYS = 3;

    private final RoomRepository roomRepository;
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;

    public SeatService(RoomRepository roomRepository,
                       SeatRepository seatRepository,
                       ReservationRepository reservationRepository) {
        this.roomRepository = roomRepository;
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
    }

    @Transactional(readOnly = true)
    public SeatMapVO buildSeatMap(Long roomId, String dateText, String startText, String endText, Long currentUserId) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new BizException(404, "阅览室不存在"));
        if (Boolean.FALSE.equals(room.getEnabled())) {
            throw new BizException(404, "该阅览室暂未开放");
        }

        LocalDate today = LocalDate.now();
        LocalDate date = (dateText == null || dateText.isBlank()) ? today : TimeUtil.parseDate(dateText);
        if (date.isBefore(today)) {
            throw new BizException(400, "不能查看过去的日期");
        }
        if (date.isAfter(today.plusDays(ADVANCE_DAYS))) {
            throw new BizException(400, "最多只能查看未来 " + ADVANCE_DAYS + " 天");
        }

        int open = TimeUtil.toMinutes(TimeUtil.parseTime(room.getOpenTime()));
        int close = TimeUtil.toMinutes(TimeUtil.parseTime(room.getCloseTime()));
        int slot = room.getSlotMinutes();

        // 没传时段时，给一个合理的默认：今天则从下一个整点时段开始，未来则从开馆时间开始
        int startMin;
        if (startText == null || startText.isBlank()) {
            if (date.equals(today)) {
                int now = TimeUtil.toMinutes(LocalTime.now());
                startMin = Math.max(open, TimeUtil.ceilToSlot(now, slot));
                if (startMin + slot > close) {
                    throw new BizException(400, "今天已过开放时间，请选择其他日期");
                }
            } else {
                startMin = open;
            }
        } else {
            startMin = TimeUtil.toMinutes(TimeUtil.parseTime(startText));
        }

        int endMin;
        if (endText == null || endText.isBlank()) {
            endMin = Math.min(close, startMin + DEFAULT_DURATION);
        } else {
            endMin = TimeUtil.toMinutes(TimeUtil.parseTime(endText));
        }

        if (startMin < open || endMin > close) {
            throw new BizException(400, "预约时段需在开放时间 " + room.getOpenTime() + " - " + room.getCloseTime() + " 内");
        }
        if (startMin >= endMin) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        if (!TimeUtil.aligned(startMin, slot) || !TimeUtil.aligned(endMin, slot)) {
            throw new BizException(400, "时间需按 " + slot + " 分钟粒度选择");
        }

        // 该阅览室当天的有效预约，挑出与查询时段重叠的
        List<Reservation> activeList = reservationRepository.findActiveByRoomAndDate(roomId, date, ACTIVE);
        Map<Long, Long> seatOwner = new HashMap<>();
        for (Reservation r : activeList) {
            int rs = TimeUtil.toMinutes(r.getStartTime());
            int re = TimeUtil.toMinutes(r.getEndTime());
            if (rs < endMin && re > startMin) {
                seatOwner.put(r.getSeat().getId(), r.getUser().getId());
            }
        }

        List<Seat> seats = seatRepository.findByRoomIdOrderByRowNoAscColNoAsc(roomId);
        List<SeatVO> seatVOs = new ArrayList<>(seats.size());
        int freeCount = 0;

        /**
         * 研讨室是整间使用的：只要该时段有人约走，整间都不能再被"按座位"拆开预约。
         * 所以这里把整间的座位统一标成占用，前端看到的就只剩"整间已被预约"。
         */
        boolean seminarLocked = "SEMINAR".equals(room.getType()) && !seatOwner.isEmpty();

        for (Seat seat : seats) {
            SeatVO vo = new SeatVO();
            vo.id = seat.getId();
            vo.code = seat.getCode();
            vo.row = seat.getRowNo();
            vo.col = seat.getColNo();
            vo.note = seat.getNote();
            vo.tags = seat.getTags() == null || seat.getTags().isBlank()
                    ? List.of()
                    : List.of(seat.getTags().split(","));

            Long ownerId = seatOwner.get(seat.getId());
            if (seat.getStatus() == SeatStatus.MAINTENANCE) {
                vo.status = "MAINTENANCE";
            } else if (ownerId != null && currentUserId != null && currentUserId.equals(ownerId)) {
                vo.status = "MINE";
            } else if (ownerId != null || seminarLocked) {
                vo.status = "OCCUPIED";
            } else {
                vo.status = "FREE";
                freeCount++;
            }
            seatVOs.add(vo);
        }

        SeatMapVO result = new SeatMapVO();
        result.roomId = room.getId();
        result.roomName = room.getName();
        result.building = room.getBuilding();
        result.floor = room.getFloor();
        result.date = date.format(TimeUtil.DATE_FMT);
        result.start = TimeUtil.format(TimeUtil.toTime(startMin));
        result.end = TimeUtil.format(TimeUtil.toTime(endMin));
        result.rowCount = room.getRowCount();
        result.colCount = room.getColCount();
        result.freeCount = freeCount;
        result.seats = seatVOs;
        return result;
    }
}
