package com.limilk.seatreservation.controller;

import com.limilk.seatreservation.common.Result;
import com.limilk.seatreservation.dto.CreateReservationRequest;
import com.limilk.seatreservation.dto.ReservationVO;
import com.limilk.seatreservation.service.ReservationService;
import com.limilk.seatreservation.util.SessionUtil;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    /** 提交预约 */
    @PostMapping
    public Result<ReservationVO> create(@RequestBody CreateReservationRequest request, HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        // 建单前先清理超时记录，保证冲突判断用的是最新状态
        reservationService.expireOverdue();
        return Result.ok(reservationService.create(userId, request));
    }

    /** 我的预约 */
    @GetMapping("/mine")
    public Result<List<ReservationVO>> mine(HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        reservationService.expireOverdue();
        return Result.ok(reservationService.mine(userId));
    }

    /** 取消预约 */
    @PostMapping("/{id}/cancel")
    public Result<ReservationVO> cancel(@PathVariable Long id, HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        return Result.ok(reservationService.cancel(userId, id));
    }

    /** 签到 */
    @PostMapping("/{id}/checkin")
    public Result<ReservationVO> checkin(@PathVariable Long id, HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        return Result.ok(reservationService.checkin(userId, id));
    }
}
