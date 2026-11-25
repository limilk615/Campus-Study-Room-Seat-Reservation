package com.limilk.seatreservation.dto;

/** 座位图里的单个座位 */
public class SeatVO {

    public Long id;
    public String code;
    public Integer row;
    public Integer col;

    /**
     * FREE        空闲可约
     * OCCUPIED    已被别人约走
     * MINE        是我自己约的
     * MAINTENANCE 维修中
     */
    public String status;

    public String roomName;

    public String note;

    /** 标签：WINDOW 靠窗 / PLUG 带插座 / QUIET 安静区 */
    public java.util.List<String> tags;
}
