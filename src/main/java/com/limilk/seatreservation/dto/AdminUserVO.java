package com.limilk.seatreservation.dto;

/** 管理端用户列表 */
public class AdminUserVO {

    public Long id;
    public String studentNo;
    public String name;
    public String role;
    public Integer credit;
    public String bannedUntil;
    /** 该用户未签到次数，方便管理员判断要不要人工处理 */
    public Long noShowCount;
    public String createdAt;
}
