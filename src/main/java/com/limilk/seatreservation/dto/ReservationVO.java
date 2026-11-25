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

    /** 预约人信息，管理端列表要看 */
    public String studentNo;
    public String studentName;
    public Integer credit;

    /** BOOKED / CHECKED_IN / AWAY / COMPLETED / CANCELLED / NO_SHOW */
    public String status;

    /** 中文状态，前端直接显示 */
    public String statusText;

    public String checkinAt;
    public String createdAt;

    /** 暂离截止时间，状态为 AWAY 时有值 */
    public String awayUntil;
    /** 暂离剩余分钟，用于前端显示倒计时 */
    public Integer awayLeftMinutes;

    /** 现在能不能签到 / 取消 / 暂离 / 返回座位，前端据此决定按钮是否可点 */
    public boolean canCheckin;
    public boolean canCancel;
    public boolean canAway;
    public boolean canBack;
}
