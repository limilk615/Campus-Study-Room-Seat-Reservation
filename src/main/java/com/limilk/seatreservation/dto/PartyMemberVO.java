package com.limilk.seatreservation.dto;

/** 研讨室组队里的一位成员，返回给发起人看确认进度 */
public class PartyMemberVO {

    /** 成员自己那条预约记录的 id，接受/拒绝时前端直接用它 */
    public Long reservationId;
    public String studentNo;
    public String studentName;
    public String seatCode;
    public String roomName;

    /** INVITED 待确认 / BOOKED 已确认 / CANCELLED 已拒绝或已取消 */
    public String status;
    public String statusText;
}
