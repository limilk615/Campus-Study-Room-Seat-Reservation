package com.limilk.seatreservation.dto;

/** 学生自助注册的请求体 */
public class RegisterRequest {

    /** 学号，同时作为登录账号 */
    public String studentNo;

    /** 真实姓名，用于签到核对和管理端列表 */
    public String name;

    public String password;
}
