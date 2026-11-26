package com.limilk.seatreservation.entity;

/**
 * 预约单状态流转：
 * BOOKED（已预约）→ CHECKED_IN（已签到）→ COMPLETED（已完成）
 *                ↘ NO_SHOW（未签到，违约）
 * BOOKED / CHECKED_IN → CANCELLED（已取消，用户主动）
 */
public enum ReservationStatus {
    /** 研讨室组队邀请：受邀成员尚未确认，此状态不占用座位 */
    INVITED,
    /** 已预约，等待签到 */
    BOOKED,
    /** 已签到，座位使用中 */
    CHECKED_IN,
    /** 暂离中：座位继续保留，超时未归自动释放 */
    AWAY,
    /** 正常结束 */
    COMPLETED,
    /** 用户主动取消 */
    CANCELLED,
    /** 超时未签到，记为违约 */
    NO_SHOW
}
