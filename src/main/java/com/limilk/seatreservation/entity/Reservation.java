package com.limilk.seatreservation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 预约单。一条记录 = 某人在某天某个时间段占了某个座位。
 * 判断座位是否冲突，就是看两张预约单的时间段是否重叠：
 *   start1 < end2 && start2 < end1
 */
@Entity
@Table(name = "reservations",
        indexes = {
                @Index(name = "idx_res_seat_date", columnList = "seat_id,reserve_date"),
                @Index(name = "idx_res_user_date", columnList = "user_id,reserve_date")
        })
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seat_id", nullable = false)
    private Seat seat;

    /** 预约日期 */
    @Column(nullable = false)
    private LocalDate reserveDate;

    /** 开始时间，如 09:00 */
    @Column(nullable = false)
    private LocalTime startTime;

    /** 结束时间，如 11:00 */
    @Column(nullable = false)
    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private ReservationStatus status = ReservationStatus.BOOKED;

    /** 实际签到时间 */
    private LocalDateTime checkinAt;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime cancelledAt;

    @Column(length = 60)
    private String cancelReason;

    /** 暂离截止时间，状态为 AWAY 时有值 */
    private LocalDateTime awayUntil;

    /** 签到码：二维码内容的唯一标识，扫码签到用它定位这条预约 */
    @Column(length = 24, unique = true)
    private String checkinCode;

    /**
     * 组队人数（含发起人）。普通单人预约为 1，研讨室预约为 4 人以上。
     * 只有主预约（masterId 为空）的这个字段有意义，成员记录固定为 1。
     */
    private Integer partySize;

    /** 成员记录指向的主预约 id；发起人自己这条为 null */
    private Long masterId;

    /** 主预约是否已经做过"开始前 15 分钟人数结算"，避免重复扣分 */
    private Boolean partySettled;

    public Reservation() {
    }

    public Reservation(User user, Seat seat, LocalDate reserveDate, LocalTime startTime, LocalTime endTime) {
        this.user = user;
        this.seat = seat;
        this.reserveDate = reserveDate;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Seat getSeat() {
        return seat;
    }

    public void setSeat(Seat seat) {
        this.seat = seat;
    }

    public LocalDate getReserveDate() {
        return reserveDate;
    }

    public void setReserveDate(LocalDate reserveDate) {
        this.reserveDate = reserveDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public void setStatus(ReservationStatus status) {
        this.status = status;
    }

    public LocalDateTime getCheckinAt() {
        return checkinAt;
    }

    public void setCheckinAt(LocalDateTime checkinAt) {
        this.checkinAt = checkinAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(LocalDateTime cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public LocalDateTime getAwayUntil() {
        return awayUntil;
    }

    public void setAwayUntil(LocalDateTime awayUntil) {
        this.awayUntil = awayUntil;
    }

    public String getCheckinCode() {
        return checkinCode;
    }

    public void setCheckinCode(String checkinCode) {
        this.checkinCode = checkinCode;
    }

    public Integer getPartySize() {
        return partySize;
    }

    public void setPartySize(Integer partySize) {
        this.partySize = partySize;
    }

    public Long getMasterId() {
        return masterId;
    }

    public void setMasterId(Long masterId) {
        this.masterId = masterId;
    }

    public Boolean getPartySettled() {
        return partySettled;
    }

    public void setPartySettled(Boolean partySettled) {
        this.partySettled = partySettled;
    }
}
