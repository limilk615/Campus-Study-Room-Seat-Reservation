package com.limilk.seatreservation.dto;

/** 返回给前端的预约单 */
public class ReservationVO {

    public Long id;
    public Long seatId;
    public String seatCode;
    public Long roomId;
    public String roomName;

    public String date;
    public String start;
    public String end;

    /** BOOKED / CHECKED_IN / COMPLETED / CANCELLED / NO_SHOW */
    public String status;

    /** 中文状态，前端直接显示 */
    public String statusText;

    public String checkinAt;
    public String createdAt;

    /** 现在能不能签到 / 能不能取消，前端据此决定按钮是否可点 */
    public boolean canCheckin;
    public boolean canCancel;
}
