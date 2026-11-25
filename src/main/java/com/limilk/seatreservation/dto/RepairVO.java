package com.limilk.seatreservation.dto;

/** 报修工单返回体 */
public class RepairVO {

    public Long id;
    public Long seatId;
    public String seatCode;
    public String roomName;

    /** 学生信息（管理员列表里有用） */
    public String studentNo;
    public String studentName;

    public String content;
    /** PENDING / PROCESSING / DONE */
    public String status;
    public String statusText;

    public String createdAt;
    public String handledBy;
    public String handledAt;
    public String handleNote;
}
