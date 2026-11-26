package com.limilk.seatreservation.repository;

import com.limilk.seatreservation.entity.Reservation;
import com.limilk.seatreservation.entity.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    /** 我的预约：按创建时间倒序 */
    List<Reservation> findByUserIdOrderByCreatedAtDesc(Long userId);

    /** 某阅览室某天的有效预约（用于渲染座位图） */
    @Query("select r from Reservation r "
            + "where r.seat.room.id = :roomId and r.reserveDate = :date "
            + "and r.status in :statuses")
    List<Reservation> findActiveByRoomAndDate(@Param("roomId") Long roomId,
                                              @Param("date") LocalDate date,
                                              @Param("statuses") Collection<ReservationStatus> statuses);

    /**
     * 座位冲突检测：同一座位、同一天，时间段有重叠即视为冲突。
     * 重叠条件：existingStart < newEnd && existingEnd > newStart
     */
    @Query("select count(r) from Reservation r "
            + "where r.seat.id = :seatId and r.reserveDate = :date "
            + "and r.status in :statuses "
            + "and r.startTime < :endTime and r.endTime > :startTime")
    long countSeatConflict(@Param("seatId") Long seatId,
                           @Param("date") LocalDate date,
                           @Param("startTime") LocalTime startTime,
                           @Param("endTime") LocalTime endTime,
                           @Param("statuses") Collection<ReservationStatus> statuses);

    /** 同一个用户在同一时段是否已经有别的座位（不允许一人同时占两座） */
    @Query("select count(r) from Reservation r "
            + "where r.user.id = :userId and r.reserveDate = :date "
            + "and r.status in :statuses "
            + "and r.startTime < :endTime and r.endTime > :startTime")
    long countUserConflict(@Param("userId") Long userId,
                           @Param("date") LocalDate date,
                           @Param("startTime") LocalTime startTime,
                           @Param("endTime") LocalTime endTime,
                           @Param("statuses") Collection<ReservationStatus> statuses);

    /**
     * 研讨室整间冲突：研讨室是整间使用的，任何一个座位被占就等于整间被占。
     * 所以这里判断的是"房间 + 时段"是否重叠，而不是单个座位。
     */
    @Query("select count(r) from Reservation r "
            + "where r.seat.room.id = :roomId and r.reserveDate = :date "
            + "and r.status in :statuses "
            + "and r.startTime < :endTime and r.endTime > :startTime")
    long countRoomConflict(@Param("roomId") Long roomId,
                           @Param("date") LocalDate date,
                           @Param("startTime") LocalTime startTime,
                           @Param("endTime") LocalTime endTime,
                           @Param("statuses") Collection<ReservationStatus> statuses);

    /** 组队成员：按主预约查全部成员记录 */
    List<Reservation> findByMasterIdOrderByIdAsc(Long masterId);

    /** 组队成员里已确认的人数（BOOKED / CHECKED_IN / AWAY 才算真正到位） */
    long countByMasterIdAndStatusIn(Long masterId, Collection<ReservationStatus> statuses);

    /** 某条成员记录的反查（成员取消后，主预约看进度用得到） */
    List<Reservation> findByMasterIdAndUserId(Long masterId, Long userId);

    /** 某人某天的预约次数（用于每日上限校验，已取消的不算） */
    long countByUserIdAndReserveDateAndStatusNot(Long userId, LocalDate date, ReservationStatus status);

    /** 按状态批量取出，用于扫描"该签到没签到""该结束没结束"的记录 */
    List<Reservation> findByStatusIn(Collection<ReservationStatus> statuses);

    /** 扫码签到：用签到码定位预约 */
    Optional<Reservation> findByCheckinCode(String checkinCode);

    /** 管理端全量列表，按日期倒序、当天按开始时间正序 */
    List<Reservation> findAllByOrderByReserveDateDescStartTimeAsc();

    long countByReserveDate(LocalDate date);

    long countByReserveDateAndStatus(LocalDate date, ReservationStatus status);

    long countByStatusIn(Collection<ReservationStatus> statuses);
}
