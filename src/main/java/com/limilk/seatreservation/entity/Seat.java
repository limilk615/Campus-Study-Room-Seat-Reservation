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
import jakarta.persistence.UniqueConstraint;

/**
 * 座位。座位属于某个阅览室，用行列号定位它在网格里的位置。
 */
@Entity
@Table(name = "seats",
        uniqueConstraints = @UniqueConstraint(name = "uk_room_code", columnNames = {"room_id", "code"}),
        indexes = @Index(name = "idx_seat_room", columnList = "room_id"))
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    /** 座位编号，如 A-01 */
    @Column(nullable = false, length = 10)
    private String code;

    /** 第几行，从 1 开始 */
    @Column(nullable = false)
    private Integer rowNo;

    /** 第几列，从 1 开始 */
    @Column(nullable = false)
    private Integer colNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private SeatStatus status = SeatStatus.AVAILABLE;

    /** 备注，如 "靠窗"、"插座坏" */
    @Column(length = 60)
    private String note;

    /**
     * 座位标签，逗号分隔：WINDOW（靠窗）、PLUG（带插座）、QUIET（安静区）。
     * 用逗号串而不是关联表，课设规模够用，前端直接按标签筛选。
     */
    @Column(length = 40)
    private String tags;

    public Seat() {
    }

    public Seat(Room room, String code, Integer rowNo, Integer colNo) {
        this.room = room;
        this.code = code;
        this.rowNo = rowNo;
        this.colNo = colNo;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Room getRoom() {
        return room;
    }

    public void setRoom(Room room) {
        this.room = room;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public Integer getRowNo() {
        return rowNo;
    }

    public void setRowNo(Integer rowNo) {
        this.rowNo = rowNo;
    }

    public Integer getColNo() {
        return colNo;
    }

    public void setColNo(Integer colNo) {
        this.colNo = colNo;
    }

    public SeatStatus getStatus() {
        return status;
    }

    public void setStatus(SeatStatus status) {
        this.status = status;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getTags() {
        return tags;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }
}
