package com.limilk.seatreservation.dto;

import java.util.List;

/** 座位图接口的完整返回 */
public class SeatMapVO {

    public Long roomId;
    public String roomName;
    public String building;
    public Integer floor;

    /** 当前查询的日期与时段 */
    public String date;
    public String start;
    public String end;

    public Integer rowCount;
    public Integer colCount;

    /** 该时段内空闲座位数，方便前端直接显示"剩余 x 座" */
    public Integer freeCount;

    public List<SeatVO> seats;
}
