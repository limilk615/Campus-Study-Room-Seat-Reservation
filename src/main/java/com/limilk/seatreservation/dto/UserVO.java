package com.limilk.seatreservation.dto;

import com.limilk.seatreservation.entity.User;

import java.time.LocalDateTime;

/** 返回给前端的用户信息，注意不含密码 */
public class UserVO {

    public Long id;
    public String studentNo;
    public String name;
    public String role;
    public Integer credit;
    public String bannedUntil;

    public static UserVO from(User user) {
        UserVO vo = new UserVO();
        vo.id = user.getId();
        vo.studentNo = user.getStudentNo();
        vo.name = user.getName();
        vo.role = user.getRole();
        vo.credit = user.getCredit();
        LocalDateTime banned = user.getBannedUntil();
        vo.bannedUntil = banned == null ? null : banned.toString();
        return vo;
    }
}
