package com.limilk.seatreservation.dto;

/** 一条信用分流水 */
public class CreditLogVO {

    public Long id;
    public Integer change;
    public Integer beforeScore;
    public Integer afterScore;

    /** CHECKIN_BONUS / NO_SHOW / LATE_CANCEL / ADMIN_ADJUST / REPAIR */
    public String type;
    public String typeText;

    public String reason;
    public String seatCode;
    public String date;
    public String createdAt;
}
