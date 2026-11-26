package com.limilk.seatreservation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 阅览室 / 自习室
 */
@Entity
@Table(name = "rooms")
public class Room {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String name;

    /** 楼栋，如 "图书馆" */
    @Column(length = 30)
    private String building;

    /** 楼层，如 2 */
    private Integer floor;

    /** 开门时间 "08:00" */
    @Column(nullable = false, length = 5)
    private String openTime = "08:00";

    /** 关门时间 "22:00" */
    @Column(nullable = false, length = 5)
    private String closeTime = "22:00";

    /** 预约时间粒度（分钟），30 表示只能约 8:00、8:30 这样的整半点 */
    @Column(nullable = false)
    private Integer slotMinutes = 30;

    /** 座位排列：行数 */
    @Column(nullable = false)
    private Integer rowCount = 4;

    /** 座位排列：列数 */
    @Column(nullable = false)
    private Integer colCount = 6;

    /** 是否开放 */
    @Column(nullable = false)
    private Boolean enabled = true;

    /** 房间类型：STUDY 自习室 / READING 阅览室 / SEMINAR 研讨室 */
    @Column(length = 10)
    private String type = "STUDY";

    @Column(length = 200)
    private String description;

    public Room() {
    }

    public Room(String name, String building, Integer floor, String openTime, String closeTime) {
        this.name = name;
        this.building = building;
        this.floor = floor;
        this.openTime = openTime;
        this.closeTime = closeTime;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getBuilding() {
        return building;
    }

    public void setBuilding(String building) {
        this.building = building;
    }

    public Integer getFloor() {
        return floor;
    }

    public void setFloor(Integer floor) {
        this.floor = floor;
    }

    public String getOpenTime() {
        return openTime;
    }

    public void setOpenTime(String openTime) {
        this.openTime = openTime;
    }

    public String getCloseTime() {
        return closeTime;
    }

    public void setCloseTime(String closeTime) {
        this.closeTime = closeTime;
    }

    public Integer getSlotMinutes() {
        return slotMinutes;
    }

    public void setSlotMinutes(Integer slotMinutes) {
        this.slotMinutes = slotMinutes;
    }

    public Integer getRowCount() {
        return rowCount;
    }

    public void setRowCount(Integer rowCount) {
        this.rowCount = rowCount;
    }

    public Integer getColCount() {
        return colCount;
    }

    public void setColCount(Integer colCount) {
        this.colCount = colCount;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }
}
