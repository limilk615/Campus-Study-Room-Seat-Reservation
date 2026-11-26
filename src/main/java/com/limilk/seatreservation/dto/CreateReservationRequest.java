package com.limilk.seatreservation.dto;

/** 提交预约的请求体 */
public class CreateReservationRequest {

    public Long seatId;

    /** yyyy-MM-dd */
    public String date;

    /** HH:mm */
    public String startTime;

    /** HH:mm */
    public String endTime;

    /**
     * 研讨室组队：同行同学的学号列表（不含自己）。
     * 只有 SEMINAR 类型的房间才需要，普通自习室传空即可。
     */
    public java.util.List<String> members;
}
