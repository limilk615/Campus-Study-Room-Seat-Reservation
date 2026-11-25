package com.limilk.seatreservation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * 信用分流水。
 * 每一次加分/扣分都留一条记录，学生能看明细，管理员能查证据。
 */
@Entity
@Table(name = "credit_logs")
public class CreditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    /** 本次变化，正数加分、负数扣分。字段名避开 MySQL 保留字 change */
    @Column(name = "score_change", nullable = false)
    private Integer change;

    /** 变化前 / 变化后的分数，便于追溯 */
    @Column(nullable = false)
    private Integer beforeScore;

    @Column(nullable = false)
    private Integer afterScore;

    /** CHECKIN_BONUS / NO_SHOW / LATE_CANCEL / ADMIN_ADJUST */
    @Column(nullable = false, length = 20)
    private String type;

    /** 给人看的原因 */
    @Column(nullable = false, length = 80)
    private String reason;

    /** 关联的预约，管理员调整分时为空 */
    private Long reservationId;

    /** 冗余存座位号，历史记录里不依赖预约是否还在 */
    @Column(length = 10)
    private String seatCode;

    /** 冗余存预约日期，方便按日期查违约记录 */
    private java.time.LocalDate reserveDate;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public CreditLog() {
    }

    public CreditLog(User user, int change, int beforeScore, int afterScore,
                     String type, String reason) {
        this.user = user;
        this.change = change;
        this.beforeScore = beforeScore;
        this.afterScore = afterScore;
        this.type = type;
        this.reason = reason;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Integer getChange() {
        return change;
    }

    public void setChange(Integer change) {
        this.change = change;
    }

    public Integer getBeforeScore() {
        return beforeScore;
    }

    public void setBeforeScore(Integer beforeScore) {
        this.beforeScore = beforeScore;
    }

    public Integer getAfterScore() {
        return afterScore;
    }

    public void setAfterScore(Integer afterScore) {
        this.afterScore = afterScore;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Long getReservationId() {
        return reservationId;
    }

    public void setReservationId(Long reservationId) {
        this.reservationId = reservationId;
    }

    public String getSeatCode() {
        return seatCode;
    }

    public void setSeatCode(String seatCode) {
        this.seatCode = seatCode;
    }

    public java.time.LocalDate getReserveDate() {
        return reserveDate;
    }

    public void setReserveDate(java.time.LocalDate reserveDate) {
        this.reserveDate = reserveDate;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
