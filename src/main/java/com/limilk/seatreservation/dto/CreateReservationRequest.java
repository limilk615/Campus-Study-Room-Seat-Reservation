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
}
