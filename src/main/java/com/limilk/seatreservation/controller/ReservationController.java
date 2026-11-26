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
        // 先做一遍超时/组队结算，避免"刚好卡在开始前 15 分钟"的组队绕过人数检查
        reservationService.expireOverdue();
        return Result.ok(reservationService.checkin(userId, id));
    }

    /** 取签到码，前端据此画二维码 */
    @GetMapping("/{id}/checkin-code")
    public Result<String> checkinCode(@PathVariable Long id, HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        return Result.ok(reservationService.getCheckinCode(userId, id));
    }

    /** 扫码签到：扫码动作由前端模拟，把二维码里的签到码发过来 */
    @PostMapping("/checkin-by-code")
    public Result<ReservationVO> checkinByCode(@RequestBody java.util.Map<String, String> body,
                                               HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        return Result.ok(reservationService.checkinByCode(userId, body.get("code")));
    }

    /** 暂离：座位保留 30 分钟 */
    @PostMapping("/{id}/away")
    public Result<ReservationVO> away(@PathVariable Long id, HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        return Result.ok(reservationService.away(userId, id));
    }

    /** 研讨室组队：接受同行邀请 */
    @PostMapping("/{id}/accept")
    public Result<ReservationVO> accept(@PathVariable Long id, HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        reservationService.expireOverdue();
        return Result.ok(reservationService.acceptInvite(userId, id));
    }

    /** 研讨室组队：拒绝同行邀请（不扣分） */
    @PostMapping("/{id}/reject")
    public Result<ReservationVO> reject(@PathVariable Long id, HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        return Result.ok(reservationService.rejectInvite(userId, id));
    }

    /** 返回座位 */
    @PostMapping("/{id}/back")
    public Result<ReservationVO> back(@PathVariable Long id, HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        reservationService.expireOverdue();
        return Result.ok(reservationService.backToSeat(userId, id));
    }
}
