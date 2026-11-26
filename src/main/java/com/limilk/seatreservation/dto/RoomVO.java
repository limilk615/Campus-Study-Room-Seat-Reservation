package com.limilk.seatreservation.dto;

import com.limilk.seatreservation.entity.Room;

/** 阅览室列表项 */
public class RoomVO {

    public Long id;
    public String name;
    public String building;
    public Integer floor;
    public String openTime;
    public String closeTime;
    public Integer slotMinutes;
    public Integer rowCount;
    public Integer colCount;
    public Integer seatCount;
    public String description;
    /** 是否开放预约，管理端需要 */
    public Boolean enabled;

    /** STUDY 自习室 / READING 阅览室 / SEMINAR 研讨室 */
    public String type;
    public String typeText;

    public static RoomVO from(Room room, int seatCount) {
        RoomVO vo = new RoomVO();
        vo.id = room.getId();
        vo.name = room.getName();
        vo.building = room.getBuilding();
        vo.floor = room.getFloor();
        vo.openTime = room.getOpenTime();
        vo.closeTime = room.getCloseTime();
        vo.slotMinutes = room.getSlotMinutes();
        vo.rowCount = room.getRowCount();
        vo.colCount = room.getColCount();
        vo.seatCount = seatCount;
        vo.description = room.getDescription();
        vo.enabled = room.getEnabled();
        vo.type = room.getType() == null ? "STUDY" : room.getType();
        vo.typeText = switch (vo.type) {
            case "READING" -> "阅览室";
            case "SEMINAR" -> "研讨室";
            default -> "自习室";
        };
        return vo;
    }
}
