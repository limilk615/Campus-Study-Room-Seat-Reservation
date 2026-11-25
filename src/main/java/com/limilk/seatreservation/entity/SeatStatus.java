package com.limilk.seatreservation.entity;

/**
 * 座位物理状态。
 * 注意："是否被占用" 不在这里，它是根据预约记录实时算出来的，
 * 因为同一个座位在不同时段可以分别空闲或被预约。
 */
public enum SeatStatus {
    /** 可用 */
    AVAILABLE,
    /** 维修中，不可预约 */
    MAINTENANCE
}
