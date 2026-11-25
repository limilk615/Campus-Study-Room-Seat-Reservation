package com.limilk.seatreservation.dto;

import java.util.List;

/** 信用记录页：分数、距封禁还差多少、流水明细 */
public class CreditSummaryVO {

    public Integer credit;
    public Integer threshold;
    public Integer banDays;
    /** 封禁截止时间，为空表示未封禁 */
    public String bannedUntil;
    /** 还差多少分会被封禁（已封禁时为 0） */
    public Integer pointsToBan;

    /** 累计违约次数（未签到） */
    public Long noShowCount;
    /** 累计迟到取消次数 */
    public Long lateCancelCount;

    public List<CreditLogVO> logs;
}
